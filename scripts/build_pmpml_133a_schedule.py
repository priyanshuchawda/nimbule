#!/usr/bin/env python3
"""Compile the owner-provided Route 133A trip matrices into an offline map asset."""
from __future__ import annotations

import json
import math
import re
from datetime import datetime, time, timedelta
from pathlib import Path

from openpyxl import load_workbook


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "bus-timetables" / "133A-final-matrices.xlsx"
ROUTES = ROOT / "app" / "src" / "main" / "assets" / "bus" / "pmpml-routes.json"
OUTPUT = ROOT / "app" / "src" / "main" / "assets" / "bus" / "route-133a-schedule.json"


def normalize(name: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", name.casefold()).strip()


ALIASES = {
    "ma na pa bhavan": "ma na pa shramik bhavan",
    "sainathnagar columbia hospital": "columbia hospital",
    "pune station sassoon hospital": "sassoon hospital",
    "pune station towards nagar road": "pune station moledina stand",
    "ruby hall clinic": "ruby hall",
    "gurupasad bungalow": "guruprasad bungalow",
    "bund garden mahatma gandhi udyan": "bundgarden",
    "bund garden icici bank": "bundgarden",
    "yerwada": "yerawada",
    "shastrinagar": "shastri nagar nagar road",
    "sainathnagar chowk": "sainath nagar",
    "sos jog engineering company": "jog enggineering",
    "alekar ware housing": "aler ware housing",
    "sundarabai school": "sundrabai school",
    "ganeshnagar anand park": "ganesh nagar anand park",
    "karehar company": "karhar company",
    "wadia college dhole patil chowk": "wadia college",
}


def decode_polyline(encoded: str) -> list[tuple[float, float]]:
    points: list[tuple[float, float]] = []
    index = latitude = longitude = 0
    while index < len(encoded):
        deltas: list[int] = []
        for _ in range(2):
            shift = value = 0
            while True:
                if index >= len(encoded):
                    raise ValueError("Truncated route polyline")
                byte = ord(encoded[index]) - 63
                index += 1
                if not 0 <= byte <= 63:
                    raise ValueError("Invalid route polyline")
                value |= (byte & 0x1F) << shift
                shift += 5
                if byte < 0x20:
                    break
            deltas.append(~(value >> 1) if value & 1 else value >> 1)
        latitude += deltas[0]
        longitude += deltas[1]
        points.append((longitude / 100_000, latitude / 100_000))
    return points


def meters(a: tuple[float, float], b: tuple[float, float]) -> float:
    lat1, lat2 = math.radians(a[1]), math.radians(b[1])
    dlat = lat2 - lat1
    dlon = math.radians(b[0] - a[0])
    h = math.sin(dlat / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin(dlon / 2) ** 2
    return 6_371_000 * 2 * math.atan2(math.sqrt(h), math.sqrt(max(0.0, 1 - h)))


def project(
    point: tuple[float, float],
    path: list[tuple[float, float]],
    cumulative: list[float],
    min_segment: int,
) -> tuple[float, float, int]:
    reference_lat = math.radians(point[1])
    cos_lat = math.cos(reference_lat)
    px, py = point[0] * cos_lat, point[1]
    best: tuple[float, float, int] | None = None
    for index in range(max(0, min_segment), len(path) - 1):
        ax, ay = path[index][0] * cos_lat, path[index][1]
        bx, by = path[index + 1][0] * cos_lat, path[index + 1][1]
        dx, dy = bx - ax, by - ay
        length_squared = dx * dx + dy * dy
        fraction = 0.0 if length_squared == 0 else max(
            0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / length_squared)
        )
        snapped = (
            path[index][0] + (path[index + 1][0] - path[index][0]) * fraction,
            path[index][1] + (path[index + 1][1] - path[index][1]) * fraction,
        )
        separation = meters(point, snapped)
        distance = cumulative[index] + (cumulative[index + 1] - cumulative[index]) * fraction
        if best is None or separation < best[0]:
            best = (separation, distance, index)
    if best is None:
        raise ValueError("Could not place timetable stop on its route")
    return best


def cell_seconds(value: object, previous: int) -> int:
    if isinstance(value, timedelta):
        seconds = round(value.total_seconds())
    elif isinstance(value, datetime):
        seconds = value.hour * 3600 + value.minute * 60 + value.second
    elif isinstance(value, time):
        seconds = value.hour * 3600 + value.minute * 60 + value.second
    else:
        raise ValueError(f"Expected an Excel time, got {value!r}")
    if seconds < previous - 12 * 3600:
        seconds += 24 * 3600
    if seconds < previous:
        raise ValueError(f"Non-monotonic trip time: {seconds} follows {previous}")
    return seconds


def main() -> None:
    route_rows = json.loads(ROUTES.read_text(encoding="utf-8"))
    route_by_id = {row["routeId"]: row for row in route_rows}
    coordinates: dict[str, tuple[float, float]] = {}
    for route_id in ("116", "117"):
        for stop in route_by_id[route_id]["stops"]:
            coordinates.setdefault(normalize(stop["name"]), (float(stop["lon"]), float(stop["lat"])))

    workbook = load_workbook(SOURCE, read_only=True, data_only=True)
    directions = []
    for sheet_name, route_id, direction in (
        ("UP", "117", "Ma.Na.Pa to Columbia Hospital"),
        ("DOWN", "116", "Columbia Hospital to Ma.Na.Pa"),
    ):
        sheet = workbook[sheet_name]
        rows = [tuple(row) for row in sheet.iter_rows(values_only=True)]
        if len(rows) < 3 or not rows[0] or rows[0][0] != "Trip" or rows[1][0] != "Offset (min)":
            raise ValueError(f"{sheet_name} does not have the expected Trip/Offset matrix header")
        headers = [str(value).strip() for value in rows[0][1:]]
        offsets = rows[1][1:]
        if len(headers) < 2 or len(offsets) != len(headers):
            raise ValueError(f"{sheet_name} has incomplete stop headers/offsets")
        trip_rows = [row for row in rows[2:] if row and row[0] is not None]
        if len(trip_rows) != 41:
            raise ValueError(f"Expected 41 {sheet_name} trips, found {len(trip_rows)}")
        if any(len(row) < len(headers) + 1 for row in trip_rows):
            raise ValueError(f"{sheet_name} has a trip row shorter than its stop list")

        route = route_by_id[route_id]
        path = decode_polyline(route["polyline"])
        cumulative = [0.0]
        for first, second in zip(path, path[1:]):
            cumulative.append(cumulative[-1] + meters(first, second))

        stops = []
        previous_segment = 0
        previous_distance = 0.0
        for index, stop_name in enumerate(headers):
            lookup = ALIASES.get(normalize(stop_name), normalize(stop_name))
            coordinate = coordinates.get(lookup)
            if coordinate is None:
                raise ValueError(f"No route coordinate for {sheet_name} stop {stop_name!r} ({lookup!r})")
            separation, distance, segment = project(coordinate, path, cumulative, previous_segment)
            if separation > 350:
                raise ValueError(f"{stop_name} is {separation:.0f} m from route {route_id}")
            if distance + 0.5 < previous_distance:
                raise ValueError(f"Stop order reverses along route at {sheet_name}: {stop_name}")
            previous_segment = segment
            previous_distance = max(distance, previous_distance)
            stops.append({
                "name": stop_name,
                "distanceMeters": round(previous_distance, 2),
                "matrixOffsetMinutes": offsets[index],
                "scheduleStatus": "Owner-provided final trip matrix",
            })

        trips = []
        for trip_index, row in enumerate(trip_rows, start=1):
            times = []
            previous = -1
            for value in row[1:len(headers) + 1]:
                if value is None:
                    raise ValueError(f"Missing {sheet_name} time in trip {trip_index}")
                current = cell_seconds(value, previous)
                times.append(current)
                previous = current
            trips.append({"tripId": f"{sheet_name}-{trip_index:02d}", "timesSeconds": times})

        directions.append({
            "routeNumber": "133A",
            "routeId": route_id,
            "direction": direction,
            "stops": stops,
            "trips": trips,
        })

    workbook.close()
    if {d["routeId"] for d in directions} != {"116", "117"}:
        raise ValueError("Route 133A directions are incomplete")
    OUTPUT.write_text(json.dumps({
        "schemaVersion": 1,
        "source": "bus-timetables/133A-final-matrices.xlsx",
        "sourceBasis": "Owner-provided final matrices; one ordered timetable row per trip and stop.",
        "timezone": "Asia/Kolkata",
        "serviceCalendar": "The workbook has no weekday exception calendar; the offline map repeats the matrix daily.",
        "directions": directions,
    }, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"Wrote {OUTPUT.relative_to(ROOT)}: " + ", ".join(
        f"{d['direction']} {len(d['trips'])} trips × {len(d['stops'])} stops" for d in directions
    ))
    for direction in directions:
        after_midnight = sum(1 for trip in direction["trips"] if trip["timesSeconds"][-1] >= 86_400)
        print(f"{direction['routeId']} terminal={direction['stops'][-1]['name']}; trips ending after midnight={after_midnight}")


if __name__ == "__main__":
    main()
