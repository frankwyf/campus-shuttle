#!/usr/bin/env python3
"""Query OSV for public package versions in a generated inventory."""
import argparse
import json
import subprocess
from pathlib import Path
from urllib.parse import unquote

parser = argparse.ArgumentParser()
parser.add_argument("inventory")
parser.add_argument("--output", required=True)
parser.add_argument("--fail-on-findings", action="store_true")
args = parser.parse_args()
components = json.loads(Path(args.inventory).read_text())["components"]
queries = []
unqueried = []
for component in components:
    purl = component["purl"]
    package, version = purl.rsplit("@", 1)
    name = unquote(package.split("/", 1)[1])
    kind = package.split(":", 1)[1].split("/", 1)[0]
    if kind == "maven":
        name = name.replace("/", ":", 1)
        ecosystem = "Maven"
    elif kind == "npm":
        ecosystem = "npm"
    elif kind == "pub":
        ecosystem = "Pub"
    else:
        unqueried.append(purl)
        continue
    queries.append((component["purl"], {"package": {"name": name, "ecosystem": ecosystem}, "version": unquote(version)}))

findings = []
for start in range(0, len(queries), 100):
    batch = queries[start:start+100]
    payload = json.dumps({"queries": [q for _, q in batch]})
    response = subprocess.run(["curl", "-fsS", "--retry", "3", "--retry-all-errors", "--max-time", "60", "-H", "Content-Type: application/json",
        "--data-binary", "@-", "https://api.osv.dev/v1/querybatch"], input=payload, text=True,
        capture_output=True, check=True)
    results = json.loads(response.stdout)["results"]
    if len(results) != len(batch):
        raise RuntimeError("Incomplete OSV response")
    for (purl, _), result in zip(batch, results):
        ids = [v["id"] for v in result.get("vulns", [])]
        if ids:
            findings.append({"component": purl, "advisories": ids})
Path(args.output).write_text(json.dumps({"queried": len(queries), "unqueried": unqueried, "findings": findings}, indent=2) + "\n")
print(f"Queried {len(queries)} packages; {len(findings)} have advisories.")

if args.fail_on_findings and (findings or unqueried):
    raise SystemExit(1)
