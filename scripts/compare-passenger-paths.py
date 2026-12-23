#!/usr/bin/env python3
"""Check the paired synthetic browser runs against the frozen task targets."""
import argparse
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("baseline", type=Path)
    parser.add_argument("candidate", type=Path)
    args = parser.parse_args()
    tasks = json.loads((ROOT / "evals/passenger-tasks-v1.json").read_text())
    runs = [json.loads(path.read_text()) for path in (args.baseline, args.candidate)]
    indexed = []
    for run, version in zip(runs, ("baseline", "candidate")):
        rows = {row["id"]: row for row in run["results"]}
        if run["version"] != version or len(rows) != len(tasks) or len(run["results"]) != len(tasks):
            raise SystemExit("Run version or task count mismatch")
        indexed.append(rows)
    failures = []
    for task in tasks:
        try:
            before, after = (rows[task["id"]] for rows in indexed)
            if any(row["scenario"] != task["scenario"] or not row["completed"] for row in (before, after)):
                failures.append(task["id"] + " incomplete or mismatched")
            elif before["pageChanges"] - after["pageChanges"] < task["minPageChangeReduction"]:
                failures.append(task["id"] + " missed page-change reduction")
        except KeyError:
            failures.append(task["id"] + " missing result")
    for rows, version in zip(indexed, ("baseline", "candidate")):
        print(version, "completed", sum(r["completed"] for r in rows.values()), "/", len(tasks),
              "steps", sum(r["steps"] for r in rows.values()),
              "page changes", sum(r["pageChanges"] for r in rows.values()))
    if failures:
        raise SystemExit("; ".join(failures))


if __name__ == "__main__":
    main()
