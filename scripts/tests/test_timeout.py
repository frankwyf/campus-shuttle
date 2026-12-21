import subprocess
import sys
import unittest
from pathlib import Path

WATCHDOG = Path(__file__).resolve().parents[1] / "run-with-timeout.py"


class TimeoutTests(unittest.TestCase):
    def run_command(self, timeout, code):
        return subprocess.run(
            [sys.executable, str(WATCHDOG), timeout, sys.executable, "-c", code],
            capture_output=True, text=True, timeout=15,
        )

    def test_success_and_failure_are_preserved(self):
        self.assertEqual(self.run_command("5", "pass").returncode, 0)
        self.assertEqual(self.run_command("5", "raise SystemExit(7)").returncode, 7)

    def test_timeout_returns_124(self):
        result = self.run_command("0.2", "import time; time.sleep(30)")
        self.assertEqual(result.returncode, 124)
        self.assertIn("exceeded", result.stderr)

    def test_invalid_timeout(self):
        self.assertNotEqual(self.run_command("0", "pass").returncode, 0)


if __name__ == "__main__":
    unittest.main()
