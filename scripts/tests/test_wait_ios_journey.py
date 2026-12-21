import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location(
    "wait_ios_journey", Path(__file__).resolve().parents[1] / "wait-ios-journey.py")
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class JourneySelectionTest(unittest.TestCase):
    def test_selects_latest_attempt_for_exact_sha_and_event(self):
        runs = [
            dict(head_sha="a", event="push", run_number=2, run_attempt=1),
            dict(head_sha="a", event="push", run_number=2, run_attempt=2),
            dict(head_sha="b", event="push", run_number=3, run_attempt=1),
            dict(head_sha="a", event="pull_request", run_number=4, run_attempt=1),
        ]
        self.assertEqual(module.select_run(runs, "a", "push"), runs[1])
        self.assertEqual(module.select_run(runs, "a", "pull_request"), runs[3])
        self.assertIsNone(module.select_run(runs, "c", "push"))
