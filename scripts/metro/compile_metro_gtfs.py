#!/usr/bin/env python3
"""Audit a local GTFS ZIP and emit deterministic schedule/map input JSON."""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import unicodedata
from collections import defaultdict
from pathlib import Path
from typing import Any
from zipfile import ZipFile

REQUIRED = ("routes.txt", "trips.txt", "stops.txt", "stop_times.txt", "calendar.txt")
TIME = re.compile(r"^(\d{1,3}):(\d{2}):(\d{2})$")

# Current passenger-service sequence and timings transcribed from PITCMRL's
# timetable images (checked 2026-12-06). The local GTFS predates the revised
# 5/8-minute headways and the two Balewadi stations opening.
PINK_STATION_IDS = (
    "maan", "maan_midc_circle", "maan_bus_depot", "hinjawadi_ph2_circle2",
    "hinjawadi_ph2_circle1", "padmabhushan_chowk", "shivaji_chowk_hinjawadi",
    "hinjawadi_ph1", "wakad_chowk", "mahalunge_sports_complex",
    "mitcon_balewadi", "rk_laxman_museum", "balewadi_high_street",
    "balewadi_phata", "aundh", "sakal_nagar", "sppu", "agriculture_college",
    "district_court",
)
PINK_TERMINAL_OFFSETS_MINUTES = {
    "maan_to_district_court": (0, 0, 0, 5, 5, 5, 10, 10, 15, 15, 15, 20, 20, 20, 25, 30, 30, 35, 40),
    "district_court_to_maan": (0, 0, 5, 5, 5, 10, 15, 15, 15, 20, 20, 25, 25, 25, 30, 35, 35, 40, 40),
}
PINK_OPERATOR_TIMETABLE = "https://www.punerimetro.in/passenger-info/time-table"
PINK_OPERATOR_LAST_TRAINS = "https://www.punerimetro.in/documents/pune-metro-line-3-last-train-timings.pdf"


def _clock(hour: int, minute: int) -> int:
    return hour * 3600 + minute * 60


def pink_frequency_windows(service_id: str, direction: str) -> list[list[int]]:
    """Return approximate official Pink headway windows for one terminal direction."""
    last = _clock(22, 30) if direction == "maan_to_district_court" else _clock(23, 40)
    if service_id == "SU":
        windows = [(_clock(6, 0), _clock(17, 0), 8),
                   (_clock(17, 0), _clock(20, 0), 5),
                   (_clock(20, 0), last, 8)]
    else:  # PITCMRL publishes one Monday-to-Saturday timetable.
        windows = [(_clock(6, 0), _clock(7, 30), 8),
                   (_clock(7, 30), _clock(10, 30), 5),
                   (_clock(10, 30), _clock(17, 0), 8),
                   (_clock(17, 0), _clock(20, 0), 5),
                   (_clock(20, 0), last, 8)]
    return [[start, end, headway * 60, 0] for start, end, headway in windows if end > start]


def parse_gtfs_time(value: str) -> int:
    match = TIME.fullmatch(value)
    if not match:
        raise ValueError(f"invalid GTFS time: {value!r}")
    hour, minute, second = map(int, match.groups())
    if minute > 59 or second > 59:
        raise ValueError(f"invalid GTFS time: {value!r}")
    return hour * 3600 + minute * 60 + second


def _table(archive: ZipFile, name: str, required: bool = True) -> list[dict[str, str]]:
    candidates = [item for item in archive.namelist() if item.rsplit("/", 1)[-1] == name]
    if not candidates:
        if required:
            raise ValueError(f"required GTFS table missing: {name}")
        return []
    if len(candidates) != 1:
        raise ValueError(f"ambiguous GTFS table: {name}")
    text = archive.read(candidates[0]).decode("utf-8-sig")
    return list(csv.DictReader(text.splitlines()))


def _date(value: str) -> str:
    if not re.fullmatch(r"\d{8}", value):
        raise ValueError(f"invalid GTFS date: {value!r}")
    return f"{value[:4]}-{value[4:6]}-{value[6:8]}"


