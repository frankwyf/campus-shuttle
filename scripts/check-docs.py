#!/usr/bin/env python3
"""Check local Markdown links and SVG well-formedness."""
import re
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[1]
errors = []
for path in sorted(root.rglob("*.md")):
    if any(part in {".git", "node_modules", "target", "build", ".dart_tool"} for part in path.relative_to(root).parts):
        continue
    for target in re.findall(r"!?\[[^\]]*\]\(([^\s)]+)\)", path.read_text(encoding="utf-8")):
        url = urlsplit(target)
        if url.scheme or url.netloc or not url.path:
            continue
        resolved = (path.parent / unquote(url.path)).resolve()
        if not resolved.exists():
            errors.append(f"{path.relative_to(root)}: {target}")
for path in sorted((root / "docs/images").glob("*.svg")):
    try:
        ET.parse(path)
    except ET.ParseError as error:
        errors.append(f"{path.relative_to(root)}: {error}")
if errors:
    raise SystemExit("\n".join(errors))
print("Local documentation links and SVG files are valid.")
