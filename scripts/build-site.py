#!/usr/bin/env python3
"""Build the static, synthetic product showcase."""
import argparse
import shutil
from pathlib import Path

root = Path(__file__).resolve().parent.parent
parser = argparse.ArgumentParser()
parser.add_argument("--output", required=True)
args = parser.parse_args()
out = Path(args.output)
if out.exists():
    raise SystemExit("Output directory must not exist")
out.mkdir(parents=True)
for name in ("index.html", "style.css", "demo.mjs", "version.mjs"):
    shutil.copy2(root / "site" / name, out / name)
for name in ("architecture.svg", "workspace.png", "operations.png", "import-preview.png",
             "reservation-workspace.png", "assistant-workspace.png"):
    shutil.copy2(root / "docs/images" / name, out / name)