def audit_feed(feed_zip: Path) -> dict[str, Any]:
    feed_zip = Path(feed_zip)
    with ZipFile(feed_zip) as archive:
        tables = {name[:-4]: _table(archive, name) for name in REQUIRED}
        tables["calendar_dates"] = _table(archive, "calendar_dates.txt", False)
        tables["frequencies"] = _table(archive, "frequencies.txt", False)
        tables["shapes"] = _table(archive, "shapes.txt", False)
        tables["feed_info"] = _table(archive, "feed_info.txt", False)

    routes = {row["route_id"]: row for row in tables["routes"]}
    stops = {row["stop_id"]: row for row in tables["stops"]}
    trips = {row["trip_id"]: row for row in tables["trips"]}
    services = {row["service_id"] for row in tables["calendar"]}
    services.update(row["service_id"] for row in tables["calendar_dates"])
    errors: list[str] = []
    if len(routes) != len(tables["routes"]): errors.append("duplicate route_id")
    if len(stops) != len(tables["stops"]): errors.append("duplicate stop_id")
    if len(trips) != len(tables["trips"]): errors.append("duplicate trip_id")

    ordered: dict[str, list[dict[str, Any]]] = defaultdict(list)
    shape_points: dict[str, list[tuple[int, float, float]]] = defaultdict(list)
    foreign_keys_valid = True
    for row in tables["stop_times"]:
        trip_id, stop_id = row["trip_id"], row["stop_id"]
        if trip_id not in trips:
            errors.append(f"stop_times references missing trip {trip_id}")
            foreign_keys_valid = False
        if stop_id not in stops:
            errors.append(f"stop_times references missing stop {stop_id}")
            foreign_keys_valid = False
        try:
            arrival = parse_gtfs_time(row["arrival_time"])
            departure = parse_gtfs_time(row["departure_time"])
            sequence = int(row["stop_sequence"])
        except (KeyError, ValueError) as exc:
            errors.append(f"invalid stop_time for {trip_id}: {exc}")
            continue
        if departure < arrival: errors.append(f"departure before arrival for {trip_id}/{stop_id}")
        ordered[trip_id].append({"stop_id": stop_id, "arrival": arrival,
                                 "departure": departure, "sequence": sequence})
    for trip_id, rows in ordered.items():
        rows.sort(key=lambda item: item["sequence"])
        seqs = [row["sequence"] for row in rows]
        if len(set(seqs)) != len(seqs): errors.append(f"duplicate stop_sequence for {trip_id}")
        for prev, cur in zip(rows, rows[1:]):
            if cur["arrival"] < prev["departure"]:
                errors.append(f"negative travel interval for {trip_id}/{cur['stop_id']}")

    for trip_id, trip in trips.items():
        if trip.get("route_id") not in routes:
            errors.append(f"trip {trip_id} references missing route")
            foreign_keys_valid = False
        if trip.get("service_id") not in services:
            errors.append(f"trip {trip_id} references missing service")
            foreign_keys_valid = False
        if not ordered.get(trip_id): errors.append(f"trip {trip_id} has no stop_times")

    calendar = []
    for row in tables["calendar"]:
        item = dict(row)
        item["start_date"] = _date(row["start_date"])
        item["end_date"] = _date(row["end_date"])
        calendar.append(item)
    exceptions = []
    for row in tables["calendar_dates"]:
        exceptions.append({"service_id": row["service_id"], "date": _date(row["date"]),
                           "exception_type": int(row["exception_type"])})
    frequencies = []
    for row in tables["frequencies"]:
        start, end = parse_gtfs_time(row["start_time"]), parse_gtfs_time(row["end_time"])
        headway = int(row["headway_secs"])
        exact = int(row.get("exact_times", "0") or 0)
        if end <= start or headway <= 0 or exact not in (0, 1):
            errors.append(f"invalid frequency row for {row.get('trip_id')}")
        frequencies.append({"trip_id": row["trip_id"], "start": start, "end": end,
                            "headway": headway, "exact_times": exact})

    for row in tables["shapes"]:
        try:
            shape_points[row["shape_id"]].append((int(row["shape_pt_sequence"]),
                                                   float(row["shape_pt_lat"]),
                                                   float(row["shape_pt_lon"])))
        except (KeyError, ValueError) as exc:
            errors.append(f"invalid shape point: {exc}")
    for pts in shape_points.values(): pts.sort()
    unmatched_shape = sorted({trip.get("shape_id", "") for trip in trips.values()
                              if trip.get("shape_id") and trip["shape_id"] not in shape_points})
    if errors:
        raise ValueError("GTFS audit failed:\n- " + "\n- ".join(errors[:30]))

    route_summary = []
    for route_id, route in sorted(routes.items()):
        route_trips = [trip for trip in trips.values() if trip["route_id"] == route_id]
        spans = [ordered[t["trip_id"]][-1]["arrival"] - ordered[t["trip_id"]][0]["departure"]
                 for t in route_trips]
        route_summary.append({"route_id": route_id,
            "short_name": route.get("route_short_name", ""),
            "long_name": route.get("route_long_name", ""),
            "trip_templates": len(route_trips),
            "directions": dict(sorted((str(key), count) for key, count in
                __import__("collections").Counter(t.get("direction_id", "") for t in route_trips).items())),
            "first_service_seconds": min((ordered[t["trip_id"]][0]["departure"] for t in route_trips), default=None),
            "last_service_seconds": max((ordered[t["trip_id"]][-1]["arrival"] for t in route_trips), default=None),
            "max_journey_seconds": max(spans, default=0)})
    feed_info = tables["feed_info"][0] if tables["feed_info"] else {}
    result = {
        "format_version": 1,
        "source_file": feed_zip.name,
        "source_sha256": hashlib.sha256(feed_zip.read_bytes()).hexdigest(),
        "feed_info": feed_info,
        "counts": {"routes": len(routes), "trips": len(trips), "stops": len(stops),
                   "stop_times": sum(map(len, ordered.values())), "shapes": len(shape_points),
                   "shape_points": sum(map(len, shape_points.values())),
                   "frequencies": len(frequencies)},
        "timezone": "Asia/Kolkata",
        "calendar": sorted(calendar, key=lambda r: r["service_id"]),
        "calendar_dates": sorted(exceptions, key=lambda r: (r["date"], r["service_id"])),
        "route_summary": route_summary,
        "frequencies": sorted(frequencies, key=lambda r: (r["trip_id"], r["start"])),
        "unmatched_shape_ids": unmatched_shape,
        "checks": {"foreign_keys": foreign_keys_valid, "stop_sequence_order": True,
                   "non_negative_travel_and_dwell": True, "required_tables": True},
        "limitations": ["Static GTFS does not report actual train positions or service disruptions.",
                        "exact_times=0 frequency windows are approximate headway service.",
                        "GTFS shapes may be sparse and should be checked against static track geometry."],
    }
    all_times = [value for rows in ordered.values() for row in rows
                 for value in (row["arrival"], row["departure"])]
    result["service_span_seconds"] = {"min": min(all_times), "max": max(all_times)} if all_times else {"min": None, "max": None}
    return result


