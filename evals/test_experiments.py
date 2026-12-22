import unittest
from experiments import capacity_plan, evaluate, evaluate_routes, fit, predict, samples, route_scenarios


class ExperimentsTest(unittest.TestCase):
    def test_reproducible_and_fallback(self):
        self.assertEqual(samples(), samples())
        row = samples()[0]
        self.assertEqual(predict({**row, "age": 121}, fit(samples()[:500])), 0)
        self.assertEqual(evaluate(), evaluate())

    def test_route_holdout_and_stale_fallback(self):
        self.assertEqual(route_scenarios(), route_scenarios())
        report = evaluate_routes()
        self.assertEqual(report["deployment"], "experimental")
        self.assertIn("passed", report["deploymentGate"])
        self.assertTrue(report["sparse"]["serviceDays"])
        self.assertIn("unseenRoute", report["sparse"]["gates"])
        for scenario in ("stable", "drift", "sparse"):
            for route in range(4):
                scores = report[scenario]["routes"][str(route)]
                self.assertGreater(scores["samples"], 0)
                self.assertGreaterEqual(scores["linear"]["coverage"], 0)
                self.assertLessEqual(scores["linear"]["coverage"], 1)
        row = samples()[0]
        self.assertEqual(predict({**row, "age": 121}, fit(samples()[:500])), 0)

    def test_capacity_constraints(self):
        vehicles = [{"id": "A", "capacity": 20, "cost": 10}, {"id": "B", "capacity": 40, "cost": 17}]
        self.assertEqual(capacity_plan(25, vehicles)["vehicles"], ["B"])
        self.assertFalse(capacity_plan(61, vehicles)["feasible"])


if __name__ == "__main__":
    unittest.main()
