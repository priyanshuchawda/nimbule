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
    require_process_identity: bool = False,
) -> dict[str, Any]:
    all_rows = list(rows)
    operations = [row for row in all_rows if row.get("name") == operation_name]
    publications = [row for row in all_rows if row.get("name") == publish_name] if publish_name else []
    known_outcomes = {
        "PUBLISHED_SUCCESSFULLY", "PUBLISHED_EMPTY_PLACEHOLDER", "COALESCED",
        "SUPERSEDED", "REJECTED", "NO_WIDGET_INSTANCES", "QUERY_FAILURE",
        "DECODE_FAILURE", "RENDER_FAILURE", "PUBLICATION_FAILURE",
    }

    def key(row: dict[str, Any]) -> tuple[str, str] | None:
        cookie = row.get("cookie")
        if cookie in (None, ""):
            return None
        process = row.get("process_id")
        return ("" if process in (None, "") else str(process), str(cookie))

    operation_by_key: dict[tuple[str, str], dict[str, Any]] = {}
    duplicate_operations = 0
    missing_cookie = 0
    missing_process = 0
    incomplete_operations = 0
    operation_duration: dict[tuple[str, str], int] = {}
    for operation in operations:
        operation_key = key(operation)
        if operation_key is None:
            missing_cookie += 1
            continue
        if require_process_identity and not operation_key[0]:
            missing_process += 1
        if operation_key in operation_by_key:
            duplicate_operations += 1
        operation_by_key[operation_key] = operation
        start, duration = _as_int(operation.get("ts")), _as_int(operation.get("dur"))
        if start is None or duration is None or duration < 0:
            incomplete_operations += 1
        else:
            operation_duration[operation_key] = duration

    publication_by_key: dict[tuple[str, str], list[tuple[int | None, int | None]]] = {}
    unmatched_publications = incomplete_publications = outside_publications = 0
    for marker in publications:
        marker_key = key(marker)
        if marker_key is None or marker_key not in operation_by_key:
            unmatched_publications += 1
            continue
        start, duration = _as_int(marker.get("ts")), _as_int(marker.get("dur"))
        if start is None or duration is None or duration < 0:
            incomplete_publications += 1
        publication_by_key.setdefault(marker_key, []).append((start, duration))
        operation = operation_by_key[marker_key]
        op_start, op_duration = _as_int(operation.get("ts")), _as_int(operation.get("dur"))
        if start is not None and duration is not None and op_start is not None and op_duration is not None:
            if start < op_start or start + duration > op_start + op_duration:
                outside_publications += 1

    outcome_by_key: dict[tuple[str, str], list[tuple[str, int | None, int | None]]] = {}
    unmatched_outcomes = incomplete_outcomes = outside_outcomes = unknown_outcomes = 0
    if outcome_prefix:
        for marker in all_rows:
            name = str(marker.get("name", ""))
            if not name.startswith(outcome_prefix):
                continue
            marker_key = key(marker)
            outcome = name[len(outcome_prefix):]
            start, duration = _as_int(marker.get("ts")), _as_int(marker.get("dur"))
            if marker_key is None or marker_key not in operation_by_key:
                unmatched_outcomes += 1
                continue
            if outcome not in known_outcomes:
                unknown_outcomes += 1
            if start is None or duration is None or duration < 0:
                incomplete_outcomes += 1
            outcome_by_key.setdefault(marker_key, []).append((outcome, start, duration))
            operation = operation_by_key[marker_key]
            op_start, op_duration = _as_int(operation.get("ts")), _as_int(operation.get("dur"))
            if start is not None and duration is not None and op_start is not None and op_duration is not None:
                if start < op_start or start + duration > op_start + op_duration:
                    outside_outcomes += 1

    missing_publications = duplicate_publications = 0
    published_count = 0
    missing_outcomes = duplicate_outcomes = outcome_publication_mismatch = 0
    outcome_counts: dict[str, int] = {}
    durations_by_outcome: dict[str, list[int]] = {}
    for operation_key, duration in operation_duration.items():
        pub_count = len(publication_by_key.get(operation_key, []))
        if pub_count > 1:
            duplicate_publications += pub_count - 1
        outcomes = outcome_by_key.get(operation_key, [])
        if publish_name and pub_count == 0:
            missing_publications += 1
        if not outcome_prefix and publish_name and pub_count == 1:
            published_count += 1
        if outcome_prefix:
            if not outcomes:
                missing_outcomes += 1
                continue
            duplicate_outcomes += max(0, len(outcomes) - 1)
            for outcome, _, _ in outcomes:
                outcome_counts[outcome] = outcome_counts.get(outcome, 0) + 1
            if len(outcomes) != 1:
                continue
            outcome, outcome_start, outcome_duration = outcomes[0]
            op = operation_by_key[operation_key]
            op_start, op_duration = _as_int(op.get("ts")), _as_int(op.get("dur"))
            outcome_marker_ok = (
                outcome in known_outcomes
                and outcome_start is not None and outcome_duration is not None and outcome_duration >= 0
                and op_start is not None and op_duration is not None
                and outcome_start >= op_start
                and outcome_start + outcome_duration <= op_start + op_duration
            )
            is_published = outcome in {"PUBLISHED_SUCCESSFULLY", "PUBLISHED_EMPTY_PLACEHOLDER"}
            publication = publication_by_key.get(operation_key, [])
            has_exactly_one_publication = (
                len(publication) == 1
                and publication[0][0] is not None and publication[0][1] is not None
                and publication[0][1] >= 0
                and op_start is not None and op_duration is not None
                and publication[0][0] >= op_start
                and publication[0][0] + publication[0][1] <= op_start + op_duration
            )
            if is_published == has_exactly_one_publication:
                if is_published and outcome_marker_ok:
                    published_count += 1
                if outcome_marker_ok:
                    durations_by_outcome.setdefault(outcome, []).append(duration)
            else:
                outcome_publication_mismatch += 1

    if publish_name and not outcome_prefix:
        # For generic operations, a publication is expected for every operation.
        missing_publications = sum(1 for operation_key in operation_duration if not publication_by_key.get(operation_key))
    successful_durations = [
        duration for status, values in durations_by_outcome.items()
        if status in {"PUBLISHED_SUCCESSFULLY", "PUBLISHED_EMPTY_PLACEHOLDER"}
        for duration in values
    ]
    sorted_durations = sorted(operation_duration.values())
    duration_groups = {
        outcome: _distribution(sorted(values)) for outcome, values in sorted(durations_by_outcome.items())
    }
    operation_keys = set(operation_by_key)
    unmatched_publications += sum(1 for k in publication_by_key if k not in operation_keys)
    unmatched_outcomes += sum(1 for k in outcome_by_key if k not in operation_keys)
    return {
        "operation": operation_name,
        "observedCount": len(operations),
        "completeCount": len(operation_duration),
        "expectedCount": expected_count,
        "missingCount": max(0, expected_count - len(operations)) if expected_count is not None else None,
        "unexpectedCount": max(0, len(operations) - expected_count) if expected_count is not None else None,
        "incompleteCount": incomplete_operations,
        "missingCookieCount": missing_cookie,
        "missingProcessIdentityCount": missing_process,
        "duplicateCookieCount": duplicate_operations,
        "publishMarkerName": publish_name,
        "publishedCount": published_count if publish_name else None,
        "publishMarkerMissingCount": missing_publications if publish_name else None,
        "duplicatePublicationCount": duplicate_publications if publish_name else None,
        "unmatchedPublicationCount": unmatched_publications if publish_name else None,
        "incompletePublicationCount": incomplete_publications if publish_name else None,
        "publicationOutsideOperationCount": outside_publications if publish_name else None,
        "outcomePrefix": outcome_prefix,
        "outcomeCounts": outcome_counts if outcome_prefix else None,
        "missingOutcomeCount": missing_outcomes if outcome_prefix else None,
        "duplicateOutcomeCount": duplicate_outcomes if outcome_prefix else None,
        "unmatchedOutcomeCount": unmatched_outcomes if outcome_prefix else None,
        "incompleteOutcomeCount": incomplete_outcomes if outcome_prefix else None,
        "unknownOutcomeCount": unknown_outcomes if outcome_prefix else None,
        "outcomeOutsideOperationCount": outside_outcomes if outcome_prefix else None,
        "outcomePublicationMismatchCount": outcome_publication_mismatch if outcome_prefix else None,
        "durationMs": _distribution(sorted_durations),
        "successfulDurationMs": _distribution(sorted(successful_durations)) if outcome_prefix else None,
        "durationByOutcomeMs": duration_groups if outcome_prefix else None,
        "valid": (
            incomplete_operations == 0
            and missing_cookie == 0
            and (not require_process_identity or missing_process == 0)
            and duplicate_operations == 0
            and (publish_name is None or (
                duplicate_publications == 0
                and unmatched_publications == 0
                and incomplete_publications == 0
                and outside_publications == 0
                and (outcome_prefix is not None or missing_publications == 0)
            ))
            and (outcome_prefix is None or (
                missing_outcomes == 0 and duplicate_outcomes == 0 and unmatched_outcomes == 0
                and incomplete_outcomes == 0 and unknown_outcomes == 0 and outside_outcomes == 0
                and outcome_publication_mismatch == 0
            ))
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
        "s.ts, s.dur, s.track_id, "
        "COALESCE(pt.upid, th.upid) AS process_id "
        "FROM slice s "
        "LEFT JOIN process_track pt ON pt.id=s.track_id "
        "LEFT JOIN thread_track tt ON tt.id=s.track_id "
        "LEFT JOIN thread th ON th.utid=tt.utid "
        "WHERE s.name GLOB 'NimbuleM1.*' ORDER BY s.ts;"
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
    operation = summarize_operations(
        rows, args.operation, args.expected, args.publish_marker, outcome_prefix,
        require_process_identity=True,
    )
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
