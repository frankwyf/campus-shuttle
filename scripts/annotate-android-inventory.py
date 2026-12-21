#!/usr/bin/env python3
"""Annotate resolved Gradle coordinates with cached POM license declarations."""
import argparse
import json
import os
import xml.etree.ElementTree as ET
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("resolved")
parser.add_argument("--cache", default=os.environ.get("GRADLE_USER_HOME", str(Path.home() / ".gradle")))
parser.add_argument("--output", required=True)
args = parser.parse_args()
cache = Path(args.cache) / "caches/modules-2/files-2.1"
modules = json.loads(Path(args.resolved).read_text())
for module in modules:
    directory = cache / module["group"] / module["name"] / module["version"]
    licenses = []
    for pom in sorted(directory.glob("*/*.pom")):
        try:
            root = ET.parse(pom).getroot()
        except ET.ParseError:
            continue
        for license_node in root.findall("./{*}licenses/{*}license"):
            entry = {"name": license_node.findtext("{*}name") or "",
                     "url": license_node.findtext("{*}url") or ""}
            if entry not in licenses:
                licenses.append(entry)
    module["declaredLicenses"] = licenses
    module["licenseEvidence"] = "cached module POM" if licenses else "not declared in cached module POM"
report = {"scope": "Android releaseRuntimeClasspath", "formatVersion": 1,
          "limitations": ["POM declarations may be inherited or absent",
                          "License declarations do not establish redistribution rights",
                          "Android SDK and Flutter engine terms require separate review"], "modules": modules}
Path(args.output).write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n")