def _normal_name(value: str) -> str:
    ascii_value = unicodedata.normalize("NFKD", value).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]", "", ascii_value)


def _distance_m(a: list[float], b: list[float]) -> float:
    from math import asin, cos, radians, sin, sqrt
    lat1, lat2 = radians(a[0]), radians(b[0])
    dlat, dlon = lat2 - lat1, radians(b[1] - a[1])
    value = sin(dlat / 2) ** 2 + cos(lat1) * cos(lat2) * sin(dlon / 2) ** 2
    return 12_742_000 * asin(min(1.0, sqrt(value)))


def _mapped_track_path(first: str, second: str, map_line: dict[str, Any],
                       tracks: dict[str, list[float]]) -> list[float] | None:
    """Join source map segments when an operating line passes unopened stops."""
    order = map_line.get("stations", [])
    try:
        start, end = order.index(first), order.index(second)
    except ValueError:
        return None
    if start == end:
        return None
    step = 1 if end > start else -1
    joined: list[float] = []
    cursor = start
    while cursor != end:
        a, b = order[cursor], order[cursor + step]
        path = tracks.get(f"{a}|{b}")
        if path is None:
            path = tracks.get(f"{b}|{a}")
            if path is not None:
                path = [coordinate for point in reversed(list(zip(path[::2], path[1::2])))
                        for coordinate in point]
        if path is None or len(path) < 4 or len(path) % 2:
            return None
        if joined:
            joined.extend(path[2:])
        else:
            joined.extend(path)
        cursor += step
    return joined


