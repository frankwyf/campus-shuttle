import importlib.util
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("release_notes", ROOT / "scripts/build-release-notes.py")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)
SHA = "a" * 40


class ReleaseNotesTest(unittest.TestCase):
    def test_combines_reviewed_notes_with_commit_links(self):
        notes = MODULE.render_notes(ROOT, "v0.4.0", "example/shuttle", SHA)
        for language in ("zh-CN", "ja", "en"):
            source = ROOT / "docs/releases" / f"v0.4.0-{language}.md"
            self.assertIn(source.read_text(encoding="utf-8").splitlines()[0], notes)
        self.assertIn(f"https://github.com/example/shuttle/blob/{SHA}/docs/release.md", notes)
        self.assertNotIn("](../", notes)

    def test_rejects_invalid_tag_and_escaping_links(self):
        with self.assertRaises(ValueError):
            MODULE.render_notes(ROOT, "../v0.4.0", "example/shuttle", SHA)
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            releases = root / "docs/releases"
            releases.mkdir(parents=True)
            (releases / "v0.4.0-zh-CN.md").write_text("[bad](../../../outside)", encoding="utf-8")
            with self.assertRaises(ValueError):
                MODULE.render_notes(root, "v0.4.0", "example/shuttle", SHA)


if __name__ == "__main__":
    unittest.main()
