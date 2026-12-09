#!/usr/bin/env python3
"""Build the corrected long-form Route 133A UP stop-time master."""
from __future__ import annotations

import csv
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CAPTURES = ROOT / "captures" / "transit-timetables"
BUS_DATA = ROOT / "bus-timetables"
CORRECTIONS = BUS_DATA / "133a-up-manual-time-corrections.csv"
OUTPUT = BUS_DATA / "133a-up-master-timetable.csv"
AUDIT = BUS_DATA / "133a-up-correction-audit.csv"

# These are the captured stops from the owner's correction tables. Raw OCR
# captures remain unchanged; the manual correction ledger overlays them.
SOURCES = [
    (1, "Ma.Na.Pa Shramik Bhavan", "20261208-230357-133a-up-manapa-sainathnagar-manual", "times.csv"),
    (2, "Kumbharwada", "20261208-230656-133a-up-kumbharwada-sainathnagar", "times.csv"),
    (3, "Gadital", "20261208-231805-133a-gadital-sainathnagar", "times.csv"),
    (4, "Pune Station Sassoon Hospital", "20261208-231906-133a-pune-station-sassoon-sainathnagar", "times.csv"),
    (5, "Pune Station Nagar Road", "20261208-232006-133a-pune-station-nagar-road-sainathnagar", "times.csv"),
    (6, "Ruby Hall Clinic", "20261208-232126-133a-ruby-hall-sainathnagar", "times.csv"),
    (7, "Gurupasad Bungalow", "20261208-232242-133a-gurupasad-bungalow-sainathnagar", "times.csv"),
    (8, "Bund Garden", "20261208-232346-133a-bund-garden-mahatma-gandhi-udyan-sainathnagar", "times.csv"),
    (9, "Yerwada", "20261208-232447-133a-yerwada-sainathnagar", "times.csv"),
    (10, "Gunjan Corner", "20261208-232554-133a-gunjan-corner-sainathnagar", "times.csv"),
    (11, "Wadia Bungalow", "20261208-232656-133a-wadia-bungalow-sainathnagar", "times.csv"),
    (12, "Shastrinagar", "20261208-232941-133a-shastrinagar-sainathnagar", "times.csv"),
    (13, "Ramwadi Jakat Naka", "20261208-233055-133a-ramwadi-jakat-naka-sainathnagar", "times.csv"),
    (14, "Ramwadi Metro Station", "20261208-233329-133a-ramwadi-metro-sainathnagar", "times.csv"),
    (15, "Vadgaon Sheri Phata", "20261208-233810-133a-vadgaon-sheri-phata-sainathnagar", "times.csv"),
    (16, "Viman Nagar Corner", "20261208-233646-133a-viman-nagar-corner-sainathnagar", "times.csv"),
    (17, "5 Wa Mile", "20261208-233932-133a-5-wa-mile-sainathnagar", "times.csv"),
    (18, "Tata Guardroom", "20261208-234133-133a-tata-guardroom-sainathnagar", "times.csv"),
    (19, "Sunita Nagar", "20261208-234251-133a-sunita-nagar-sainathnagar", "times.csv"),
    (20, "Sundarabai School", "20261208-234421-133a-sundarabai-school-sainathnagar", "times.csv"),
    (21, "Ganeshnagar Anand Park", "20261208-234537-133a-ganeshnagar-anand-park-sainathnagar", "times.csv"),
    (22, "Karehar Company", "20261208-234644-133a-karehar-company-sainathnagar", "times.csv"),
    (23, "Raghuveer Nagar", "20261208-234848-133a-raghuveer-nagar-sainathnagar", "times.csv"),
    (24, "Alekar Ware Housing", "20261208-235218-133a-up-alekar-ware-housing-sainathnagar", "departures.csv"),
    (25, "Sos Jog Engineering", "20261209-000009-133a-up-sos-jog-engineering-company-sainathnagar", "departures.csv"),
    (26, "Vishnu Udyog", "20261209-000245-133a-up-vishnu-udyog-sainathnagar", "departures.csv"),
    (27, "Sainathnagar Chowk", "20261209-000522-133a-up-sainathnagar-chowk-columbia-hospital", "departures.csv"),
    (28, "Raghoba Patil Nagar", "20261209-000816-133a-up-raghoba-patil-nagar-sainathnagar", "departures.csv"),
    (29, "Gagan Honda Showroom", "20261209-000929-133a-up-gagan-honda-showroom-sainathnagar", "departures.csv"),
]
DESTINATION = "Sainathnagar Columbia Hospital"


