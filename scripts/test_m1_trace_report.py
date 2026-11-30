import unittest

from m1_trace_report import summarize_operations


class TraceReportTests(unittest.TestCase):
    def test_complete_trace_counts_expected_operations_and_publications(self):
        rows = [
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 1, "ts": 100, "dur": 100},
            {"name": "NimbuleM1.Polaroid.remoteViewsPublish", "cookie": 1, "ts": 150, "dur": 10},
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 2, "ts": 300, "dur": 100},
            {"name": "NimbuleM1.Polaroid.remoteViewsPublish", "cookie": 2, "ts": 330, "dur": 10},
        ]
        result = summarize_operations(
            rows,
            "NimbuleM1.Polaroid.operation",
            expected_count=2,
            publish_name="NimbuleM1.Polaroid.remoteViewsPublish",
        )
        self.assertTrue(result["valid"])
        self.assertEqual(result["publishedCount"], 2)
        self.assertEqual(result["missingCount"], 0)

    def test_missing_event_is_reported(self):
        rows = [{"name": "NimbuleM1.Polaroid.operation", "cookie": 1, "ts": 100, "dur": 100}]
        result = summarize_operations(rows, "NimbuleM1.Polaroid.operation", expected_count=2)
        self.assertFalse(result["valid"])
        self.assertEqual(result["missingCount"], 1)

    def test_duplicate_operation_cookie_is_invalid(self):
        rows = [
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 7, "ts": 100, "dur": 10},
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 7, "ts": 200, "dur": 10},
        ]
        result = summarize_operations(rows, "NimbuleM1.Polaroid.operation", expected_count=2)
        self.assertFalse(result["valid"])
        self.assertEqual(result["duplicateCookieCount"], 1)

    def test_missing_publication_is_reported_without_claiming_failure_cause(self):
        rows = [
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 1, "ts": 100, "dur": 100},
        ]
        result = summarize_operations(
            rows,
            "NimbuleM1.Polaroid.operation",
            expected_count=1,
            publish_name="NimbuleM1.Polaroid.remoteViewsPublish",
        )
        self.assertEqual(result["publishMarkerMissingCount"], 1)
        self.assertFalse(result["valid"])

    def test_incomplete_span_is_invalid(self):
        rows = [{"name": "NimbuleM1.Polaroid.operation", "cookie": 1, "ts": 100, "dur": -1}]
        result = summarize_operations(rows, "NimbuleM1.Polaroid.operation", expected_count=1)
        self.assertFalse(result["valid"])
        self.assertEqual(result["incompleteCount"], 1)

    def test_overlapping_operations_correlate_publication_by_cookie(self):
        rows = [
            {"name": "op", "cookie": 11, "ts": 100, "dur": 100},
            {"name": "op", "cookie": 12, "ts": 120, "dur": 100},
            {"name": "pub", "cookie": 12, "ts": 130, "dur": 5},
            {"name": "pub", "cookie": 11, "ts": 180, "dur": 5},
        ]
        result = summarize_operations(rows, "op", 2, "pub")
        self.assertTrue(result["valid"])
        self.assertEqual(result["publishedCount"], 2)

    def test_duplicate_publication_cookie_is_invalid(self):
        rows = [
            {"name": "op", "cookie": 7, "ts": 10, "dur": 100},
            {"name": "pub", "cookie": 7, "ts": 20, "dur": 5},
            {"name": "pub", "cookie": 7, "ts": 30, "dur": 5},
        ]
        result = summarize_operations(rows, "op", 1, "pub")
        self.assertFalse(result["valid"])
        self.assertEqual(result["duplicatePublicationCount"], 1)

    def test_missing_and_unmatched_publication_cookies_are_invalid(self):
        rows = [
            {"name": "op", "cookie": 7, "ts": 10, "dur": 100},
            {"name": "pub", "ts": 20, "dur": 5},
            {"name": "pub", "cookie": 99, "ts": 30, "dur": 5},
        ]
        result = summarize_operations(rows, "op", 1, "pub")
        self.assertFalse(result["valid"])
        self.assertEqual(result["publishMarkerMissingCount"], 1)
        self.assertEqual(result["unmatchedPublicationCount"], 2)

    def test_outcomes_require_exactly_one_terminal_marker_and_matching_publish(self):
        rows = [
            {"name": "op", "cookie": 1, "ts": 10, "dur": 100},
            {"name": "pub", "cookie": 1, "ts": 30, "dur": 5},
            {"name": "NimbuleM1.Polaroid.outcome.PUBLISHED_SUCCESSFULLY", "cookie": 1, "ts": 36, "dur": 0},
            {"name": "op", "cookie": 2, "ts": 20, "dur": 100},
            {"name": "NimbuleM1.Polaroid.outcome.SUPERSEDED", "cookie": 2, "ts": 40, "dur": 0},
        ]
        result = summarize_operations(rows, "op", 2, "pub", "NimbuleM1.Polaroid.outcome.")
        self.assertTrue(result["valid"])
        self.assertEqual(result["outcomeCounts"], {"PUBLISHED_SUCCESSFULLY": 1, "SUPERSEDED": 1})

    def test_missing_or_duplicate_terminal_outcomes_are_invalid(self):
        rows = [
            {"name": "op", "cookie": 1, "ts": 10, "dur": 100},
            {"name": "pub", "cookie": 1, "ts": 20, "dur": 5},
            {"name": "NimbuleM1.Polaroid.outcome.PUBLISHED_SUCCESSFULLY", "cookie": 1, "ts": 30, "dur": 0},
            {"name": "op", "cookie": 2, "ts": 40, "dur": 100},
        ]
        result = summarize_operations(rows, "op", 2, "pub", "NimbuleM1.Polaroid.outcome.")
        self.assertFalse(result["valid"])
        self.assertEqual(result["missingOutcomeCount"], 1)

    def test_process_identity_prevents_cookie_collisions_after_restart(self):
        rows = [
            {"name": "op", "process_id": 10, "cookie": 1, "ts": 10, "dur": 100},
            {"name": "pub", "process_id": 10, "cookie": 1, "ts": 20, "dur": 2},
            {"name": "NimbuleM1.Polaroid.outcome.PUBLISHED_SUCCESSFULLY", "process_id": 10, "cookie": 1, "ts": 25, "dur": 0},
            {"name": "op", "process_id": 11, "cookie": 1, "ts": 200, "dur": 100},
            {"name": "NimbuleM1.Polaroid.outcome.SUPERSEDED", "process_id": 11, "cookie": 1, "ts": 220, "dur": 0},
        ]
        result = summarize_operations(rows, "op", 2, "pub", "NimbuleM1.Polaroid.outcome.", True)
        self.assertTrue(result["valid"])
        self.assertEqual(result["publishedCount"], 1)
        self.assertEqual(result["successfulDurationMs"]["median"], 0.0)
        self.assertEqual(result["outcomeCounts"]["SUPERSEDED"], 1)

    def test_incomplete_publication_marker_is_invalid(self):
        rows = [
            {"name": "op", "process_id": 10, "cookie": 1, "ts": 10, "dur": 100},
            {"name": "pub", "process_id": 10, "cookie": 1, "ts": 20, "dur": -1},
            {"name": "NimbuleM1.Polaroid.outcome.PUBLISHED_SUCCESSFULLY", "process_id": 10, "cookie": 1, "ts": 30, "dur": 0},
        ]
        result = summarize_operations(rows, "op", 1, "pub", "NimbuleM1.Polaroid.outcome.", True)
        self.assertFalse(result["valid"])
        self.assertEqual(result["incompletePublicationCount"], 1)

    def test_unmatched_and_unknown_outcomes_are_invalid(self):
        rows = [
            {"name": "op", "process_id": 10, "cookie": 1, "ts": 10, "dur": 100},
            {"name": "NimbuleM1.Polaroid.outcome.SOMETHING_NEW", "process_id": 10, "cookie": 1, "ts": 20, "dur": 0},
            {"name": "NimbuleM1.Polaroid.outcome.SUPERSEDED", "process_id": 10, "cookie": 88, "ts": 30, "dur": 0},
        ]
        result = summarize_operations(rows, "op", 1, None, "NimbuleM1.Polaroid.outcome.", True)
        self.assertFalse(result["valid"])
        self.assertEqual(result["unknownOutcomeCount"], 1)
        self.assertEqual(result["unmatchedOutcomeCount"], 1)

    def test_markers_outside_operation_window_are_invalid(self):
        rows = [
            {"name": "op", "process_id": 10, "cookie": 1, "ts": 100, "dur": 50},
            {"name": "pub", "process_id": 10, "cookie": 1, "ts": 99, "dur": 1},
            {"name": "NimbuleM1.Polaroid.outcome.PUBLISHED_SUCCESSFULLY", "process_id": 10, "cookie": 1, "ts": 151, "dur": 0},
        ]
        result = summarize_operations(rows, "op", 1, "pub", "NimbuleM1.Polaroid.outcome.", True)
        self.assertFalse(result["valid"])
        self.assertEqual(result["publicationOutsideOperationCount"], 1)
        self.assertEqual(result["outcomeOutsideOperationCount"], 1)


if __name__ == "__main__":
    unittest.main()
