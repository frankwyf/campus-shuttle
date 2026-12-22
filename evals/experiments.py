"""Reproducible synthetic ETA and capacity experiments. No external services."""
import argparse
import itertools
import json
import math
import random
from statistics import mean


def percentile(values, fraction):
    ordered = sorted(values)
    return ordered[max(0, math.ceil(fraction * len(ordered)) - 1)]


def samples(seed=42):
    rng = random.Random(seed)
    rows = []
    for day in range(60):
        for trip in range(24):
            traffic = rng.random()
            recent = max(0, rng.gauss(100 + 300 * traffic, 90))
            age = rng.randint(0, 240)
            actual = max(0, 30 + .72 * recent + 120 * traffic + rng.gauss(0, 65))
            rows.append(dict(day=day, trip=trip, traffic=traffic, recent=recent, age=age, actual=actual))
    return rows


def features(row):
    return [1.0, row["recent"], row["traffic"]]


def fit(rows):
    # Ordinary least squares with a small, fixed feature set.
    xs = [features(row) for row in rows if row["age"] <= 120]
    ys = [row["actual"] for row in rows if row["age"] <= 120]
    matrix = [[sum(x[i] * x[j] for x in xs) for j in range(3)] +
              [sum(x[i] * y for x, y in zip(xs, ys))] for i in range(3)]
    for i in range(3):
        pivot = max(range(i, 3), key=lambda j: abs(matrix[j][i]))
        matrix[i], matrix[pivot] = matrix[pivot], matrix[i]
        scale = matrix[i][i]
        if abs(scale) < 1e-10:
            raise ValueError("Singular training data")
        matrix[i] = [v / scale for v in matrix[i]]
        for j in range(3):
            if j != i:
                factor = matrix[j][i]
                matrix[j] = [a - factor * b for a, b in zip(matrix[j], matrix[i])]
    return [row[-1] for row in matrix]


def predict(row, coefficients):
    if row["age"] > 120:
        return 0.0
    return max(0, sum(a * b for a, b in zip(features(row), coefficients)))


def capacity_plan(demand, vehicles):
    """Choose the least-cost feasible subset of a small reserve fleet."""
    if demand < 0 or len(vehicles) > 16:
        raise ValueError("Invalid scenario")
    options = []
    for count in range(len(vehicles) + 1):
        for subset in itertools.combinations(vehicles, count):
            capacity = sum(v["capacity"] for v in subset)
            if capacity >= demand:
                options.append((sum(v["cost"] for v in subset), capacity, tuple(v["id"] for v in subset)))
    if not options:
        return {"feasible": False, "demand": demand}
    cost, capacity, ids = min(options)
    return {"feasible": True, "demand": demand, "vehicles": list(ids), "capacity": capacity, "cost": cost}


def evaluate():
    rows = samples()
    train = [r for r in rows if r["day"] < 36]
    calibration = [r for r in rows if 36 <= r["day"] < 48]
    test = [r for r in rows if r["day"] >= 48]
    coefficients = fit(train)
    radius = percentile([abs(r["actual"] - predict(r, coefficients)) for r in calibration], .9)
    result = {"dataset": "synthetic-seed-42-v1", "split": "days 0-35 train, 36-47 calibrate, 48-59 test",
              "testSamples": len(test), "staleFraction": round(mean(r["age"] > 120 for r in test), 4)}
    for name, fn in [("scheduled", lambda r: 0), ("recentDelay", lambda r: r["recent"] if r["age"] <= 120 else 0),
                     ("linearExperiment", lambda r: predict(r, coefficients))]:
        errors = [abs(r["actual"] - fn(r)) for r in test]
        result[name] = {"maeSeconds": round(mean(errors), 2), "p90AbsoluteErrorSeconds": round(percentile(errors, .9), 2)}
    result["linearExperiment"]["intervalRadiusSeconds"] = round(radius, 2)
    result["linearExperiment"]["intervalCoverage"] = round(mean(
        abs(r["actual"] - predict(r, coefficients)) <= radius for r in test), 4)
    result["capacityScenario"] = capacity_plan(32, [{"id": "A", "capacity": 20, "cost": 10},
        {"id": "B", "capacity": 18, "cost": 9}, {"id": "C", "capacity": 40, "cost": 17}])
    return result


