import json
from pathlib import Path
import runpy
import shlex
import subprocess
import tempfile
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[3]
DAEMON = runpy.run_path(str(ROOT / "scripts/lightsail_daemon.py"))


class Bootstrap(unittest.TestCase):
    def test_swapfile_dd_creates_once_without_overwriting(self):
        script = (ROOT / "scripts/bootstrap-lightsail.sh").read_text()
        command, = [line.split("; dd ", 1)[1].removesuffix(")") for line in script.splitlines()
                    if "; dd " in line and "of=/swapfile" in line]
        args = shlex.split(command)
        self.assertEqual([arg for arg in args if arg.startswith("of=")], ["of=/swapfile"])
        self.assertIn("count=2048", args)
        # 실제 부트스트랩의 dd 옵션을 유지하고 임시 파일 한 블록만 쓴다.
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "swapfile"
            args[args.index("of=/swapfile")] = f"of={path}"
            args[args.index("count=2048")] = "count=1"
            first = subprocess.run(["dd", *args], capture_output=True)
            self.assertEqual(first.returncode, 0, first.stderr)
            self.assertEqual(path.stat().st_size, 1024 * 1024)
            path.write_bytes(b"existing swap")
            second = subprocess.run(["dd", *args], capture_output=True)
            self.assertNotEqual(second.returncode, 0)
            self.assertEqual(path.read_bytes(), b"existing swap")

    def test_shell_syntax_and_release_defaults(self):
        subprocess.run(["sh", "-n", ROOT / "scripts/bootstrap-lightsail.sh"], check=True)
        values = dict(line.split("=", 1) for line in (ROOT / "deploy/lightsail.env.example").read_text().splitlines()
                      if line and not line.startswith("#"))
        for name in ("TOSS_PAYMENTS_ENABLED", "POLICY_SIGNUP_ENABLED", "CHECKOUT_ACCEPTING_NEW_ORDERS",
                     "PAYMENT_RECONCILIATION_ENABLED", "NOTIFICATIONS_ENABLED"):
            self.assertEqual(values[name], "false")
        self.assertEqual(values["PRODUCT_IMAGE_STORAGE_MODE"], "local")
        self.assertEqual(values["PRODUCT_IMAGE_PUBLIC_BASE_URL"], "https://" + values["APP_DOMAIN"] + "/product-images")
        for key, value in values.items():
            if key.endswith(("PASSWORD", "SECRET", "_KEY", "_ID")):
                self.assertFalse(value)

    @patch("subprocess.run")
    def test_merge_is_idempotent_and_preserves_original(self, validate):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "daemon.json"
            original = '{"labels":["host=test"],"log-opts":{"labels":"app"}}'
            path.write_text(original)
            DAEMON["configure"](path)
            first = path.read_bytes()
            self.assertEqual(json.loads(first), {"labels": ["host=test"], "live-restore": True,
                             "log-driver": "json-file", "log-opts": {"labels": "app", "max-size": "10m", "max-file": "3"}})
            DAEMON["configure"](path)
            self.assertEqual(path.read_bytes(), first)
            self.assertEqual((Path(directory) / "daemon.json.before-nanacocoa").read_text(), original)
            validate.assert_called_once()

    def test_existing_driver_and_conflicts_are_preserved(self):
        config = {"log-driver": "journald", "live-restore": False}
        self.assertFalse(DAEMON["merge"](config))
        self.assertEqual(config, {"log-driver": "journald", "live-restore": False})

    @patch("subprocess.run", side_effect=subprocess.CalledProcessError(1, "dockerd"))
    def test_validation_failure_does_not_replace_daemon(self, validate):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "daemon.json"
            path.write_text("{}")
            with self.assertRaises(subprocess.CalledProcessError):
                DAEMON["configure"](path)
            self.assertEqual(path.read_text(), "{}")
            self.assertEqual(list(path.parent.iterdir()), [path])
