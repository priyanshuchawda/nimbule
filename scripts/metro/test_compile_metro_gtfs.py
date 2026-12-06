import importlib.util
import hashlib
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


if __name__ == "__main__":
    unittest.main()
