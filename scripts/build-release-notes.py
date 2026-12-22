#!/usr/bin/env python3
"""Combine reviewed release notes and resolve repository links for GitHub Releases."""
import argparse
import posixpath
import re
from pathlib import Path
from urllib.parse import urlsplit


def render_notes(root, tag, repo, sha):
    if not re.fullmatch(r"v\d+\.\d+\.\d+(?:-[a-zA-Z0-9.]+)?", tag):
        raise ValueError("Invalid release tag")
    if not re.fullmatch(r"[\w.-]+/[\w.-]+", repo) or not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise ValueError("Expected a repository and full commit SHA")
    sections = []
    for language in ("zh-CN", "ja", "en"):
        source = root / "docs" / "releases" / f"{tag}-{language}.md"
        text = source.read_text(encoding="utf-8").strip()

        def resolve_link(match):
            target = match.group(1)
            parsed = urlsplit(target)
            if parsed.scheme or parsed.netloc or target.startswith("#"):
                return match.group(0)
            path = posixpath.normpath(posixpath.join("docs/releases", parsed.path))
            if path == ".." or path.startswith("../") or path.startswith("/"):
                raise ValueError("Release note link escapes the repository")
            suffix = ("?" + parsed.query if parsed.query else "") + ("#" + parsed.fragment if parsed.fragment else "")
            return "](https://github.com/" + repo + "/blob/" + sha + "/" + path + suffix + ")"

        sections.append(re.sub(r"\]\(([^\s)]+)\)", resolve_link, text))
    return "\n\n---\n\n".join(sections) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--tag", required=True)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--sha", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    root = Path(__file__).resolve().parent.parent
    args.output.write_text(render_notes(root, args.tag, args.repo, args.sha), encoding="utf-8")
