#!/usr/bin/env python3
"""Build a CycloneDX inventory from the packaged API and client lockfiles."""
import argparse
import base64
import hashlib
import io
import json
import os
import re
import zipfile
from pathlib import Path
from urllib.parse import quote

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser()
parser.add_argument("--jar", required=True)
parser.add_argument("--output", required=True)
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


repository = Path(os.environ.get("MAVEN_REPO_LOCAL", Path.home() / ".m2/repository"))
local_jars = {}
if repository.exists():
    for path in repository.rglob("*.jar"):
        local_jars.setdefault(path.name, []).append(path)

with zipfile.ZipFile(args.jar) as jar:
    for name in sorted(jar.namelist()):
        if not name.startswith("BOOT-INF/lib/") or not name.endswith(".jar"):
            continue
        data = jar.read(name)
        filename = Path(name).stem
        props = {}
        try:
            with zipfile.ZipFile(io.BytesIO(data)) as dependency:
                candidates = []
                for item in dependency.namelist():
                    if item.startswith("META-INF/maven/") and item.endswith("/pom.properties"):
                        text = dependency.read(item).decode("utf-8", errors="replace")
                        p = dict(re.findall(r"^(groupId|artifactId|version)\s*=\s*(.+)$", text, re.M))
                        if len(p) == 3:
                            candidates.append(p)
                props = next((p for p in candidates if filename == p["artifactId"] + "-" + p["version"]), {})
        except zipfile.BadZipFile:
            pass
        if not props:
            digest = hashlib.sha256(data).digest()
            for path in local_jars.get(filename + ".jar", []):
                if hashlib.sha256(path.read_bytes()).digest() == digest:
                    parts = path.relative_to(repository).parts
                    if len(parts) >= 4:
                        props = {"groupId": ".".join(parts[:-3]), "artifactId": parts[-3], "version": parts[-2]}
                        break
        # Spring Boot embeds this build-time library directly in its repackage tool.
        if not props and filename == "spring-boot-jarmode-tools-4.2.1":
            props = {"groupId": "org.springframework.boot", "artifactId": "spring-boot-jarmode-tools", "version": "4.2.1"}
        if props:
            group, artifact, version = props["groupId"], props["artifactId"], props["version"]
            purl = f"pkg:maven/{escape(group)}/{escape(artifact)}@{escape(version)}"
            display = group + ":" + artifact
        else:
            match = re.match(r"(.+?)-(\d[^/]*)$", filename)
            display, version = (match.group(1), match.group(2)) if match else (filename, "unknown")
            purl = f"pkg:generic/{escape(display)}@{escape(version)}"
        add(display, version, purl, hashlib.sha256(data).hexdigest())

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
       "metadata": {"component": {"type": "application", "name": "Campus Shuttle", "version": "0.1.0"}},
       "components": [components[k] for k in sorted(components)]}
Path(args.output).write_text(json.dumps(bom, indent=2) + "\n")
print(f"Recorded {len(components)} components.")
