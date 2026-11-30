#!/usr/bin/env python3
"""Summarize Nimbule M1 trace markers without treating the trace window as widget CPU cost."""

from __future__ import annotations

import argparse
import csv
import io
import json
import math
import statistics
import subprocess
import sys
from pathlib import Path
from typing import Any, Iterable


def summarize_operations(
    rows: Iterable[dict[str, Any]],
    operation_name: str,
    expected_count: int | None = None,
    publish_name: str | None = None,
    outcome_prefix: str | None = None,
) -> dict[str, Any]:
    all_rows = list(rows)
    operations = [row for row in all_rows if row.get("name") == operation_name]
    publications = [row for row in all_rows if row.get("name") == publish_name] if publish_name else []
    cookie_counts: dict[str, int] = {}
    incomplete = 0
    durations: list[int] = []
    missing_cookie = 0
    published = 0
    publish_missing = 0
    duplicate_publications = 0
    unmatched_publications = 0
    outcomes: dict[str, list[str]] = {}
    outcome_counts: dict[str, int] = {}
    outcome_missing = 0
    outcome_duplicates = 0
    outcomePublicationMismatch = 0
    duplicate_cookie_operations = 0

    for operation in operations:
        cookie = operation.get("cookie")
        if cookie in (None, ""):
            missing_cookie += 1
        else:
            key = str(cookie)
            cookie_counts[key] = cookie_counts.get(key, 0) + 1

        start = _as_int(operation.get("ts"))
        duration = _as_int(operation.get("dur"))
        if duration is None or duration < 0 or start is None:
            incomplete += 1
            continue
        durations.append(duration)

    if publish_name:
        operation_cookies = {
            str(row.get("cookie")) for row in operations if row.get("cookie") not in (None, "")
        }
        publication_counts: dict[str, int] = {}
        for publication in publications:
            cookie = publication.get("cookie")
            if cookie in (None, ""):
                unmatched_publications += 1
                continue
            key = str(cookie)
            publication_counts[key] = publication_counts.get(key, 0) + 1
        duplicate_publications = sum(count - 1 for count in publication_counts.values() if count > 1)
        unmatched_publications += sum(
            count for cookie, count in publication_counts.items() if cookie not in operation_cookies
        )
        published = sum(1 for cookie in operation_cookies if publication_counts.get(cookie, 0) == 1)
        publish_missing = sum(1 for cookie in operation_cookies if publication_counts.get(cookie, 0) == 0)

    if outcome_prefix:
        for row in all_rows:
            name = str(row.get("name", ""))
            if not name.startswith(outcome_prefix):
                continue
            cookie = row.get("cookie")
            if cookie in (None, ""):
                outcome_missing += 1
                continue
            outcome = name[len(outcome_prefix):]
            outcomes.setdefault(str(cookie), []).append(outcome)
            outcome_counts[outcome] = outcome_counts.get(outcome, 0) + 1
        for cookie in cookie_counts:
            count = len(outcomes.get(cookie, []))
            if count == 0:
                outcome_missing += 1
            elif count > 1:
                outcome_duplicates += count - 1
            if count == 1 and publish_name:
                has_publication = publication_counts.get(cookie, 0) == 1
                is_published = outcomes[cookie][0] == "PUBLISHED_SUCCESSFULLY"
                if has_publication != is_published:
                    outcomePublicationMismatch += 1

    duplicate_cookie_operations = sum(count - 1 for count in cookie_counts.values() if count > 1)
    sorted_durations = sorted(durations)
    return {
        "operation": operation_name,
        "observedCount": len(operations),
        "completeCount": len(durations),
        "expectedCount": expected_count,
        "missingCount": max(0, expected_count - len(operations)) if expected_count is not None else None,
        "unexpectedCount": max(0, len(operations) - expected_count) if expected_count is not None else None,
        "incompleteCount": incomplete,
        "missingCookieCount": missing_cookie,
        "duplicateCookieCount": duplicate_cookie_operations,
        "publishMarkerName": publish_name,
        "publishedCount": published if publish_name else None,
        "publishMarkerMissingCount": publish_missing if publish_name else None,
        "duplicatePublicationCount": duplicate_publications if publish_name else None,
        "unmatchedPublicationCount": unmatched_publications if publish_name else None,
        "outcomePrefix": outcome_prefix,
        "outcomeCounts": outcome_counts if outcome_prefix else None,
        "missingOutcomeCount": outcome_missing if outcome_prefix else None,
        "duplicateOutcomeCount": outcome_duplicates if outcome_prefix else None,
        "outcomePublicationMismatchCount": outcomePublicationMismatch if outcome_prefix else None,
        "durationMs": _distribution(sorted_durations),
        "valid": (
            incomplete == 0
            and missing_cookie == 0
            and duplicate_cookie_operations == 0
            and (publish_name is None or (
                duplicate_publications == 0
                and unmatched_publications == 0
                and (outcome_prefix is not None or publish_missing == 0)
            ))
            and (outcome_prefix is None or (outcome_missing == 0 and outcome_duplicates == 0 and outcomePublicationMismatch == 0))
            and (expected_count is None or len(operations) == expected_count)
        ),
    }


