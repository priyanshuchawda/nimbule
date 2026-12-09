#!/usr/bin/env python3
"""Build the corrected long-form Route 133A DOWN stop-time master.

Raw ADB/Tesseract captures are immutable inputs. Owner corrections are overlaid
from a CSV ledger; duplicate OCR sightings collapse to one stop/time record.
"""
from __future__ import annotations

import csv
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CAPTURES = ROOT / "captures" / "transit-timetables"
DATA = ROOT / "bus-timetables"
CORRECTIONS = DATA / "133a-down-manual-time-corrections.csv"
OUTPUT = DATA / "133a-down-master-timetable.csv"
AUDIT = DATA / "133a-down-correction-audit.csv"

SOURCES = [
    (1, "Sainathnagar Columbia Hospital", "20261209-002722-133a-down-sainathnagar-to-manapa-verified"),
    (2, "Gagan Honda Showroom", "20261209-002833-133a-down-gagan-honda-showroom-manapa"),
    (3, "Raghoba Patil Nagar", "20261209-002943-133a-down-raghoba-patil-nagar-manapa"),
    (4, "Sainathnagar Chowk", "20261209-003057-133a-down-sainathnagar-chowk-manapa"),
    (5, "Vishnu Udyog", "20261209-003239-133a-down-vishnu-udyog-manapa"),
    (6, "Sos Jog Engineering", "20261209-003435-133a-down-sos-jog-engineering-company-manapa"),
    (7, "Alekar Ware Housing", "20261209-004839-133a-down-alekar-ware-housing-manapa"),
    (8, "Raghuveer Nagar", "20261209-004952-133a-down-raghuveer-nagar-manapa"),
    (9, "Karehar Company", "20261209-005113-133a-down-karehar-company-manapa"),
    (10, "Ganeshnagar Anand Park", "20261209-005237-133a-down-ganeshnagar-anand-park-manapa"),
    (11, "Sundarabai School", "20261209-005338-133a-down-sundarabai-school-manapa"),
    (12, "Sunita Nagar", "20261209-005440-133a-down-sunita-nagar-manapa"),
    (13, "Tata Guardroom", "20261209-005536-133a-down-tata-guardroom-manapa"),
    (14, "5 Wa Mile", "20261209-005657-133a-down-5-wa-mile-manapa"),
    (15, "Viman Nagar Corner", "20261209-005819-133a-down-viman-nagar-corner-manapa"),
    (16, "Vadgaon Sheri Phata", "20261209-010000-133a-down-vadgaon-sheri-phata-manapa"),
    (17, "Ramwadi Metro Station", "20261209-010121-133a-down-ramwadi-metro-station-manapa"),
    (18, "Ramwadi Jakat Naka", "20261209-010239-133a-down-ramwadi-jakat-naka-manapa"),
    (19, "Shastrinagar", "20261209-010347-133a-down-shastrinagar-manapa"),
    (20, "Wadia Bungalow", "20261209-010452-133a-down-wadia-bungalow-manapa"),
    (21, "Gunjan Corner", "20261209-010652-133a-down-gunjan-corner-manapa"),
    (22, "Yerwada", "20261209-010837-133a-down-yerwada-manapa"),
    (23, "Bund Garden ICICI Bank", "20261209-010950-133a-down-bund-garden-icici-bank-manapa"),
    (24, "Wadia College", "20261209-011206-133a-down-wadia-college-dhole-patil-chowk-manapa"),
    (25, "Ruby Hall Clinic", "20261209-011515-133a-down-ruby-hall-clinic-manapa"),
    (26, "Alankar Talkies", "20261209-011619-133a-down-alankar-talkies-manapa"),
    (27, "Income Tax Office", "20261209-011737-133a-down-income-tax-office-manapa"),
    (28, "GPO", "20261209-011942-133a-down-gpo-manapa"),
    (29, "Collector Kacheri", "20261209-012129-133a-down-collector-kacheri-manapa"),
    (30, "Gadital", "20261209-012259-133a-down-gadital-manapa"),
    (31, "Kumbharwada", "20261209-012446-133a-down-kumbharwada-manapa"),
]
DESTINATION = "Ma.Na.Pa Bhavan"


