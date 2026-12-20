#!/usr/bin/env python3
"""Check release version consistency without loading project dependencies."""
import argparse
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser()
parser.add_argument("--tag")
args = parser.parse_args()
pom = ET.parse(root / "server/pom.xml").getroot()
version = pom.find("{http://maven.apache.org/POM/4.0.0}version").text
web = json.loads((root / "web/package.json").read_text())["version"]
mobile = re.search(r"(?m)^version: ([^+\s]+)", (root / "mobile/pubspec.yaml").read_text()).group(1)
if not (version == web == mobile) or (args.tag and args.tag != "v" + version):
    raise SystemExit("Project versions or release tag do not match")
print("Project versions match.")
