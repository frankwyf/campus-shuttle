import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]


class BuildSiteTest(unittest.TestCase):
    def test_private_release_preview_does_not_modify_checked_in_site(self):
        versions = json.loads((ROOT / "project-versions.json").read_text())
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "preview"
            subprocess.run([sys.executable, str(ROOT / "scripts/build-site.py"),
                            "--output", str(output), "--release-version",
                            versions["development"]], check=True)
            self.assertIn("v" + versions["development"], (output / "index.html").read_text())
            self.assertIn(versions["development"], (output / "version.mjs").read_text())
            self.assertIn(versions["published"], (ROOT / "site/version.mjs").read_text())

    def test_rejects_unreviewed_version(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "preview"
            result = subprocess.run([sys.executable, str(ROOT / "scripts/build-site.py"),
                                     "--output", str(output), "--release-version", "invalid"],
                                    capture_output=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertFalse(output.exists())


if __name__ == "__main__":
    unittest.main()