def route_scenarios(seed=42):
    """Independent synthetic routes and service days for a held-out evaluation."""
    rng = random.Random(seed)
    rows = []
    for route in range(4):
        for day in range(60):
            for trip in range(16):
                traffic = rng.random()
                age = rng.randint(0, 240)
                recent = max(0, rng.gauss(80 + 250 * traffic + 20 * route, 70))
                for scenario in ("stable", "drift", "sparse"):
                    if scenario == "sparse" and rng.random() < .65:
                        continue
                    shift = 180 if scenario == "drift" and day >= 48 else 0
                    actual = max(0, 25 + .75 * recent + 110 * traffic + shift + rng.gauss(0, 65))
                    rows.append(dict(route=route, day=day, trip=trip, scenario=scenario,
                                     traffic=traffic, age=age, recent=recent, actual=actual))
    return rows


def evaluate_routes():
    rows = route_scenarios()
    result = {"dataset": "synthetic-route-scenarios-seed-42-v1",
              "split": "routes 0-2 days 0-35 train, 36-47 calibrate; all routes days 48-59 test; route 3 unseen",
              "deployment": "experimental"}
    for scenario in ("stable", "drift", "sparse"):
        selected = [r for r in rows if r["scenario"] == scenario]
        train = [r for r in selected if r["route"] < 3 and r["day"] < 36]
        calibration = [r for r in selected if r["route"] < 3 and 36 <= r["day"] < 48]
        test = [r for r in selected if r["day"] >= 48]
        coefficients = fit(train)
        radius = percentile([abs(r["actual"] - predict(r, coefficients)) for r in calibration], .9)
        groups = {}
        for route in range(4):
            subset = [r for r in test if r["route"] == route]
            scores = {}
            for name, fn in (("scheduled", lambda r: 0), ("recent", lambda r: r["recent"] if r["age"] <= 120 else 0),
                             ("linear", lambda r: predict(r, coefficients))):
                errors = [abs(r["actual"] - fn(r)) for r in subset]
                scores[name] = {"maeSeconds": round(mean(errors), 2),
                                "p90Seconds": round(percentile(errors, .9), 2)}
            scores["linear"]["coverage"] = round(mean(abs(r["actual"] - predict(r, coefficients)) <= radius for r in subset), 4)
            scores["samples"] = len(subset)
            groups[str(route)] = scores
        days = {}
        for day in range(48, 60):
            subset = [r for r in test if r["day"] == day]
            if not subset:
                continue
            errors = [abs(r["actual"] - predict(r, coefficients)) for r in subset]
            recent = [abs(r["actual"] - (r["recent"] if r["age"] <= 120 else 0)) for r in subset]
            days[str(day)] = {"samples": len(subset), "linearMaeSeconds": round(mean(errors), 2),
                              "linearP90Seconds": round(percentile(errors, .9), 2),
                              "recentMaeSeconds": round(mean(recent), 2),
                              "coverage": round(mean(e <= radius for e in errors), 4)}
        # The held-out route and sparse scenario must both pass before considering deployment.
        def gate(scores):
            linear, recent = scores["linear"], scores["recent"]
            return {"maeNoWorse": linear["maeSeconds"] <= recent["maeSeconds"],
                    "p90Within10Percent": linear["p90Seconds"] <= 1.1 * recent["p90Seconds"],
                    "coverageAtLeast80Percent": linear["coverage"] >= .8}
        all_scores = {}
        for name, fn in (("recent", lambda r: r["recent"] if r["age"] <= 120 else 0),
                         ("linear", lambda r: predict(r, coefficients))):
            errors = [abs(r["actual"] - fn(r)) for r in test]
            all_scores[name] = {"maeSeconds": round(mean(errors), 2),
                                "p90Seconds": round(percentile(errors, .9), 2)}
        all_scores["linear"]["coverage"] = round(mean(
            abs(r["actual"] - predict(r, coefficients)) <= radius for r in test), 4)
        gates = {"unseenRoute": gate(groups["3"]), "allRoutes": gate(all_scores)}
        result[scenario] = {"intervalRadiusSeconds": round(radius, 2), "routes": groups,
                            "serviceDays": days, "gates": gates}
    checks = [check for scenario in ("stable", "drift", "sparse")
              for group in result[scenario]["gates"].values() for check in group.values()]
    result["deploymentGate"] = {"criteria": "Each scenario and unseen route: MAE <= recent, P90 <= 110% of recent, coverage >= 80%",
                                "passed": all(checks)}
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--output")
    parser.add_argument("--routes", action="store_true")
    args = parser.parse_args()
    report = json.dumps(evaluate_routes() if args.routes else evaluate(), indent=2) + "\n"
    if args.output:
        from pathlib import Path
        Path(args.output).write_text(report)
    else:
        print(report, end="")
