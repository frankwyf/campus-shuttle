#!/usr/bin/env python3
"""Require successful push checks for the exact commit being released."""
import argparse
import json
import os
import re
from urllib.request import Request, urlopen

REQUIRED = {
    "ci.yml": {"server", "mysql", "web", "mobile", "ios", "experiments", "browser"},
    "security.yml": {"osv", "codeql (java-kotlin)", "codeql (javascript-typescript)"},
    "mobile-journeys.yml": {"android-journey", "ios-journey"},
}

def validate_run(runs, jobs, sha, required):
    candidates = [r for r in runs if r["head_sha"] == sha and r["event"] == "push"
                  and r["head_branch"] == "main"]
    if not candidates:
        raise ValueError("No main push run for release commit")
    run = max(candidates, key=lambda r: (r["run_number"], r["run_attempt"]))
    if run["status"] != "completed" or run["conclusion"] != "success":
        raise ValueError("Latest run did not succeed")
    results = jobs(run["id"])
    passed = {j["name"] for j in results if j["status"] == "completed" and j["conclusion"] == "success"}
    if not required <= passed:
        raise ValueError("Missing successful jobs: " + ", ".join(sorted(required - passed)))

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--sha", required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[0-9a-f]{40}", args.sha):
        raise SystemExit("Expected a full commit SHA")
    repo = os.environ["GITHUB_REPOSITORY"]
    token = os.environ["GH_TOKEN"]
    def get(path):
        request = Request("https://api.github.com/repos/" + repo + "/" + path,
            headers={"Authorization": "Bearer " + token, "Accept": "application/vnd.github+json",
                     "X-GitHub-Api-Version": "2022-11-28"})
        with urlopen(request, timeout=30) as response:
            return json.load(response)
    def jobs(run_id):
        return get(f"actions/runs/{run_id}/jobs?per_page=100")["jobs"]
    for workflow, required in REQUIRED.items():
        runs = get(f"actions/workflows/{workflow}/runs?head_sha={args.sha}&event=push&branch=main&per_page=100")["workflow_runs"]
        validate_run(runs, jobs, args.sha, required)
        print(workflow + " passed for " + args.sha)

if __name__ == "__main__":
    main()
