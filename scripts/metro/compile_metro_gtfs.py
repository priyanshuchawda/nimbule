#!/usr/bin/env python3
"""Audit a local GTFS ZIP and emit deterministic schedule/map input JSON."""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
from collections import defaultdict
from pathlib import Path
from typing import Any
from zipfile import ZipFile

REQUIRED = ("routes.txt", "trips.txt", "stops.txt", "stop_times.txt", "calendar.txt")
TIME = re.compile(r"^(\d{1,3}):(\d{2}):(\d{2})$")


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


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("feed", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    report = audit_feed(args.feed)
    rendered = json.dumps(report, ensure_ascii=False, sort_keys=True, indent=2) + "\n"
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(rendered, encoding="utf-8", newline="\n")
    else:
        print(rendered, end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
