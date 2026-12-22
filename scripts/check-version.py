#!/usr/bin/env python3
"""Verify the development version and published showcase configuration."""
import argparse
import json
import re
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser()
parser.add_argument("--tag")
args = parser.parse_args()
subprocess.run(["python3", str(root / "scripts/sync-versions.py"), "--check"], check=True)
versions = json.loads((root / "project-versions.json").read_text())
if args.tag and args.tag != "v" + versions["development"]:
    raise SystemExit("Release tag does not match the development version")
for path in ("server/Dockerfile", ".github/workflows/security.yml", "web/playwright.config.ts"):
    if re.search(r"campus-shuttle-api-\d+\.\d+\.\d+\.jar", (root / path).read_text()):
        raise SystemExit("Hardcoded artifact version in " + path)
print("Project version configuration is valid.")
