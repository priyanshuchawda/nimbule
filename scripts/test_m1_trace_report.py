import unittest

from m1_trace_report import summarize_operations


class TraceReportTests(unittest.TestCase):
    def test_complete_trace_counts_expected_operations_and_publications(self):
        rows = [
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 1, "ts": 100, "dur": 100},
            {"name": "NimbuleM1.Polaroid.remoteViewsPublish", "ts": 150, "dur": 10},
            {"name": "NimbuleM1.Polaroid.operation", "cookie": 2, "ts": 300, "dur": 100},
            {"name": "NimbuleM1.Polaroid.remoteViewsPublish", "ts": 330, "dur": 10},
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


if __name__ == "__main__":
    unittest.main()
