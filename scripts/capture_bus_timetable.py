#!/usr/bin/env python3
"""Capture and OCR a currently open bus timetable page using ADB.

Select a single route/stop timetable on the phone first. This script captures the
visible list, scrolls it in overlapping steps, deduplicates times, and stops after
the same list viewport remains unchanged for repeated scroll attempts.
Requires adb, Tesseract OCR, and Pillow (PIL).
"""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import io
import json
import re
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageOps


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_OUTPUT = ROOT / "captures" / "transit-timetables"
TIME_PATTERN = re.compile(r"\b((?:[01]?\d|2[0-3])[:.\-]([0-5]\d))\b")


def run(command: list[str], *, binary: bool = False) -> bytes | str:
    result = subprocess.run(command, check=True, capture_output=True)
    return result.stdout if binary else result.stdout.decode("utf-8", errors="replace")


def adb_prefix(serial: str | None) -> list[str]:
    return ["adb", *( ["-s", serial] if serial else [])]


def screen_size(adb: list[str]) -> tuple[int, int]:
    output = run([*adb, "shell", "wm", "size"])
    match = re.search(r"(\d+)x(\d+)", str(output))
    if not match:
        raise RuntimeError(f"Could not determine device screen size from: {output!r}")
    return int(match.group(1)), int(match.group(2))


def capture(adb: list[str], destination: Path) -> Image.Image:
    png = run([*adb, "exec-out", "screencap", "-p"], binary=True)
    destination.write_bytes(png)
    return Image.open(destination).convert("RGB")


def ocr_page(image: Image.Image, route_number: str, tesseract: str) -> tuple[str | None, list[tuple[str, str]], str]:
    """Return departure station and (destination, time) pairs from visible rows."""
    encoded = io.BytesIO()
    # Phone screenshots can be dimmed by ad transitions or display overlays.
    # Keep the original capture on disk, but normalize contrast for OCR.
    ocr_image = ImageOps.autocontrast(image.convert("L")).resize(
        (image.width * 2, image.height * 2), Image.Resampling.LANCZOS
    )
    ocr_image.save(encoded, format="PNG")
    tsv = subprocess.run(
        [tesseract, "stdin", "stdout", "--psm", "6"],
        input=encoded.getvalue(),
        capture_output=True,
        check=True,
    )
    text = tsv.stdout.decode("utf-8", errors="replace")
    lines = text.splitlines()
    departure_station: str | None = None
    for index, line in enumerate(lines):
        if "departure station" not in line.lower():
            continue
        for candidate in lines[index + 1:index + 4]:
            cleaned = re.sub(r"^[^A-Za-z0-9]+", "", candidate).strip()
            if cleaned and "today" not in cleaned.lower() and "route view" not in cleaned.lower():
                departure_station = cleaned
                break
        break

    rows: list[tuple[str, str]] = []
    # Use the row-like text shape: route number, destination label, then a time.
    for line in lines:
        time_match = TIME_PATTERN.search(line)
        if not time_match:
            continue
        normalized_time = re.sub(r"[.\-]", ":", time_match.group(1))
        hour, minute = normalized_time.split(":")
        time_value = f"{int(hour):02d}:{minute}"
        prefix = line[:time_match.start()].strip()
        # The PMPML app's small 133A badge is sometimes OCR'd as 155A because
        # the narrow glyphs merge at phone screenshot resolution. Treat that
        # as an OCR alias only when the selected route is 133A; saved records
        # still use the selected canonical route number.
        route_labels = (route_number, "155A", "1133A") if route_number == "133A" else (route_number,)
        route_match = next(
            (match for label in route_labels if (match := re.search(rf"\b{re.escape(label)}\b", prefix))),
            None,
        )
        if not route_match:
            continue
        destination = prefix[route_match.end():]
        destination = re.sub(r"^[^A-Za-z]+", "", destination).strip(" .|!,:;-")
        if destination:
            rows.append((destination, time_value))
    return departure_station, rows, text


def safe_slug(value: str) -> str:
    slug = re.sub(r"[^A-Za-z0-9]+", "-", value.strip()).strip("-").lower()
    return slug or "timetable"