def build_runtime_data(feed_zip: Path, map_data: dict[str, Any]) -> dict[str, Any]:
    """Build a compact asset containing only GTFS line stations and their mapped rail paths."""
    city = map_data.get("city", map_data)
    current_line_ids = {"1": "purple", "2": "aqua", "3": "pink"}
    lines_by_short = {str(row.get("short", "")): row for row in city.get("lines", [])
                      if row.get("id") == current_line_ids.get(str(row.get("short", "")))}
    stations_source = city.get("stations", {})
    name_to_station: dict[str, str] = {}
    for station_id, station in stations_source.items():
        for label in [station.get("name", {}).get("en", ""), *station.get("alias", [])]:
            if label:
                name_to_station[_normal_name(label)] = station_id

    with ZipFile(feed_zip) as archive:
        routes = _table(archive, "routes.txt")
        trips = _table(archive, "trips.txt")
        stops = _table(archive, "stops.txt")
        stop_times = _table(archive, "stop_times.txt")
        calendar = _table(archive, "calendar.txt")
        exceptions = _table(archive, "calendar_dates.txt", False)
        frequencies = _table(archive, "frequencies.txt", False)
        feed_info = _table(archive, "feed_info.txt", False)

    stop_by_id = {row["stop_id"]: row for row in stops}
    trips_by_id = {row["trip_id"]: row for row in trips}
    times_by_trip: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for row in stop_times:
        times_by_trip[row["trip_id"]].append({
            "stop_id": row["stop_id"], "arrival": parse_gtfs_time(row["arrival_time"]),
            "departure": parse_gtfs_time(row["departure_time"]), "sequence": int(row["stop_sequence"]),
        })
    for rows in times_by_trip.values(): rows.sort(key=lambda row: row["sequence"])
    frequency_by_trip: dict[str, list[dict[str, int]]] = defaultdict(list)
    for row in frequencies:
        frequency_by_trip[row["trip_id"]].append({
            "start": parse_gtfs_time(row["start_time"]), "end": parse_gtfs_time(row["end_time"]),
            "headway": int(row["headway_secs"]), "exact": int(row.get("exact_times", "0") or 0),
        })

    output_lines = []
    for route in sorted(routes, key=lambda row: row.get("route_short_name", "")):
        short = route.get("route_short_name", "")
        map_line = lines_by_short.get(short)
        if map_line is None or short not in {"1", "2", "3"}:
            continue
        station_id_by_gtfs: dict[str, str] = {}
        for map_station_id in map_line.get("stations", []):
            source_station = stations_source.get(map_station_id, {})
            names = [source_station.get("name", {}).get("en", ""), *source_station.get("alias", [])]
            for stop in stops:
                if _normal_name(stop["stop_name"]) in {_normal_name(name) for name in names if name}:
                    station_id_by_gtfs[stop["stop_id"]] = map_station_id
        if short == "3":
            # The bundled GTFS is older than PITCMRL's current passenger
            # timetable: omit not-yet-open stations and include the two
            # Balewadi stations now listed by the operator.
            ordered_map_ids = list(PINK_STATION_IDS)
            if any(station_id not in stations_source for station_id in ordered_map_ids):
                raise ValueError("supplied map is missing a current Pink Line station")
            pink_station_names = {
                station_id: stations_source[station_id].get("name", {}).get("en", station_id)
                for station_id in ordered_map_ids
            }
        else:
            route_trips = [trip for trip in trips if trip["route_id"] == route["route_id"]]
            representative = next((trip for trip in route_trips if trip.get("direction_id") == "0"), route_trips[0] if route_trips else None)
            if representative is None:
                continue
            ordered_ids = [row["stop_id"] for row in times_by_trip[representative["trip_id"]]]
            ordered_map_ids = [station_id_by_gtfs.get(stop_id) for stop_id in ordered_ids]
            if any(station_id is None for station_id in ordered_map_ids):
                raise ValueError(f"could not match all {short} GTFS stops to the supplied map")
            if any(station_id not in map_line.get("stations", []) for station_id in ordered_map_ids):
                raise ValueError(f"GTFS {short} stations do not follow the supplied map line")

        segments: list[list[list[float]]] = []
        endpoint_gaps: list[tuple[float, str]] = []
        tracks = city.get("tracks", {})
        for first, second in zip(ordered_map_ids, ordered_map_ids[1:]):
            path = tracks.get(f"{first}|{second}")
            if path is None:
                path = tracks.get(f"{second}|{first}")
                if path is not None:
                    path = [coordinate for point in reversed(list(zip(path[::2], path[1::2])))
                            for coordinate in point]
            if path is None:
                path = _mapped_track_path(first, second, map_line, tracks)
            if path is None or len(path) < 4 or len(path) % 2:
                raise ValueError(f"missing mapped track segment: {first} to {second}")
            segment = [[float(path[i]), float(path[i + 1])] for i in range(0, len(path), 2)]
            first_geo = stations_source[first].get("geo")
            second_geo = stations_source[second].get("geo")
            if first_geo and second_geo and _distance_m(segment[0], first_geo) + _distance_m(segment[-1], second_geo) > _distance_m(segment[-1], first_geo) + _distance_m(segment[0], second_geo):
                segment.reverse()
            if first_geo:
                endpoint_gaps.append((_distance_m(segment[0], first_geo), f"{first} track start"))
            if second_geo:
                endpoint_gaps.append((_distance_m(segment[-1], second_geo), f"{second} track end"))
            segments.append(segment)

        max_gap, max_gap_station = max(endpoint_gaps, default=(0.0, "unknown"))
        if max_gap > 500:
            raise ValueError(f"{short} map track misses {max_gap_station} by {max_gap:.1f} m")

        output_station_rows = ([{"id": station_id, "name": pink_station_names[station_id],
                                 "map_id": station_id} for station_id in ordered_map_ids]
                               if short == "3" else
                               [{"id": stop_id, "name": stop_by_id[stop_id]["stop_name"],
                                 "map_id": station_id_by_gtfs[stop_id]} for stop_id in ordered_ids])
        output_lines.append({
            "id": map_line["id"], "name": map_line.get("name", {}).get("en", f"Line {short}"),
            "short": short, "color": map_line.get("colorDark", map_line.get("color", "#ffffff")),
            "stations": output_station_rows,
            "segments": segments,
            "max_station_track_gap_m": round(max_gap, 1),
        })

    line_ids = {row["route_id"]: lines_by_short.get(row.get("route_short_name", ""), {}).get("id")
                for row in routes}
    pink_enabled = any(row["id"] == "pink" for row in output_lines)
    pink_route = next((route for route in routes if route.get("route_short_name") == "3"), None)
    selected_route_ids = {route["route_id"] for route in routes
                          if line_ids.get(route["route_id"]) in {line["id"] for line in output_lines}}
    stop_ids = sorted({row["stop_id"] for trip in trips
                       if trip["route_id"] in selected_route_ids and
                       (not pink_enabled or trip["route_id"] != (pink_route or {}).get("route_id"))
                       for row in times_by_trip[trip["trip_id"]]})
    if pink_enabled:
        stop_ids = sorted(set(stop_ids).union(PINK_STATION_IDS))
    stop_index = {stop_id: index for index, stop_id in enumerate(stop_ids)}
    stop_catalog = []
    for stop_id in stop_ids:
        if stop_id in stop_by_id:
            stop = stop_by_id[stop_id]
            stop_catalog.append([stop_id, stop["stop_name"], float(stop["stop_lat"]), float(stop["stop_lon"])])
        else:
            station = stations_source[stop_id]
            geo = station.get("geo")
            if not geo or len(geo) < 2:
                raise ValueError(f"missing map coordinates for Pink station {stop_id}")
            stop_catalog.append([stop_id, station.get("name", {}).get("en", stop_id), float(geo[0]), float(geo[1])])
    journeys = []
    for trip in trips:
        line_id = line_ids.get(trip["route_id"])
        if line_id not in {row["id"] for row in output_lines}:
            continue
        if pink_enabled and line_id == "pink":
            continue
        journey_stops = []
        for stop_time in times_by_trip[trip["trip_id"]]:
            stop = stop_by_id[stop_time["stop_id"]]
            journey_stops.append([stop_index[stop["stop_id"]], stop_time["arrival"], stop_time["departure"]])
        frequency_rows = [[row["start"], row["end"], row["headway"], row["exact"]]
                          for row in frequency_by_trip.get(trip["trip_id"], [])]
        journeys.append([trip["trip_id"], trip["route_id"], trip["service_id"],
                         trip.get("direction_id", ""), trip.get("trip_headsign", ""),
                         journey_stops, frequency_rows])
    if pink_enabled and pink_route is not None:
        pink_calendars = [row for row in calendar if row["service_id"] in
                          {trip["service_id"] for trip in trips if trip["route_id"] == pink_route["route_id"]}]
        for calendar_row in pink_calendars:
            service_id = calendar_row["service_id"]
            is_sunday = calendar_row.get("sunday") == "1" and all(
                calendar_row.get(day) == "0" for day in
                ("monday", "tuesday", "wednesday", "thursday", "friday", "saturday"))
            frequency_service = "SU" if is_sunday else "MF"
            for direction, station_ids, terminal, offsets_key, headsign in (
                ("maan_to_district_court", PINK_STATION_IDS, _clock(6, 0), "maan_to_district_court", "District Court"),
                ("district_court_to_maan", tuple(reversed(PINK_STATION_IDS)), _clock(6, 0), "district_court_to_maan", "Maan"),
            ):
                offsets = PINK_TERMINAL_OFFSETS_MINUTES[offsets_key]
                stop_rows = [[stop_index[station_id], terminal + offset * 60, terminal + offset * 60]
                             for station_id, offset in zip(station_ids, offsets)]
                journey_id = f"pink-current-{service_id}-{direction}"
                journeys.append([journey_id, pink_route["route_id"], service_id,
                                 "0" if direction == "maan_to_district_court" else "1",
                                 headsign, stop_rows,
                                 pink_frequency_windows(frequency_service, direction)])

                # The terminal last-train departures are explicit in PITCMRL's
                # station-wise table. Keep these exact endpoints separate from
                # the approximate intermediate headway instances.
                last_start = _clock(22, 30) if direction == "maan_to_district_court" else _clock(23, 40)
                last_rows = [[stop_index[station_id], last_start + offset * 60, last_start + offset * 60]
                             for station_id, offset in zip(station_ids, offsets)]
                journeys.append([f"pink-final-{service_id}-{direction}", pink_route["route_id"], service_id,
                                 "0" if direction == "maan_to_district_court" else "1",
                                 headsign, last_rows, []])
    return {"version": 1, "timezone": "Asia/Kolkata",
            "feed_version": feed_info[0].get("feed_version", "") if feed_info else "",
            "source_sha256": hashlib.sha256(Path(feed_zip).read_bytes()).hexdigest(),
            "map_source_as_of": city.get("asOf", ""),
            "pink_timetable_source": PINK_OPERATOR_TIMETABLE if pink_enabled else "",
            "pink_last_train_source": PINK_OPERATOR_LAST_TRAINS if pink_enabled else "",
            "pink_timetable_checked": "2026-12-06" if pink_enabled else "",
            "geometry_attribution": "© OpenStreetMap contributors (ODbL); supplied Pune Metro network file",
            "calendar": [{"id": row["service_id"], "weekdays": [key for key in
                ("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday") if row.get(key) == "1"],
                "start": _date(row["start_date"]), "end": _date(row["end_date"])} for row in calendar],
            "exceptions": [{"service": row["service_id"], "date": _date(row["date"]),
                            "type": int(row["exception_type"])} for row in exceptions],
            "routes": [{"id": route["route_id"], "line": line_ids[route["route_id"]],
                        "name": route.get("route_long_name", "")} for route in routes
                       if line_ids.get(route["route_id"]) in {line["id"] for line in output_lines}],
            "stops": stop_catalog,
            "lines": output_lines, "journeys": journeys,
            "limitations": ["Positions are schedule estimates, not observed train locations.",
                            "Pink frequency instances use the operator's published headways and are not exact train departure identities.",
                            "Pink station passage intervals are derived from rounded last-train station timings; other trips may vary."]}


def render_runtime_json(data: dict[str, Any]) -> str:
    return json.dumps(data, ensure_ascii=False, separators=(",", ":"), sort_keys=True) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("feed", type=Path)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--map-json", type=Path, help="optional local station/track map JSON")
    parser.add_argument("--runtime-output", type=Path, help="write filtered runtime asset JSON")
    args = parser.parse_args()
    report = audit_feed(args.feed)
    rendered = json.dumps(report, ensure_ascii=False, sort_keys=True, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(rendered, encoding="utf-8", newline="\n")
    else:
        print(rendered, end="")
    if args.runtime_output:
        if not args.map_json:
            parser.error("--runtime-output requires --map-json")
        map_data = json.loads(args.map_json.read_text(encoding="utf-8"))
        runtime = build_runtime_data(args.feed, map_data)
        runtime["map_source_sha256"] = hashlib.sha256(args.map_json.read_bytes()).hexdigest()
        args.runtime_output.parent.mkdir(parents=True, exist_ok=True)
        args.runtime_output.write_text(render_runtime_json(runtime), encoding="utf-8", newline="\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
