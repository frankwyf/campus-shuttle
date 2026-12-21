#!/usr/bin/env python3
"""Preview or explicitly apply public-repository rulesets using the GitHub CLI."""
import argparse
import json
import re
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("repository", help="GitHub owner/name")
parser.add_argument("--apply", action="store_true", help="Apply after publication approval")
args = parser.parse_args()
if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", args.repository):
    parser.error("Expected owner/name")
files = sorted((root / ".github/rulesets").glob("*.json"))
rules = [json.loads(path.read_text()) for path in files]
for rule in rules:
    print(("Apply" if args.apply else "Preview") + " ruleset: " + rule["name"])
if not args.apply:
    raise SystemExit(0)


def api(*arguments):
    result = subprocess.run(["gh", "api", *arguments], check=True, capture_output=True, text=True)
    return json.loads(result.stdout) if result.stdout.strip() else None


repo = api("repos/" + args.repository)
if repo.get("visibility") != "public" or repo.get("full_name", "").lower() != args.repository.lower():
    raise SystemExit("Refusing to configure a non-public or mismatched repository.")
existing = api("repos/" + args.repository + "/rulesets?per_page=100")
for path, rule in zip(files, rules):
    matches = [item for item in existing if item["name"] == rule["name"]]
    if len(matches) > 1:
        raise SystemExit("Multiple rulesets have the same name. Review them manually.")
    endpoint = "repos/" + args.repository + "/rulesets"
    if matches:
        endpoint += "/" + str(matches[0]["id"])
    api("--method", "PUT" if matches else "POST", endpoint, "--input", str(path))
