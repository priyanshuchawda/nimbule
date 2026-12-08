#!/usr/bin/env python3
"""Build a provenance-preserving long-form Route 165 stop-time ledger."""
from __future__ import annotations
import csv
import json
import re
from collections import defaultdict
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CAPTURES = ROOT / "captures" / "transit-timetables"
BUS_DATA = ROOT / "bus-timetables"
OUTPUT = BUS_DATA / "165-master-timetable.csv"

FIELDS = [
    "route", "direction", "stop_order", "stop", "event_type", "time", "destination",
    "source_stop", "source_type", "quality_status", "observed_date",
    "source_count", "sources", "source_pages", "notes",
]
# Owner-verified order for the Vadgaon Sheri -> Ma.Na.Pa corridor.
# The terminal arrival uses the same stop order as its departure event.
MANAPA_STOP_ORDER = {
    "Vadgaon Sheri": 1,
    "Datta Mandir Vadgaon Sheri": 2,
    "Match Well Company": 3,
    "Sainik Wadi": 4,
    "6 Vrundavan": 5,
    "Vadgaon Sheri Phata": 6,
    "Ramwadi Metro Station": 7,
    "Shastrinagar": 8,
    "6 Wadia Bungalow": 9,
    "Gunjan Corner": 10,
    "Yerwada": 11,
    "Bund Garden ICICI Bank": 12,
    "S Wadia College (Dhole Patil": 13,
    "Ruby Hall Clinic": 14,
    "Alankar Talkies": 15,
    "Income Tax Office": 16,
    "GPO": 17,
    "Collector Kacheri": 18,
    "6 Gadital": 19,
    "S Kumbharwada": 20,
    "Ma.Na.Pa Bhavan": 21,
}
records: dict[tuple[str, ...], dict] = {}
stop_csv_times: dict[str, set[str]] = defaultdict(set)


def norm_destination(value: str) -> str:
    packed = re.sub(r"[^a-z0-9]", "", value.lower())
    if "manapa" in packed:
        return "Ma.Na.Pa Bhavan"
    if "vadgaon" in packed:
        return "Vadgaon Sheri"
    return value.strip()


def direction_for(destination: str) -> str:
    if destination == "Ma.Na.Pa Bhavan":
        return "toward Ma.Na.Pa Bhavan"
    if destination == "Vadgaon Sheri":
        return "toward Vadgaon Sheri"
    return "destination unclear"


def add(row: dict, source: str, page: str = "", note: str = "") -> None:
    key = tuple(str(row.get(k, "")) for k in ("route", "direction", "stop", "event_type", "time", "destination"))
    if key not in records:
        records[key] = {**{field: "" for field in FIELDS}, **row, "source_count": 0, "sources": set(), "source_pages": set(), "notes": set()}
    item = records[key]
    item["source_count"] += 1
    item["sources"].add(source)
    if page:
        item["source_pages"].add(page)
    if note:
        item["notes"].add(note)
    # Highest-confidence source wins the row's status/type, while all provenance stays attached.
    rank = {"SCREEN_CAPTURE_COMPLETE": 4, "MANUAL_TEXT_TRANSCRIPTION": 3,
            "SCREEN_CAPTURE_END_UNVERIFIED": 2, "SCREEN_CAPTURE_PARTIAL": 1,
            "OCR_CANDIDATE_UNCONFIRMED": 0, "OWNER_CONFIRMED_ADDITION": 5}
    old = item.get("quality_status", "")
    new = row.get("quality_status", "")
    if rank.get(new, -1) > rank.get(old, -1):
        item["quality_status"] = new
        item["source_type"] = row.get("source_type", "")
        item["observed_date"] = row.get("observed_date", "")
        if row.get("source_stop"):
            item["source_stop"] = row["source_stop"]


