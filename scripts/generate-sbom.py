#!/usr/bin/env python3
"""Build a CycloneDX inventory from the packaged API and client lockfiles."""
import argparse
import base64
import hashlib
import json
import json
import re
import zipfile
from pathlib import Path
from urllib.parse import quote

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser()
parser.add_argument("--jar", required=True)
parser.add_argument("--output", required=True)
parser.add_argument("--coordinates", help="Maven runtime dependency list, defaults to the JAR's target directory")
args = parser.parse_args()
components = {}


def add(name, version, purl, digest=None, algorithm="SHA-256", properties=None):
    component = {"type": "library", "name": name, "version": version, "purl": purl, "bom-ref": purl}
    if digest:
        component["hashes"] = [{"alg": algorithm, "content": digest}]
    if properties:
        component["properties"] = [{"name": k, "value": str(v)} for k, v in sorted(properties.items())]
    components[purl] = component


def escape(value):
    return quote(value, safe="")


coordinates = Path(args.coordinates) if args.coordinates else Path(args.jar).parent / "dependency-coordinates.txt"
if not coordinates.is_file():
    raise SystemExit("Missing Maven runtime coordinates. Run mvn package first.")
artifacts = {}
for line in coordinates.read_text().splitlines():
    fields = line.strip().split()
    if not fields:
        continue
    parts = fields[0].split(":")
    if len(parts) == 5:
        group, artifact, kind, version, scope = parts
        classifier = ""
    elif len(parts) == 6:
        group, artifact, kind, classifier, version, scope = parts
    else:
        continue
    if kind != "jar" or scope not in ("compile", "runtime"):
        continue
    filename = artifact + "-" + version + ("-" + classifier if classifier else "")
    entry = (group, artifact, version)
    if filename in artifacts and artifacts[filename] != entry:
        raise SystemExit("Ambiguous Maven artifact: " + filename)
    artifacts[filename] = entry

with zipfile.ZipFile(args.jar) as jar:
    for name in sorted(jar.namelist()):
        if not name.startswith("BOOT-INF/lib/") or not name.endswith(".jar"):
            continue
        data = jar.read(name)
        filename = Path(name).stem
        entry = artifacts.get(filename)
        # Spring Boot adds its own jarmode library during repackaging.
        if not entry and filename.startswith("spring-boot-jarmode-tools-"):
            entry = ("org.springframework.boot", "spring-boot-jarmode-tools",
                     filename.removeprefix("spring-boot-jarmode-tools-"))
        if not entry:
            raise SystemExit("No Maven coordinates for packaged artifact: " + filename)
        group, artifact, version = entry
        purl = f"pkg:maven/{escape(group)}/{escape(artifact)}@{escape(version)}"
        add(group + ":" + artifact, version, purl, hashlib.sha256(data).hexdigest())

npm = json.loads((root / "web/package-lock.json").read_text())
for path, entry in npm["packages"].items():
    if not path or "version" not in entry:
        continue
    name = entry.get("name") or path.rsplit("node_modules/", 1)[-1]
    version = entry["version"]
    purl = "pkg:npm/" + quote(name, safe="/") + "@" + escape(version)
    integrity = entry.get("integrity", "")
    digest, alg = None, "SHA-512"
    if integrity.startswith(("sha512-", "sha256-")):
        prefix, value = integrity.split("-", 1)
        digest = base64.b64decode(value).hex()
        alg = "SHA-512" if prefix == "sha512" else "SHA-256"
    add(name, version, purl, digest, alg, {"declared-license": entry.get("license", "unknown")})

# Parse hosted entries from the generated pub lockfile. SDK packages are excluded.
lock = (root / "mobile/pubspec.lock").read_text()
for block in re.split(r"(?m)^  (?=[a-zA-Z0-9_]+:\s*$)", lock)[1:]:
    name = block.split(":", 1)[0]
    version = re.search(r'^    version: "?([^"\n]+)"?$', block, re.M)
    digest = re.search(r'^      sha256: "?([0-9a-f]{64})"?$' , block, re.M)
    if "    source: hosted" in block and version and digest:
        v = version.group(1)
        add(name, v, f"pkg:pub/{escape(name)}@{escape(v)}", digest.group(1))

bom = {"bomFormat": "CycloneDX", "specVersion": "1.6", "version": 1,
       "metadata": {"component": {"type": "application", "name": "Campus Shuttle", "version": json.loads((root / "project-versions.json").read_text())["development"]}},
       "components": [components[k] for k in sorted(components)]}
Path(args.output).write_text(json.dumps(bom, indent=2) + "\n")
print(f"Recorded {len(components)} components.")