def read_csv(path: Path) -> list[dict[str, str]]:
    with path.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def write_csv(path: Path, fields: list[str], rows: list[dict[str, str]]) -> None:
    with path.open("w", encoding="utf-8-sig", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main() -> None:
    source_by_order = {n: (stop, folder) for n, stop, folder in SOURCES}
    master: dict[tuple[int, str], dict[str, str]] = {}
    for order, stop, folder in SOURCES:
        path = CAPTURES / folder / "departures.csv"
        if not path.is_file():
            raise FileNotFoundError(path)
        summary_path = path.parent / "summary.json"
        summary = json.loads(summary_path.read_text(encoding="utf-8")) if summary_path.is_file() else {}
        quality = "SCREEN_CAPTURE_COMPLETE" if summary.get("complete") is True else "SCREEN_CAPTURE_OCR"
        for source_row in read_csv(path):
            time = source_row.get("time", "").strip()
            if len(time) != 5 or time[2] != ":":
                continue
            key = (order, time)
            master[key] = {
                "route": "133A", "direction": "DOWN", "stop_order": str(order),
                "stop": stop, "event_type": "DEPARTURE", "time": time,
                "destination": DESTINATION, "quality_status": quality,
                "source_file": f"captures/transit-timetables/{folder}/departures.csv",
                "notes": "Raw capture retained unchanged",
            }

    audit: list[dict[str, str]] = []
    for correction in read_csv(CORRECTIONS):
        order = int(correction["stop_order"])
        stop, folder = source_by_order[order]
        if correction["stop"] != stop:
            raise ValueError(f"Correction stop mismatch at #{order}: {correction['stop']} != {stop}")
        time = correction["time"].strip()
        action = correction["action"].strip().upper()
        key = (order, time)
        if action == "ADD":
            if key in master:
                result = "ALREADY_PRESENT"
            else:
                master[key] = {
                    "route": "133A", "direction": "DOWN", "stop_order": str(order),
                    "stop": stop, "event_type": "DEPARTURE", "time": time,
                    "destination": DESTINATION, "quality_status": "OWNER_CONFIRMED_ADDITION",
                    "source_file": CORRECTIONS.relative_to(ROOT).as_posix(),
                    "notes": "Added per owner correction table",
                }
                result = "ADDED"
        elif action == "REMOVE":
            if key in master:
                del master[key]
                result = "REMOVED"
            else:
                result = "NOT_PRESENT"
        elif action == "REMOVE_DUPLICATE":
            result = "DUPLICATE_SIGHTING_COLLAPSED" if key in master else "NOT_PRESENT"
        elif action == "PRESERVE":
            result = "PRESERVED_OWNER_OVERRIDE" if key in master else "NOT_PRESENT_TO_PRESERVE"
        else:
            raise ValueError(f"Unsupported correction action: {action}")
        audit.append({
            "route": "133A", "direction": "DOWN", "stop_order": str(order),
            "stop": stop, "action": action, "time": time, "result": result,
            "correction_source": correction["correction_source"],
            "capture_source": f"captures/transit-timetables/{folder}/departures.csv",
        })

    # The owner confirmed a two-minute Kumbharwada -> terminal run. Generate
    # terminal arrivals from the corrected Kumbharwada list, including 00:xx
    # times belonging to the last service that departed Columbia Hospital 23:50.
    terminal_order = 32
    for (order, time), row in list(master.items()):
        if order != 31:
            continue
        hour, minute = map(int, time.split(":"))
        minute += 2
        if minute >= 60:
            hour += 1
            minute -= 60
        arrival = f"{hour:02d}:{minute:02d}"
        master[(terminal_order, arrival)] = {
            "route": "133A", "direction": "DOWN", "stop_order": str(terminal_order),
            "stop": DESTINATION, "event_type": "DERIVED_ARRIVAL", "time": arrival,
            "destination": DESTINATION, "quality_status": "OWNER_CONFIRMED_DERIVED",
            "source_file": "owner-confirmed Kumbharwada +2 minutes",
            "notes": "Two minutes after Kumbharwada; 00:xx arrivals retained for 23:50 Columbia Hospital departure",
        }

    rows = sorted(master.values(), key=lambda r: (int(r["stop_order"]), r["time"]))
    fields = ["route", "direction", "stop_order", "stop", "event_type", "time", "destination", "quality_status", "source_file", "notes"]
    write_csv(OUTPUT, fields, rows)
    write_csv(AUDIT, ["route", "direction", "stop_order", "stop", "action", "time", "result", "correction_source", "capture_source"], audit)
    print(f"Wrote {OUTPUT.relative_to(ROOT)}: {len(rows)} rows")
    print(f"Wrote {AUDIT.relative_to(ROOT)}: {len(audit)} correction actions")
    print("Counts by stop:")
    for order, stop, _ in SOURCES:
        count = sum(1 for r in rows if int(r["stop_order"]) == order)
        print(f"{order:02} {stop}: {count}")
    print(f"32 {DESTINATION}: {sum(1 for r in rows if int(r['stop_order']) == terminal_order)} derived arrivals")
    for row in audit:
        if row["result"] in {"ALREADY_PRESENT", "NOT_PRESENT", "NOT_PRESENT_TO_PRESERVE"}:
            print(f"REVIEW {row['stop']}: {row['action']} {row['time']} -> {row['result']}")


if __name__ == "__main__":
    main()
