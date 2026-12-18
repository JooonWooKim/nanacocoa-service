"""Check the two simple single-line CI jobs without requiring a YAML package."""
from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[3]


class QualityWorkflowTest(unittest.TestCase):
    def test_unit_jobs_pin_runtimes_and_propagate_failures(self):
        workflow = (ROOT / ".github/workflows/quality.yml").read_text(encoding="utf-8")
        harness = (ROOT / "scripts/harness").read_text(encoding="utf-8")
        jobs = re.split(r"^  ([\w-]+):[ \t]*$", workflow.split("\njobs:\n", 1)[1], flags=re.M)
        by_name = dict(zip(jobs[1::2], jobs[2::2]))
        for name, language, runtime, command in (
            ("test-js", "JavaScript", "node", "node --test src/test/js/*.test.cjs"),
            ("test-python", "Python", "python", "python3 -B -m unittest discover -s src/test/python"),
        ):
            with self.subTest(job=name):
                job = by_name[name]
                self.assertIn(f"    name: {language} 단위 테스트", job.splitlines())
                self.assertRegex(job, r"(?m)^ +uses: actions/checkout@[0-9a-f]{40}\b")
                self.assertIn("          persist-credentials: false", job.splitlines())
                self.assertRegex(job, rf"(?m)^ +uses: actions/setup-{runtime}@[0-9a-f]{{40}}\b")
                self.assertRegex(job, rf"(?m)^ +{runtime}-version: '\d+\.\d+\.\d+'$")
                self.assertIn("        run: " + command, job.splitlines())
                self.assertLess(job.index(f"actions/setup-{runtime}@"), job.index("run: " + command))
                self.assertNotRegex(job, r"(?m)^\s*(?:if|continue-on-error):")
                self.assertIn("exec " + command, harness)


if __name__ == "__main__":
    unittest.main()
