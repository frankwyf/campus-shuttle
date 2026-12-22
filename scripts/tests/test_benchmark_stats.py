import runpy
import unittest
from pathlib import Path

summarize = runpy.run_path(str(Path(__file__).parents[1] / "benchmark-stats.py"))["summarize"]


class BenchmarkStatsTest(unittest.TestCase):
    def test_rejections_do_not_improve_success_latency(self):
        result = summarize([(100, 200), (200, 200), (1, 429), (2, 503), (3, 0)], 2)
        self.assertEqual(result["successP95Ms"], 200)
        self.assertEqual(result["successRequestsPerSecond"], 1)
        self.assertEqual(result["limited429"], 1)
        self.assertEqual(result["otherErrors"], 1)
        self.assertEqual(result["connectionFailures"], 1)
        self.assertIsNone(summarize([(1, 429)], 1)["successP99Ms"])
