import json
import runpy
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
inspect = runpy.run_path(str(ROOT / "scripts/check-gtfs-mapping.py"))["inspect"]


class MappingTest(unittest.TestCase):
    def test_two_stops_and_overnight_review(self):
        feed = json.loads((ROOT / "docs/fixtures/gtfs-mapping.json").read_text())
        self.assertEqual(inspect(feed)[0]["durationSeconds"], 600)
        feed["stop_times"][1]["arrival_time"] = "25:10:00"
        self.assertEqual(inspect(feed)[0]["review"], "overnight")

    def test_unknown_route_is_rejected(self):
        feed = json.loads((ROOT / "docs/fixtures/gtfs-mapping.json").read_text())
        feed["trips"][0]["route_id"] = "missing"
        with self.assertRaises(ValueError):
            inspect(feed)


if __name__ == "__main__":
    unittest.main()
