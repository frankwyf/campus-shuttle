import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("gate", pathlib.Path(__file__).parents[1] / "gate-release.py")
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)

class GateTest(unittest.TestCase):
    def test_exact_commit_latest_attempt_and_required_jobs(self):
        run = {"head_sha": "abc", "event": "push", "head_branch": "main", "run_number": 1,
               "run_attempt": 1, "status": "completed", "conclusion": "success", "id": 2}
        jobs = lambda _: [{"name": "server", "status": "completed", "conclusion": "success"}]
        gate.validate_run([run], jobs, "abc", {"server"})
        for runs, sha, required in [([run], "other", {"server"}),
                                    ([run], "abc", {"ios"}),
                                    ([run, dict(run, run_attempt=2, conclusion="failure")], "abc", {"server"})]:
            with self.assertRaises(ValueError):
                gate.validate_run(runs, jobs, sha, required)