def normalized_stop(value: str) -> str:
    """Normalize OCR noise such as a leading stop number before comparison."""
    value = re.sub(r"^\s*(?:\d+|[A-Za-z])\s+", "", value)
    return re.sub(r"[^a-z0-9]+", "", value.casefold())


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--route", required=True, choices=("165", "133A"), help="PMPML route number")
    parser.add_argument("--chartr-direction", required=True, choices=("UP", "DOWN"), help="Direction label used by Chartr/GTFS")
    parser.add_argument("--departure-stop", help="Optional expected stop name; actual name is read from the page")
    parser.add_argument("--strict-stop", action="store_true", help="Stop if OCR reads a different stop name")
    parser.add_argument("--label", help="Optional folder label; defaults to route/direction/stop")
    parser.add_argument("--serial", help="ADB device serial; omit when only one device is connected")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--scroll-fraction", type=float, default=0.23, help="Swipe distance as a fraction of screen height")
    parser.add_argument("--scroll-ms", type=int, default=500)
    parser.add_argument("--settle-ms", type=int, default=600)
    parser.add_argument("--max-pages", type=int, default=80)
    parser.add_argument("--tesseract", default="tesseract", help="Tesseract executable or full path")
    args = parser.parse_args()

    adb = adb_prefix(args.serial)
    width, height = screen_size(adb)
    if not 0.08 <= args.scroll_fraction <= 0.45:
        parser.error("--scroll-fraction must be between 0.08 and 0.45")
    label = args.label or f"{args.route}-{args.chartr_direction}-{args.departure_stop or 'current-page'}"
    session = dt.datetime.now().strftime("%Y%m%d-%H%M%S") + "-" + safe_slug(label)
    output_dir = args.output / session
    output_dir.mkdir(parents=True, exist_ok=False)

    records: list[dict[str, object]] = []
    seen_rows: set[tuple[str, str, str]] = set()
    previous_signature: tuple[tuple[str, str], ...] | None = None
    unchanged_pages = 0
    no_new_rows = 0
    consecutive_unrecognized = 0
    page_count = 0
    departure_stop: str | None = None
    completion_reason = "capture_interrupted_or_unverified"

    print(f"Capturing route {args.route} {args.chartr_direction}; reading the departure stop from the screen")
    print(f"Output: {output_dir}")
    print("Leave the selected timetable page open. Press Ctrl+C to stop safely.")

    try:
        for page in range(1, args.max_pages + 1):
            image_path = output_dir / f"page-{page:03d}.png"
            image = capture(adb, image_path)
            found_stop, recognized, raw_text = ocr_page(image, args.route, args.tesseract)
            if not found_stop:
                image_path.rename(output_dir / f"page-{page:03d}-interstitial.png")
                (output_dir / f"page-{page:03d}-interstitial.txt").write_text(raw_text, encoding="utf-8")
                consecutive_unrecognized += 1
                print(f"Page {page:03d}: timetable heading not visible (possible ad/interstitial), saved and skipped")
                if consecutive_unrecognized >= 4:
                    print("Stopped after four screens without a readable timetable heading; review the saved interstitials.")
                    completion_reason = "unreadable_screens"
                    break
                # Keep moving in small overlapping steps. If this is an ad overlay,
                # a later capture can resume once the timetable is visible again.
                x = width // 2
                start_y = int(height * 0.78)
                end_y = int(height * (0.78 - args.scroll_fraction))
                run([*adb, "shell", "input", "swipe", str(x), str(start_y), str(x), str(end_y), str(args.scroll_ms)])
                time.sleep(args.settle_ms / 1_000)
                continue
            consecutive_unrecognized = 0
            if departure_stop is None and found_stop:
                departure_stop = found_stop
            expected_stop = args.departure_stop
            if found_stop and expected_stop and normalized_stop(found_stop) != normalized_stop(expected_stop):
                if args.strict_stop:
                    image_path.rename(output_dir / f"page-{page:03d}-unexpected-stop.png")
                    print(f"Stopped: page now shows departure station '{found_stop}', expected '{expected_stop}'.")
                    completion_reason = "departure_stop_mismatch"
                    break
                print(f"Warning: OCR stop '{found_stop}' differs from expected '{expected_stop}'; continuing to capture times.")
            if departure_stop and found_stop and normalized_stop(found_stop) != normalized_stop(departure_stop):
                if args.strict_stop:
                    image_path.rename(output_dir / f"page-{page:03d}-unexpected-stop.png")
                    print(f"Stopped: departure station changed from '{departure_stop}' to '{found_stop}'.")
                    completion_reason = "departure_stop_changed"
                    break
                print(f"Warning: OCR stop now reads '{found_stop}' instead of '{departure_stop}'; continuing to capture times.")
            signature = tuple(recognized)
            page_count = page

            ocr_path = output_dir / f"page-{page:03d}.txt"
            ocr_path.write_text(raw_text, encoding="utf-8")
            added = 0
            for destination, time_value in recognized:
                key = (departure_stop or "", destination, time_value)
                if key in seen_rows:
                    continue
                seen_rows.add(key)
                added += 1
                records.append({
                    "sequence": len(records) + 1,
                    "departure_stop": departure_stop or "Not recognized",
                    "destination": destination,
                    "time": time_value,
                    "screenshot": image_path.name,
                    "route": args.route,
                    "chartr_direction": args.chartr_direction,
                })

            if signature and signature == previous_signature:
                unchanged_pages += 1
            else:
                unchanged_pages = 0
            no_new_rows = no_new_rows + 1 if added == 0 else 0
            print(f"Page {page:03d}: {len(recognized)} visible departure(s), {added} new; total {len(seen_rows)}")

            # A page signature repeats only when the list stopped moving. Require
            # two repeated post-scroll captures to avoid stopping on one failed swipe.
            if unchanged_pages >= 2:
                print("Reached the end: the timetable viewport repeated after scrolling.")
                completion_reason = "repeated_end_viewport"
                break
            if no_new_rows >= 4:
                print("Stopped after four scrolls without a new recognized time; review OCR/screenshots.")
                completion_reason = "no_new_times"
                break

            previous_signature = signature
            x = width // 2
            start_y = int(height * 0.78)
            end_y = int(height * (0.78 - args.scroll_fraction))
            run([*adb, "shell", "input", "swipe", str(x), str(start_y), str(x), str(end_y), str(args.scroll_ms)])
            time.sleep(args.settle_ms / 1_000)
        else:
            print(f"Reached safety limit of {args.max_pages} pages.")
            completion_reason = "page_safety_limit"
    except KeyboardInterrupt:
        print("Capture stopped by user; saving everything captured so far.")

    records.sort(key=lambda record: (str(record["time"]), str(record["destination"])))
    for sequence, record in enumerate(records, start=1):
        record["sequence"] = sequence

    csv_path = output_dir / "departures.csv"
    with csv_path.open("w", newline="", encoding="utf-8-sig") as stream:
        writer = csv.DictWriter(stream, fieldnames=[
            "sequence", "route", "chartr_direction", "departure_stop", "destination", "time", "screenshot",
        ])
        writer.writeheader()
        writer.writerows(records)

    summary = {
        "route": args.route,
        "chartr_direction": args.chartr_direction,
        "departure_stop": departure_stop,
        "session": session,
        "page_count": page_count,
        "complete": completion_reason == "repeated_end_viewport",
        "completion_reason": completion_reason,
        "departures": [{"destination": record["destination"], "time": record["time"]} for record in records],
        "count": len(records),
        "review_times": [record["time"] for record in records if int(str(record["time"]).split(":", 1)[0]) < 5],
        "first_time": records[0]["time"] if records else None,
        "last_time": records[-1]["time"] if records else None,
        "csv": csv_path.name,
        "screenshots": sorted(path.name for path in output_dir.glob("page-*.png")),
    }
    (output_dir / "summary.json").write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Saved {len(records)} unique departure(s) across {page_count} page(s): {csv_path}")
    if records:
        print(f"Span: {records[0]['time']}–{records[-1]['time']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