def summarize_markers(rows: Iterable[dict[str, Any]]) -> list[dict[str, Any]]:
    groups: dict[str, list[int]] = {}
    for row in rows:
        name = str(row.get("name", ""))
        duration = _as_int(row.get("dur"))
        if not name.startswith("NimbuleM1.") or duration is None or duration < 0:
            continue
        groups.setdefault(name, []).append(duration)
    return [
        {"name": name, "count": len(values), "durationMs": _distribution(sorted(values))}
        for name, values in sorted(groups.items())
    ]


def _distribution(sorted_ns: list[int]) -> dict[str, float | None]:
    if not sorted_ns:
        return {"min": None, "median": None, "p95": None, "max": None}
    p95_index = max(0, math.ceil(len(sorted_ns) * 0.95) - 1)
    return {
        "min": round(sorted_ns[0] / 1e6, 3),
        "median": round(statistics.median(sorted_ns) / 1e6, 3),
        "p95": round(sorted_ns[p95_index] / 1e6, 3),
        "max": round(sorted_ns[-1] / 1e6, 3),
    }


def _as_int(value: Any) -> int | None:
    try:
        return None if value in (None, "") else int(value)
    except (TypeError, ValueError):
        return None


def _read_trace(trace_processor: Path, trace: Path) -> tuple[list[dict[str, str]], str]:
    sql = (
        "SELECT s.name, "
        "(SELECT a.int_value FROM args a WHERE a.arg_set_id=s.arg_set_id AND a.key='cookie' LIMIT 1) AS cookie, "
        "s.ts, s.dur, s.track_id "
        "FROM slice s WHERE s.name GLOB 'NimbuleM1.*' ORDER BY s.ts;"
    )
    result = subprocess.run(
        [str(trace_processor), str(trace), "-Q", sql],
        check=False,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if result.returncode != 0:
        raise RuntimeError(f"Trace Processor failed ({result.returncode}): {result.stderr.strip()}")
    lines = result.stdout.splitlines()
    header_index = next((index for index, line in enumerate(lines) if line.startswith('"name"')), None)
    if header_index is None:
        raise RuntimeError(f"No SQL result table found in Trace Processor output: {result.stdout[-1000:]}")
    rows = list(csv.DictReader(io.StringIO("\n".join(lines[header_index:]))))
    return rows, result.stderr.strip()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("trace", type=Path)
    parser.add_argument("--trace-processor", type=Path, default=Path(r"C:\Tools\Perfetto\trace_processor_shell.exe"))
    parser.add_argument("--operation", default="NimbuleM1.Polaroid.operation")
    parser.add_argument("--publish-marker", default="NimbuleM1.Polaroid.remoteViewsPublish")
    parser.add_argument("--expected", type=int)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    rows, processor_stderr = _read_trace(args.trace_processor, args.trace)
    outcome_prefix = "NimbuleM1.Polaroid.outcome." if args.operation == "NimbuleM1.Polaroid.operation" else None
    operation = summarize_operations(rows, args.operation, args.expected, args.publish_marker, outcome_prefix)
    output = {
        "schema": "nimbule-m1-trace-report/v1",
        "trace": args.trace.name,
        "markerCount": len(rows),
        "markers": summarize_markers(rows),
        "operationValidation": operation,
        "traceProcessorDiagnostics": processor_stderr,
        "interpretation": "Marker elapsed durations are not CPU time. Trace-window process CPU must be reported separately.",
    }
    rendered = json.dumps(output, indent=2)
    if args.output:
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0 if operation["valid"] else 2


if __name__ == "__main__":
    sys.exit(main())
