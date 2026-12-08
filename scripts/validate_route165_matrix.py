#!/usr/bin/env python3
"""Cross-check the owner timetable matrices against the OCR/manual master ledger."""

import csv
import re
from collections import defaultdict
from datetime import datetime, time
from pathlib import Path

from openpyxl import load_workbook


ROOT = Path(__file__).resolve().parents[1]
BOOK = ROOT / "bus-timetables" / "165-timetable-matrices-source.xlsx"
MASTER = ROOT / "bus-timetables" / "165-master-timetable.csv"


def key(name: str) -> str:
    name = re.sub(r"\s*\(derived[^)]*\)\s*$", "", name, flags=re.IGNORECASE)
    name = re.sub(r"^\s*\d+\s+", "", name)
    name = re.sub(r"^\s*S\s+", "", name, flags=re.IGNORECASE) if name.casefold().startswith("s ") else name
    text = re.sub(r"[^a-z0-9]+", " ", name.casefold()).strip()
    aliases = {
        "ma na pa bhavan": "ma na pa",
        "ma na pa dengle pul": "ma na pa",
        "ma na pa shramik bhavan": "ma na pa",
        "datta mandir vadgaon sheri": "datta mandir wadgaonsheri",
        "sainik wadi": "sainikwadi",
        "shastrinagar": "shastri nagar",
        "yerwada": "yerawada",
        "bund garden icici bank": "bundgarden",
        "bund garden mahatma gandhi udyan": "bundgarden",
        "s wadia college dhole patil": "wadia college",
        "pune station sassoon hospital": "sassoon hospital",
        "pune station towards nagar road": "pune station moledina stand",
        "ruby hall clinic": "ruby hall",
    }
    return aliases.get(text, text)


def minute(value):
    if isinstance(value, datetime):
        return f"{value.hour:02}:{value.minute:02}"
    if isinstance(value, time):
        return f"{value.hour:02}:{value.minute:02}"
    raise ValueError(f"Unexpected time cell: {value!r}")


def main():
    ledger = defaultdict(set)
    direction_name = {
        "DOWN": "toward Ma.Na.Pa Bhavan",
        "UP": "toward Vadgaon Sheri",
    }
    with MASTER.open(encoding="utf-8-sig", newline="") as handle:
        for row in csv.DictReader(handle):
            if row["route"] == "165" and row["direction"] in direction_name.values():
                ledger[(row["direction"], key(row["stop"]))].add(row["time"])

    workbook = load_workbook(BOOK, read_only=True, data_only=True)
    total = 0
    extra_rows = []
    for sheet_name, direction in direction_name.items():
        sheet = workbook[sheet_name]
        for row in sheet.iter_rows(min_row=4, values_only=True):
            if row[0] is None:
                continue
            expected = {minute(value) for value in row[3:] if isinstance(value, (datetime, time))}
            actual = ledger.get((direction, key(str(row[0]))), set())
            missing_from_ledger = expected - actual
            if missing_from_ledger:
                raise SystemExit(f"Matrix values absent from master: {sheet_name} / {row[0]} / {sorted(missing_from_ledger)}")
            extras = actual - expected
            total += len(expected)
            if extras:
                extra_rows.append((sheet_name, str(row[0]), len(expected), sorted(extras)))
    workbook.close()
    print(f"Verified {total} matrix cells are present in the Route 165 master ledger.")
    if extra_rows:
        print("Master-only entries (not included in the owner matrix):")
        for sheet, stop, count, extras in extra_rows:
            print(f"  {sheet} / {stop}: matrix={count}; extra={', '.join(extras)}")
    else:
        print("No master-only entries found.")


if __name__ == "__main__":
    main()
