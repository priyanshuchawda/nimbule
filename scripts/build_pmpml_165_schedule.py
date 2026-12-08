#!/usr/bin/env python3
"""Compile the owner-verified Route 165 timetable matrix into a compact app asset.

Requires openpyxl for this offline data-preparation task only. No network is used.
"""

from __future__ import annotations

import json
import math
import re
from datetime import datetime, time
from pathlib import Path

from openpyxl import load_workbook


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "bus-timetables" / "165-timetable-matrices-source.xlsx"
ROUTES = ROOT / "app" / "src" / "main" / "assets" / "bus" / "pmpml-routes.json"
OUTPUT = ROOT / "app" / "src" / "main" / "assets" / "bus" / "route-165-schedule.json"


def normalize(name: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", name.casefold()).strip()


ALIASES = {
    "datta mandir vadgaon sheri": "datta mandir wadgaonsheri",
    "sainik wadi": "sainikwadi",
    "shastrinagar": "shastri nagar nagar road",
    "yerwada": "yerawada",
    "bund garden icici bank": "bundgarden",
    "bund garden mahatma gandhi udyan": "bundgarden",
    "s wadia college dhole patil": "wadia college",
    "pune station sassoon hospital": "sassoon hospital",
    "pune station towards nagar road": "pune station moledina stand",
    "ruby hall clinic": "ruby hall",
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


def project(point: tuple[float, float], path: list[tuple[float, float]], cumulative: list[float], min_segment: int) -> tuple[float, float, int]:
    best: tuple[float, float, int] | None = None
    reference_lat = math.radians(point[1])
    cos_lat = math.cos(reference_lat)
    px, py = point[0] * cos_lat, point[1]
    for index in range(max(0, min_segment), len(path) - 1):
        ax, ay = path[index][0] * cos_lat, path[index][1]
        bx, by = path[index + 1][0] * cos_lat, path[index + 1][1]
        dx, dy = bx - ax, by - ay
        length_squared = dx * dx + dy * dy
        fraction = 0.0 if length_squared == 0 else max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / length_squared))
        snapped = (path[index][0] + (path[index + 1][0] - path[index][0]) * fraction,
                   path[index][1] + (path[index + 1][1] - path[index][1]) * fraction)
        separation = meters(point, snapped)
        along = cumulative[index] + (cumulative[index + 1] - cumulative[index]) * fraction
        if best is None or separation < best[0]:
            best = (separation, along, index)
    if best is None:
        raise ValueError("Could not place a timetable stop on its route")
    return best


def minute_of_day(value: object) -> int:
    if isinstance(value, datetime):
        return value.hour * 60 + value.minute
    if isinstance(value, time):
        return value.hour * 60 + value.minute
    raise ValueError(f"Expected an Excel time cell, got {value!r}")


def main() -> None:
    route_rows = json.loads(ROUTES.read_text(encoding="utf-8"))
    route_by_id = {row["routeId"]: row for row in route_rows}
    route_shapes = {route_id: decode_polyline(route_by_id[route_id]["polyline"]) for route_id in ("247", "248")}
    route_cumulative = {}
    for route_id, shape in route_shapes.items():
        cumulative = [0.0]
        for first, second in zip(shape, shape[1:]):
            cumulative.append(cumulative[-1] + meters(first, second))
        route_cumulative[route_id] = cumulative

    coordinate_by_name: dict[str, tuple[float, float]] = {}
    for route_id in ("247", "248"):
        for stop in route_by_id[route_id]["stops"]:
            coordinate_by_name[normalize(stop["name"])] = (float(stop["lon"]), float(stop["lat"]))

    workbook = load_workbook(SOURCE, read_only=True, data_only=True)
    compiled_directions = []
    for worksheet_name, route_id, direction in (
        ("DOWN", "247", "Vadgaon Sheri to Ma.Na.Pa"),
        ("UP", "248", "Ma.Na.Pa to Vadgaon Sheri"),
    ):
        sheet = workbook[worksheet_name]
        matrix_rows = [row for row in sheet.iter_rows(min_row=4, values_only=True) if row[0] is not None]
        if not matrix_rows or len(matrix_rows[0]) < 60:
            raise ValueError(f"{worksheet_name} matrix is incomplete")
        trip_count = sum(1 for value in matrix_rows[0][3:] if isinstance(value, (datetime, time)))
        if trip_count != 57:
            raise ValueError(f"Expected 57 {worksheet_name} trips, found {trip_count}")

        shape = route_shapes[route_id]
        cumulative = route_cumulative[route_id]
        stops = []
        previous_segment = 0
        previous_distance = 0.0
        for row_index, row in enumerate(matrix_rows):
            stop_name = str(row[0]).strip()
            lookup_name = re.sub(r"\s*\(derived[^)]*\)\s*$", "", stop_name, flags=re.IGNORECASE).strip()
            lookup = ALIASES.get(normalize(lookup_name), normalize(lookup_name))
            # The two terminal names in the spreadsheet are owner-facing names for the map's terminal.
            if lookup.startswith("ma na pa"):
                terminal = next(
                    stop for stop in route_by_id[route_id]["stops"]
                    if normalize(stop["name"]).startswith("ma na pa dengle pul")
                )
                coordinate = (float(terminal["lon"]), float(terminal["lat"]))
            else:
                lookup = re.sub(r"\s*\([^)]*\)\s*$", "", lookup).strip()
                coordinate = coordinate_by_name.get(lookup)
            if coordinate is None:
                raise ValueError(f"No route coordinate for {worksheet_name} stop {stop_name!r} ({lookup!r})")
            separation, distance, segment = project(coordinate, shape, cumulative, previous_segment)
            if separation > 350:
                raise ValueError(f"{stop_name} is {separation:.0f} m from route {route_id}")
            if distance + 0.5 < previous_distance:
                raise ValueError(f"Stop order reverses along route at {stop_name}")
            previous_segment = segment
            previous_distance = max(distance, previous_distance)
            stops.append({
                "name": stop_name.replace(" (derived)", "").replace(" (derived, assumed)", ""),
                "distanceMeters": round(previous_distance, 2),
                "scheduleStatus": str(row[2] or "Captured pattern"),
            })

        trips = []
        for trip_index in range(trip_count):
            times = []
            previous_minute = -1
            for row in matrix_rows:
                minute = minute_of_day(row[trip_index + 3])
                if previous_minute >= 0 and minute < previous_minute - 12 * 60:
                    minute += 24 * 60
                if minute < previous_minute:
                    raise ValueError(f"Non-monotonic times in {worksheet_name}, trip {trip_index + 1}")
                times.append(minute * 60)
                previous_minute = minute
            trips.append({"tripId": f"{worksheet_name}-{trip_index + 1:02d}", "timesSeconds": times})

        compiled_directions.append({
            "routeNumber": "165",
            "routeId": route_id,
            "direction": direction,
            "stops": stops,
            "trips": trips,
        })

    workbook.close()
    OUTPUT.write_text(json.dumps({
        "schemaVersion": 1,
        "source": "bus-timetables/165-timetable-matrices-source.xlsx",
        "sourceBasis": "Owner-provided screenshots transcribed to a timetable matrix; terminal estimates are marked in the source workbook.",
        "timezone": "Asia/Kolkata",
        "serviceCalendar": "The matrix does not specify weekday exceptions; the offline map repeats this published timetable daily.",
        "directions": compiled_directions,
    }, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"Wrote {OUTPUT.relative_to(ROOT)}: " + ", ".join(f"{d['direction']} {len(d['trips'])} trips × {len(d['stops'])} stops" for d in compiled_directions))


if __name__ == "__main__":
    main()
