#!/usr/bin/env python3
"""Compare resolved Android release coordinates with the reviewed snapshot."""
import json
import sys
from pathlib import Path

resolved = json.loads(Path(sys.argv[1]).read_text())
snapshot = json.loads((Path(__file__).resolve().parents[1] /
                       "docs/inventories/android-release.json").read_text())["modules"]
fields = ("group", "name", "version", "dependencies")
actual = [{key: module[key] for key in fields} for module in snapshot]
if actual != resolved:
    expected_ids = {f"{m['group']}:{m['name']}:{m['version']}" for m in actual}
    actual_ids = {f"{m['group']}:{m['name']}:{m['version']}" for m in resolved}
    print("Added:", *sorted(actual_ids - expected_ids), sep="\n", file=sys.stderr)
    print("Removed:", *sorted(expected_ids - actual_ids), sep="\n", file=sys.stderr)
    raise SystemExit("Android dependency graph changed. Review and regenerate the inventory.")
print(f"Android release inventory matches {len(resolved)} modules.")