# All raw screen-capture CSVs. Exact repeated scan rows collapse by stop/direction/time,
# with every contributing session/page retained in the provenance columns.
for folder in sorted(CAPTURES.iterdir()):
    summary_file = folder / "summary.json"
    csv_file = folder / "departures.csv"
    if not summary_file.exists() or not csv_file.exists():
        continue
    summary = json.loads(summary_file.read_text(encoding="utf-8"))
    if str(summary.get("route")) != "165":
        continue
    stop = str(summary.get("departure_stop") or "").strip()
    session_destination = norm_destination(str((summary.get("departures") or [{}])[0].get("destination", "")))
    if not stop or session_destination not in {"Ma.Na.Pa Bhavan", "Vadgaon Sheri"}:
        continue
    complete = summary.get("complete") is True
    status = "SCREEN_CAPTURE_COMPLETE" if complete else (
        "SCREEN_CAPTURE_PARTIAL" if summary.get("complete") is False else "SCREEN_CAPTURE_END_UNVERIFIED")
    date = folder.name[:8]
    try:
        date = datetime.strptime(date, "%Y%m%d").date().isoformat()
    except ValueError:
        pass
    with csv_file.open(encoding="utf-8-sig", newline="") as handle:
        for r in csv.DictReader(handle):
            time = str(r.get("time", "")).strip()
            if not re.fullmatch(r"\d{2}:\d{2}", time):
                continue
            destination = norm_destination(str(r.get("destination", session_destination)))
            # If OCR mangled only the destination label, use the session's stable destination.
            if destination not in {"Ma.Na.Pa Bhavan", "Vadgaon Sheri"}:
                destination = session_destination
            stop_csv_times[stop].add(time)
            notes = []
            if time < "05:00":
                notes.append("pre-05:00 time; verify OCR")
            if str(r.get("destination", "")).strip() != destination:
                notes.append("destination label normalized from OCR")
            add({
                "route": "165", "direction": direction_for(destination), "stop": stop,
                "event_type": "DEPARTURE", "time": time, "destination": destination,
                "source_stop": stop, "source_type": "screen OCR CSV", "quality_status": status,
                "observed_date": date,
            }, folder.name, str(r.get("screenshot", "")), "; ".join(notes))

# Older manually transcribed Moovit timetable lists for Route 165.
legacy_files = [BUS_DATA / "165-manapa-vadgaon-sheri.txt", BUS_DATA / "165-ramwadi-vadgaon-sheri.txt"]
for path in legacy_files:
    if not path.exists():
        continue
    text = path.read_text(encoding="utf-8")
    header = next((line for line in text.splitlines() if line.startswith("# PMPML 165")), "")
    route_text = header.split("·", 1)[-1].strip() if "·" in header else ""
    parts = re.split(r"\s*→\s*", route_text)
    if len(parts) != 2:
        continue
    stop, destination = (p.strip() for p in parts)
    destination = norm_destination(destination)
    for line in text.splitlines():
        time = line.strip()
        if not re.fullmatch(r"\d{2}:\d{2}", time):
            continue
        add({
            "route": "165", "direction": direction_for(destination), "stop": stop,
            "event_type": "DEPARTURE", "time": time, "destination": destination,
            "source_stop": stop, "source_type": "manual text transcription",
            "quality_status": "MANUAL_TEXT_TRANSCRIPTION", "observed_date": "2026-09-05",
        }, path.name, "", "Moovit transcription; source date in text header")

# OCR-only candidates: retain only departure times absent from every structured capture for that stop.
for folder in sorted(CAPTURES.iterdir()):
    summary_file = folder / "summary.json"
    if not summary_file.exists():
        continue
    summary = json.loads(summary_file.read_text(encoding="utf-8"))
    if str(summary.get("route")) != "165":
        continue
    stop = str(summary.get("departure_stop") or "").strip()
    if not stop:
        continue
    pages = sorted(folder.glob("page-*.txt"))
    for page in pages:
        lines = page.read_text(encoding="utf-8", errors="replace").splitlines()
        for i, line in enumerate(lines):
            if "Ma.Na.Pa" not in line and "Bhavan" not in line:
                continue
            context = " ".join(lines[max(0, i - 1):i + 2])
            for h, m in re.findall(r"(?<!\d)(\d{1,2}):([0-5]\d)(?!\d)", context):
                hour = int(h)
                if hour > 23:
                    continue
                time = f"{hour:02d}:{m}"
                if time in stop_csv_times[stop]:
                    continue
                add({
                    "route": "165", "direction": direction_for("Ma.Na.Pa Bhavan"),
                    "stop": stop, "event_type": "DEPARTURE", "time": time,
                    "destination": "Ma.Na.Pa Bhavan", "source_stop": stop,
                    "source_type": "OCR page text", "quality_status": "OCR_CANDIDATE_UNCONFIRMED",
                    "observed_date": folder.name[:8],
                }, folder.name, page.name, "OCR text candidate absent from parsed CSV; confirm manually")

# Add the owner's requested +1 minute Kumbharwada-to-terminal derived arrival rows.
derived_file = BUS_DATA / "165-s-kumbharwada-to-manapa-derived-arrivals.csv"
if derived_file.exists():
    with derived_file.open(encoding="utf-8-sig", newline="") as handle:
        for r in csv.DictReader(handle):
            add({
                "route": "165", "direction": "toward Ma.Na.Pa Bhavan",
                "stop": "Ma.Na.Pa Bhavan", "event_type": "DERIVED_ARRIVAL",
                "time": r["derived_arrival_time"], "destination": "Ma.Na.Pa Bhavan",
                "source_stop": r["observed_stop"], "source_type": "derived +1 minute offset",
                "quality_status": "DERIVED_FROM_OWNER_OFFSET", "observed_date": "2026-12-06",
            }, derived_file.name, r.get("source_capture", ""),
               "Derived from S Kumbharwada departure time + 1 minute; not an independent observation")