def read_csv(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8-sig", newline="") as handle:
        return list(csv.DictReader(handle))


def write_csv(path: Path, fields: list[str], rows: list[dict[str, str]]) -> None:
    with path.open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main() -> None:
    corrections = read_csv(CORRECTIONS)
    master: dict[tuple[int, str], dict[str, str]] = {}
    sources_by_order = {order: (stop, folder, filename) for order, stop, folder, filename in SOURCES}

    for order, stop, folder_name, filename in SOURCES:
        source_path = CAPTURES / folder_name / filename
        if not source_path.is_file():
            raise FileNotFoundError(source_path)
        summary_path = source_path.parent / "summary.json"
        quality = "SCREEN_CAPTURE_OCR"
        if summary_path.is_file():
            summary = json.loads(summary_path.read_text(encoding="utf-8"))
            if summary.get("complete") is True:
                quality = "SCREEN_CAPTURE_COMPLETE"
            elif summary.get("complete") is False:
                quality = "SCREEN_CAPTURE_PARTIAL"
        for row in read_csv(source_path):
            time = row.get("time", "").strip()
            if len(time) != 5 or time[2] != ":":
                continue
            key = (order, time)
            master[key] = {
                "route": "133A", "direction": "UP", "stop_order": str(order),
                "stop": stop, "event_type": "DEPARTURE", "time": time,
                "destination": DESTINATION, "quality_status": quality,
                "source_file": f"captures/transit-timetables/{folder_name}/{filename}",
                "notes": "Raw capture retained unchanged",
            }

    audit_rows: list[dict[str, str]] = []
    for correction in corrections:
        order = int(correction["stop_order"])
        stop, folder_name, filename = sources_by_order[order]
        if correction["stop"] != stop:
            raise ValueError(f"Correction stop mismatch at order {order}: {correction['stop']!r} != {stop!r}")
        time = correction["time"].strip()
        if not time:
            continue
        key = (order, time)
        action = correction["action"].strip().upper()
        if action == "ADD":
            if key in master:
                result = "ALREADY_PRESENT"
            else:
                master[key] = {
                    "route": "133A", "direction": "UP", "stop_order": str(order),
                    "stop": stop, "event_type": "DEPARTURE", "time": time,
                    "destination": DESTINATION, "quality_status": "OWNER_CONFIRMED_ADDITION",
                    "source_file": "bus-timetables/133a-up-manual-time-corrections.csv",
                    "notes": "Owner correction image; added to cleaned master",
                }
                result = "ADDED"
        elif action == "REMOVE":
            if key in master:
                del master[key]
                result = "REMOVED"
            else:
                result = "NOT_PRESENT"
        elif action == "REMOVE_DUPLICATE":
            # Master rows are unique by stop/time, so duplicate OCR rows have
            # already collapsed while reading the source captures. Keep the
            # single valid departure and record this cleanup instruction.
            result = "DUPLICATE_ALREADY_COLLAPSED" if key in master else "NOT_PRESENT"
        else:
            raise ValueError(f"Unsupported correction action: {action}")
        audit_rows.append({
            "route": "133A", "direction": "UP", "stop_order": str(order),
            "stop": stop, "action": action, "time": time,
            "result": result, "correction_source": correction["correction_source"],
            "capture_source": f"captures/transit-timetables/{folder_name}/{filename}",
        })

    # Owner confirmed that the bus reaches Columbia Hospital one minute after
    # Gagan Honda Showroom. Keep this as a clearly marked derived arrival.
    gagan_rows = [row for row in master.values() if row["stop_order"] == "29"]
    for row in gagan_rows:
        hour, minute = map(int, row["time"].split(":"))
        minute += 1
        if minute == 60:
            hour += 1
            minute = 0
        arrival_time = f"{hour:02d}:{minute:02d}"
        master[(30, arrival_time)] = {
            "route": "133A", "direction": "UP", "stop_order": "30",
            "stop": "Columbia Hospital", "event_type": "DERIVED_ARRIVAL",
            "time": arrival_time, "destination": DESTINATION,
            "quality_status": "OWNER_CONFIRMED_DERIVED",
            "source_file": "owner-confirmed terminal offset",
            "notes": "One minute after Gagan Honda Showroom, per owner",
        }

    master_rows = sorted(master.values(), key=lambda row: (int(row["stop_order"]), row["time"]))
    write_csv(OUTPUT, ["route", "direction", "stop_order", "stop", "event_type", "time", "destination", "quality_status", "source_file", "notes"], master_rows)
    write_csv(AUDIT, ["route", "direction", "stop_order", "stop", "action", "time", "result", "correction_source", "capture_source"], audit_rows)
    print(f"Wrote {OUTPUT.relative_to(ROOT)}: {len(master_rows)} stop-time rows across {len(SOURCES)} stops")
    print(f"Wrote {AUDIT.relative_to(ROOT)}: {len(audit_rows)} correction actions")
    for order, stop, _, _ in SOURCES:
        count = sum(1 for row in master_rows if int(row["stop_order"]) == order)
        print(f"{order:02d} {stop}: {count} departures")
    for row in audit_rows:
        if row["result"] in {"ALREADY_PRESENT", "NOT_PRESENT"}:
            print(f"REVIEW {row['stop']}: {row['action']} {row['time']} -> {row['result']}")


if __name__ == "__main__":
    main()
