#!/usr/bin/env python3
"""Check the iOS journey for the exact commit without building it twice."""
import json
import os
import re
import time
from urllib.request import Request, urlopen


def select_run(runs, sha, event):
    candidates = [run for run in runs if run["head_sha"] == sha
                  and (event == "workflow_dispatch" or run["event"] == event)]
    return max(candidates, key=lambda run: (run["run_number"], run["run_attempt"]), default=None)


def main():
    sha = os.environ["HEAD_SHA"]
    if not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise SystemExit("Expected a full commit SHA")
    repo = os.environ["GITHUB_REPOSITORY"]
    token = os.environ["GH_TOKEN"]
    event = os.environ["GITHUB_EVENT_NAME"]

    def get(path):
        request = Request("https://api.github.com/repos/" + repo + "/" + path,
                          headers={"Authorization": "Bearer " + token,
                                   "Accept": "application/vnd.github+json",
                                   "X-GitHub-Api-Version": "2022-11-28"})
        with urlopen(request, timeout=30) as response:
            return json.load(response)

    deadline = time.monotonic() + 3000
    while time.monotonic() < deadline:
        runs = get(f"actions/workflows/mobile-journeys.yml/runs?head_sha={sha}&per_page=100")["workflow_runs"]
        run = select_run(runs, sha, event)
        if run:
            jobs = get(f"actions/runs/{run['id']}/jobs?per_page=100")["jobs"]
            ios = next((job for job in jobs if job["name"] == "ios-journey"), None)
            if ios and ios["status"] == "completed":
                if ios["conclusion"] != "success":
                    raise SystemExit("iOS journey did not succeed")
                print(f"iOS build and journey passed for {sha} in run {run['id']}")
                return
            if run["status"] == "completed":
                raise SystemExit("Mobile journey completed without a successful iOS job")
        time.sleep(30)
    raise SystemExit("Timed out waiting for the iOS journey")


if __name__ == "__main__":
    main()
