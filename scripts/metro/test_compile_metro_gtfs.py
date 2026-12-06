import importlib.util
import hashlib
import json
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile

MODULE_PATH = Path(__file__).with_name("compile_metro_gtfs.py")
if MODULE_PATH.exists():
    SPEC = importlib.util.spec_from_file_location("compile_metro_gtfs", MODULE_PATH)
    MODULE = importlib.util.module_from_spec(SPEC)
    SPEC.loader.exec_module(MODULE)
else:
    MODULE = None


class ParseGtfsTimeTests(unittest.TestCase):
    def test_compiler_module_is_available(self):
        self.assertIsNotNone(MODULE, "GTFS compiler module has not been implemented")

    def test_accepts_midnight_and_extended_gtfs_hour(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        self.assertEqual(MODULE.parse_gtfs_time("00:00:00"), 0)
        self.assertEqual(MODULE.parse_gtfs_time("24:31:00"), 24 * 3600 + 31 * 60)

    def test_rejects_invalid_gtfs_time(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        for value in ("-1:00:00", "12:60:00", "12:00:60", "12:00", "abc"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                MODULE.parse_gtfs_time(value)


class PinkOperatorTimetableTests(unittest.TestCase):
    def test_operator_headways_match_published_weekday_and_sunday_table(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        weekday = MODULE.pink_frequency_windows("MF", "maan_to_district_court")
        self.assertEqual([row[2] // 60 for row in weekday], [8, 5, 8, 5, 8])
        self.assertEqual(weekday[-1][1], 22 * 3600 + 30 * 60)
        sunday = MODULE.pink_frequency_windows("SU", "district_court_to_maan")
        self.assertEqual([row[2] // 60 for row in sunday], [8, 5, 8])
        self.assertEqual(sunday[-1][1], 23 * 3600 + 40 * 60)

    def test_weekday_headway_windows_match_timetable_boundaries(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        to_court = MODULE.pink_frequency_windows("MF", "maan_to_district_court")
        expected = [(6, 0, 7, 30, 8), (7, 30, 10, 30, 5),
                    (10, 30, 17, 0, 8), (17, 0, 20, 0, 5), (20, 0, 22, 30, 8)]
        actual = [(a // 3600, a % 3600 // 60, b // 3600, b % 3600 // 60, h // 60)
                  for a, b, h, _ in to_court]
        self.assertEqual(actual, expected)
        from_court = MODULE.pink_frequency_windows("SU", "district_court_to_maan")
        self.assertEqual(from_court[-1][1], 23 * 3600 + 40 * 60)

    def test_last_train_station_offsets_match_supplied_station_tables(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        self.assertEqual(MODULE.PINK_TERMINAL_OFFSETS_MINUTES["maan_to_district_court"],
                         (0, 0, 0, 5, 5, 5, 10, 10, 15, 15, 15, 20, 20, 20, 25, 30, 30, 35, 40))
        self.assertEqual(MODULE.PINK_TERMINAL_OFFSETS_MINUTES["district_court_to_maan"],
                         (0, 0, 5, 5, 5, 10, 15, 15, 15, 20, 20, 25, 25, 25, 30, 35, 35, 40, 40))

    def test_current_operating_station_list_excludes_closed_stops_and_includes_opened_balewadi(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        self.assertEqual(len(MODULE.PINK_STATION_IDS), 19)
        self.assertIn("balewadi_high_street", MODULE.PINK_STATION_IDS)
        self.assertIn("balewadi_phata", MODULE.PINK_STATION_IDS)
        self.assertNotIn("shivajinagar", MODULE.PINK_STATION_IDS)

    def test_track_builder_stitches_through_unserved_map_stations(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        line = {"stations": ["a", "closed", "b"]}
        tracks = {"a|closed": [18.0, 73.0, 18.1, 73.1],
                  "closed|b": [18.1, 73.1, 18.2, 73.2]}
        self.assertEqual(MODULE._mapped_track_path("a", "b", line, tracks),
                         [18.0, 73.0, 18.1, 73.1, 18.2, 73.2])
        self.assertEqual(MODULE._mapped_track_path("b", "a", line, tracks),
                         [18.2, 73.2, 18.1, 73.1, 18.0, 73.0])


def make_feed(path: Path) -> None:
    tables = {
        "agency.txt": "agency_id,agency_name,agency_url,agency_timezone\na,Metro,https://example.test,Asia/Kolkata\n",
        "routes.txt": "route_id,agency_id,route_short_name,route_long_name,route_type\nr,a,1,Purple,1\n",
        "calendar.txt": "service_id,monday,tuesday,wednesday,thursday,friday,saturday,sunday,start_date,end_date\nweekday,1,1,1,1,1,0,0,20261204,20271204\n",
        "trips.txt": "route_id,service_id,trip_id,shape_id,direction_id\nr,weekday,t,sh,0\n",
        "stops.txt": "stop_id,stop_name,stop_lat,stop_lon\ns1,Alpha,18.0,73.0\ns2,Beta,18.1,73.1\n",
        "stop_times.txt": "trip_id,arrival_time,departure_time,stop_id,stop_sequence\nt,24:00:00,24:01:00,s1,1\nt,24:05:00,24:05:00,s2,2\n",
        "shapes.txt": "shape_id,shape_pt_lat,shape_pt_lon,shape_pt_sequence\nsh,18.0,73.0,1\nsh,18.1,73.1,2\n",
    }
    with ZipFile(path, "w", ZIP_DEFLATED) as zf:
        for name, content in tables.items():
            zf.writestr(name, content)


class AuditFeedTests(unittest.TestCase):
    def test_audits_zip_and_reports_source_digest_and_counts(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        with TemporaryDirectory() as temp:
            path = Path(temp) / "fixture.zip"
            make_feed(path)
            result = MODULE.audit_feed(path)
            self.assertEqual(result["counts"]["routes"], 1)
            self.assertEqual(result["counts"]["trips"], 1)
            self.assertEqual(result["counts"]["stops"], 2)
            self.assertEqual(result["counts"]["stop_times"], 2)
            self.assertEqual(result["source_sha256"], hashlib.sha256(path.read_bytes()).hexdigest())
            self.assertTrue(result["checks"]["foreign_keys"])
            self.assertEqual(result["service_span_seconds"]["max"], 24 * 3600 + 5 * 60)

    def test_rejects_missing_required_table_and_bad_foreign_key(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        with TemporaryDirectory() as temp:
            path = Path(temp) / "fixture.zip"
            make_feed(path)
            with ZipFile(path) as source:
                members = {name: source.read(name) for name in source.namelist()}
            members.pop("trips.txt")
            bad = Path(temp) / "missing.zip"
            with ZipFile(bad, "w") as dest:
                for name, data in members.items():
                    dest.writestr(name, data)
            with self.assertRaises(ValueError):
                MODULE.audit_feed(bad)

            members["shapes.txt"] = b"shape_id,shape_pt_lat,shape_pt_lon,shape_pt_sequence\nsh,18,73,1\n"
            members["stop_times.txt"] = members["stop_times.txt"].replace(b",s2,2", b",missing,2")
            bad_fk = Path(temp) / "bad_fk.zip"
            with ZipFile(bad_fk, "w") as dest:
                for name, data in members.items():
                    dest.writestr(name, data)
            with self.assertRaises(ValueError):
                MODULE.audit_feed(bad_fk)

    def test_runtime_data_uses_only_gtfs_lines_and_station_matched_track(self):
        if MODULE is None:
            self.fail("GTFS compiler module has not been implemented")
        with TemporaryDirectory() as temp:
            path = Path(temp) / "fixture.zip"
            make_feed(path)
            map_data = {"city": {
                "lines": [{"id": "purple", "short": "1", "color": "#7b3f98", "name": {"en": "Purple Line"}, "stations": ["alpha", "beta"]},
                          {"id": "future", "short": "4", "color": "#ef8a1c", "name": {"en": "Future"}, "stations": ["alpha"]}],
                "stations": {"alpha": {"name": {"en": "Alpha"}, "lat": 18.0, "lon": 73.0},
                             "beta": {"name": {"en": "Beta"}, "lat": 18.1, "lon": 73.1}},
                "tracks": {"alpha|beta": [18.0, 73.0, 18.05, 73.05, 18.1, 73.1]},
            }}
            result = MODULE.build_runtime_data(path, map_data)
            self.assertEqual([line["id"] for line in result["lines"]], ["purple"])
            self.assertEqual(len(result["lines"][0]["stations"]), 2)
            self.assertEqual(len(result["lines"][0]["segments"]), 1)
            self.assertEqual(len(result["lines"][0]["segments"][0]), 3)
            self.assertEqual(len(result["journeys"]), 1)
            encoded = MODULE.render_runtime_json(result)
            self.assertEqual(encoded, MODULE.render_runtime_json(MODULE.build_runtime_data(path, map_data)))


if __name__ == "__main__":
    unittest.main()
