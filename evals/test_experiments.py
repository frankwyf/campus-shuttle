import unittest
from experiments import capacity_plan, evaluate, fit, predict, samples


class ExperimentsTest(unittest.TestCase):
    def test_reproducible_and_fallback(self):
        self.assertEqual(samples(), samples())
        row = samples()[0]
        self.assertEqual(predict({**row, "age": 121}, fit(samples()[:500])), 0)
        self.assertEqual(evaluate(), evaluate())

    def test_capacity_constraints(self):
        vehicles = [{"id": "A", "capacity": 20, "cost": 10}, {"id": "B", "capacity": 40, "cost": 17}]
        self.assertEqual(capacity_plan(25, vehicles)["vehicles"], ["B"])
        self.assertFalse(capacity_plan(61, vehicles)["feasible"])


if __name__ == "__main__":
    unittest.main()