# Add owner-provided +34 minute Ma.Na.Pa -> Vadgaon Sheri terminal arrivals.
# Keep these distinct from captured departure events and preserve the offset provenance.
up_derived_file = BUS_DATA / "165-manapa-to-vadgaon-sheri-derived-arrivals.csv"
if up_derived_file.exists():
    with up_derived_file.open(encoding="utf-8-sig", newline="") as handle:
        for r in csv.DictReader(handle):
            add({
                "route": "165", "direction": "toward Vadgaon Sheri",
                "stop": "Vadgaon Sheri", "event_type": "DERIVED_ARRIVAL",
                "time": r["derived_arrival_time"], "destination": "Vadgaon Sheri",
                "source_stop": r["observed_stop"], "source_type": "derived +34 minute offset",
                "quality_status": "DERIVED_FROM_OWNER_OFFSET", "observed_date": "2026-12-08",
            }, up_derived_file.name, r.get("source_capture", ""),
               "Owner-provided Vadgaon Sheri arrival derived from Ma.Na.Pa departure +34 minutes; not independently observed")

# Apply explicit owner corrections after merging raw sources.
corrections = BUS_DATA / "165-manual-time-corrections.csv"
if corrections.exists():
    with corrections.open(encoding="utf-8-sig", newline="") as handle:
        corrections_rows = list(csv.DictReader(handle))
    # Apply removals before additions. Owner additions also promote an OCR candidate
    # with the same stop/time to owner-confirmed status via the normal add/merge path.
    for correction in corrections_rows:
        action = correction.get("action", "").upper()
        if action == "REMOVE_STOP":
            target_route = correction.get("route", "165")
            target_direction = correction.get("direction", "toward Ma.Na.Pa Bhavan")
            target_stop = correction.get("stop", "")
            for key in list(records):
                if key[0] == target_route and key[1] == target_direction and key[2] == target_stop:
                    del records[key]
            continue
        if action != "REMOVE":
            continue
        target = tuple(correction.get(k, "") for k in ("route", "direction", "stop", "event_type", "time"))
        for key in list(records):
            if key[:5] == target:
                del records[key]
    for correction in corrections_rows:
        if correction.get("action", "").upper() != "ADD":
            continue
        stop = correction.get("stop", "")
        event_type = correction.get("event_type", "DEPARTURE")
        source_stop = "S Kumbharwada" if event_type == "DERIVED_ARRIVAL" else stop
        add({
            "route": correction.get("route", "165"),
            "direction": correction.get("direction", "toward Ma.Na.Pa Bhavan"),
            "stop": stop,
            "event_type": event_type,
            "time": correction.get("time", ""),
            "destination": "Ma.Na.Pa Bhavan",
            "source_stop": source_stop,
            "source_type": "owner-confirmed manual addition",
            "quality_status": "OWNER_CONFIRMED_ADDITION",
            "observed_date": "2026-12-07",
        }, "165-manual-time-corrections.csv", "", correction.get("note", "Owner-confirmed timetable time"))

# Write stable long-form table: one row per stop event/time, not one row per physical bus trip.
rows = []
for item in records.values():
    row = dict(item)
    if row["direction"] == "toward Ma.Na.Pa Bhavan":
        row["stop_order"] = MANAPA_STOP_ORDER.get(row["stop"], "")
    elif row["direction"] == "toward Vadgaon Sheri":
        row["stop_order"] = {"Ma.Na.Pa Bhavan": 1, "Vadgaon Sheri": 21}.get(row["stop"], "")
    else:
        row["stop_order"] = ""
    row["sources"] = " | ".join(sorted(row["sources"]))
    row["source_pages"] = " | ".join(sorted(row["source_pages"]))
    row["notes"] = " | ".join(sorted(row["notes"]))
    rows.append(row)
rows.sort(key=lambda r: (
    0 if r["direction"] == "toward Ma.Na.Pa Bhavan" else 1,
    int(r["stop_order"]) if r["stop_order"] else 999,
    r["stop"].casefold(), r["event_type"], r["time"], r["quality_status"],
))
with OUTPUT.open("w", encoding="utf-8-sig", newline="") as handle:
    writer = csv.DictWriter(handle, fieldnames=FIELDS)
    writer.writeheader()
    writer.writerows(rows)

print(f"Wrote {OUTPUT.relative_to(ROOT)}: {len(rows)} unique stop-time rows")
from collections import Counter
print("Status counts:", dict(Counter(r['quality_status'] for r in rows)))
print("Stop/event counts:")
for key, count in sorted(Counter((r['direction'], r['stop'], r['event_type']) for r in rows).items()):
    print(f"  {key[0]} | {key[1]} | {key[2]}: {count}")
