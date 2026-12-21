#!/usr/bin/env python3
"""Check release artifacts for common credential and local path patterns."""
import io
import re
import sys
import tarfile
import zipfile
from pathlib import Path

patterns = [
    re.compile(b"/" + rb"Users/[^/\x00\s]+/"),
    re.compile(b"/" + rb"Volumes/[^/\x00\s]+/"),
    re.compile(b"/" + rb"private/tmp/"),
    re.compile(rb"gh[pousr]_[A-Za-z0-9]{30,}"),
    re.compile(rb"AKIA[0-9A-Z]{16}"),
    re.compile(rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----\r?\n[A-Za-z0-9+/=]{40,}"),
]
findings = []


def inspect(name, data, depth=0):
    if any(pattern.search(data) for pattern in patterns):
        findings.append(name)
    if depth < 2 and name.endswith((".jar", ".zip")) and zipfile.is_zipfile(io.BytesIO(data)):
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            for entry in archive.infolist():
                if not entry.is_dir():
                    inspect(name + "!" + entry.filename, archive.read(entry), depth + 1)


root = Path(sys.argv[1])
for path in sorted(root.iterdir()):
    if not path.is_file():
        continue
    if path.suffix == ".apk":
        findings.append(path.name + " (distribution signing review required)")
    elif path.name.endswith(".tar.gz"):
        with tarfile.open(path) as archive:
            for entry in archive:
                if entry.isfile():
                    inspect(path.name + "!" + entry.name, archive.extractfile(entry).read())
    else:
        inspect(path.name, path.read_bytes())

if findings:
    print("Review required for:", *findings, sep="\n", file=sys.stderr)
    raise SystemExit(1)
print("Release artifact pattern checks passed.")
