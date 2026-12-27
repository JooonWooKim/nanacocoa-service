import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[3]
SHA = "a" * 40
OLD = "b" * 40

DOCKER = r'''#!/bin/sh
echo "$*" >> "$TRACE"
echo synthetic-sensitive >&2
case " $* " in
  *" config "*) cat "$MODEL";;
  *" image inspect "*) echo "$REVISION";;
  *" inspect "*) echo "nanacocoa-server:$OLD";;
  *" ps "*) if [ "$RUNNING" = yes ]; then echo appid; fi;;
  *mysqldump*) echo 'synthetic SQL'; exit "$DUMP";;
  *"exec mysql "*) cat > "$RESTORED";;
  *" up "*) exit "$UP";;
  *) exit 99;;
esac
'''


class Deployment(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.base = Path(temp.name)
        self.root = self.base / "checkout"
        for folder in ("scripts", "deploy/templates", "src/main/resources/policies"):
            (self.root / folder).mkdir(parents=True)
        for name in ("production.py", "backup-db.sh", "restore-db.sh", "deploy-release.sh"):
            shutil.copy(ROOT / "scripts" / name, self.root / "scripts")
        for name in ("deploy/templates/Caddyfile.template", "deploy/Caddyfile"):
            shutil.copy(ROOT / "deploy/templates/Caddyfile.template", self.root / name)
        (self.root / "src/main/resources/policies/catalog.json").write_text('{"documents":[]}')
        for name, content in {
            "docker": DOCKER,
            "git": '#!/bin/sh\nif [ "$1" = rev-parse ]; then echo "$REVISION_HEAD"; fi',
            "curl": '''#!/bin/sh
echo "$*" >> "$TRACE"
echo "$HEALTH"
''',
        }.items():
            stub = self.base / name
            stub.write_text(content)
            stub.chmod(0o700)
        self.trace = self.base / "calls"
        self.trace.touch()
        self.directory = self.base / "snapshots"
        self.restored = self.base / "restored"
        self.env = dict(os.environ, PATH=str(self.base) + ":" + os.environ["PATH"],
                        TRACE=str(self.trace), MODEL=str(self.base / "model"),
                        BACKUP_DIR=str(self.directory), RESTORED=str(self.restored),
                        REVISION=SHA, REVISION_HEAD=SHA, OLD=OLD, DUMP="0", UP="0", RUNNING="no",
                        HEALTH='{"status":"UP"}')
        self.app = dict(image="nanacocoa-server:" + SHA,
                        environment=dict(SPRING_PROFILES_ACTIVE="mysql,prod",
                                         POLICY_SIGNUP_ENABLED="false", NOTIFICATIONS_ENABLED="false"),
                        volumes=[], ports=[dict(host_ip="127.0.0.1", target=8080, published="8181")])
        for name in ("return-policy.yml", "shipping-carriers.yml"):
            path = self.base / name
            path.write_text("fixture")
            self.app["volumes"].append(dict(source=str(path), target="/run/nanacocoa/" + name))
        self.services = dict(mysql=dict(environment=dict(MYSQL_DATABASE="shop")), app=self.app,
                             caddy=dict(environment=dict(APP_DOMAIN="shop.example.test")))

    def invoke(self, name, *args, ok=True):
        Path(self.env["MODEL"]).write_text(json.dumps(dict(services=self.services)))
        result = subprocess.run([self.root / "scripts" / (name + ".sh"), *args],
                                env=self.env, capture_output=True, text=True, timeout=10)
        self.assertEqual(result.returncode == 0, ok, result.stderr)
        self.assertNotIn("synthetic-sensitive", result.stdout + result.stderr + self.trace.read_text())
        return result

    def test_backup_and_restore(self):
        self.invoke("backup-db")
        path, = self.directory.glob("*.sql")
        self.assertEqual(path.stat().st_mode & 0o777, 0o600)
        self.invoke("restore-db", path, ok=False)
        self.invoke("restore-db", path, "--confirm", "other", ok=False)
        self.env["RUNNING"] = "yes"
        self.invoke("restore-db", path, "--confirm", "shop", ok=False)
        self.assertFalse(self.restored.exists())
        self.env["RUNNING"] = "no"
        self.invoke("restore-db", path, "--confirm", "shop")
        self.assertEqual(self.restored.read_bytes(), path.read_bytes())
        self.assertEqual(len(list(self.directory.glob("*.sql"))), 2)
        self.assertLess(self.trace.read_text().rindex("mysqldump"), self.trace.read_text().index("exec mysql "))
        path.write_text("damaged")
        self.invoke("restore-db", path, "--confirm", "shop", ok=False)
        self.env["DUMP"] = "1"
        other, = set(self.directory.glob("*.sql")) - {path}
        self.invoke("restore-db", other, "--confirm", "shop", ok=False)
        self.assertEqual(self.trace.read_text().count("exec mysql "), 1)

    def test_deploy_and_rollback(self):
        self.env["RUNNING"] = "yes"
        self.invoke("deploy-release", SHA)
        calls = self.trace.read_text()
        self.assertLess(calls.index("mysqldump"), calls.index(" up "))
        self.assertIn("compose.tls-proxy.yml -f deploy/compose.lightsail.yml up", calls)
        self.assertIn("http://127.0.0.1:8181/actuator/health", calls)
        self.assertIn("https://shop.example.test/actuator/health", calls)
        self.env["UP"] = "1"
        self.assertIn("APP_IMAGE_TAG=" + OLD, self.invoke("deploy-release", SHA, ok=False).stderr)

    def test_local_images_validate_before_backup(self):
        directory = self.base / "images"
        directory.mkdir()
        target = "/var/lib/nanacocoa/product-images"
        env = self.app["environment"]
        url = "https://shop.example.test/product-images"
        env.update(PRODUCT_IMAGE_STORAGE_MODE="local", PRODUCT_IMAGE_LOCAL_DIR=target,
                   PRODUCT_IMAGE_PUBLIC_BASE_URL=url)
        app = dict(type="bind", source=str(directory), target=target)
        proxy = dict(type="bind", source=str(directory), target="/srv/product-images", read_only=True)
        self.app["volumes"].append(app)
        self.services["caddy"]["volumes"] = [proxy]
        for value in (url + "/", "http://shop.example.test/product-images", "https://other.example.test/product-images"):
            env["PRODUCT_IMAGE_PUBLIC_BASE_URL"] = value
            self.invoke("deploy-release", SHA, ok=False)
        env["PRODUCT_IMAGE_PUBLIC_BASE_URL"] = url
        for path in (self.root, self.root / "deploy", directory / "missing", self.base):
            app["source"] = proxy["source"] = str(path)
            self.invoke("deploy-release", SHA, ok=False)
        app["source"] = proxy["source"] = str(directory)
        proxy["read_only"] = False
        self.invoke("deploy-release", SHA, ok=False)
        self.assertNotIn("mysqldump", self.trace.read_text())
        proxy["read_only"] = True
        self.invoke("deploy-release", SHA)
        env.update(PRODUCT_IMAGE_STORAGE_MODE="s3", PRODUCT_IMAGE_PUBLIC_BASE_URL="https://cdn.example.test")
        self.invoke("deploy-release", SHA)

    def test_down_health_reports_previous_image(self):
        # Only the isolated CLI process skips the retry delays.
        (self.base / "sitecustomize.py").write_text("import time\ntime.sleep = lambda seconds: None\n")
        self.env.update(PYTHONPATH=str(self.base), HEALTH='{"status":"DOWN"}', RUNNING="yes")
        result = self.invoke("deploy-release", SHA, ok=False)
        self.assertIn("APP_IMAGE_TAG=" + OLD, result.stderr)
        self.assertIn("compose.lightsail.yml up", result.stderr)
        self.assertIn("상태 확인 실패", result.stderr)
        self.assertNotIn("https://", self.trace.read_text())

    def test_failed_dump_preserves_files_and_stops_deploy(self):
        self.env["DUMP"] = "1"
        self.invoke("deploy-release", SHA, ok=False)
        self.assertNotIn(" up ", self.trace.read_text())
        self.assertFalse(list(self.directory.glob("*.sql")))
        self.assertFalse(list(self.directory.glob(".snapshot-*")))

    def test_invalid_inputs_stop_before_backup(self):
        for candidate in ("latest", OLD):
            self.invoke("deploy-release", candidate, ok=False)
        for key, value in [("SPRING_PROFILES_ACTIVE", "mysql,test"),
                           ("POLICY_SIGNUP_ENABLED", "true")]:
            old = self.app["environment"][key]
            self.app["environment"][key] = value
            self.invoke("deploy-release", SHA, ok=False)
            self.app["environment"][key] = old
        self.env["REVISION"] = OLD
        self.invoke("deploy-release", SHA, ok=False)
        self.env["REVISION"] = SHA
        (self.base / "return-policy.yml").unlink()
        self.invoke("deploy-release", SHA, ok=False)
        self.assertNotIn("mysqldump", self.trace.read_text())

    @unittest.skipUnless(shutil.which("docker") and subprocess.run(
        ["docker", "compose", "version"], capture_output=True).returncode == 0, "Compose unavailable")
    def test_real_compose_merge_without_runtime(self):
        shutil.copy(ROOT / "deploy/templates/compose.template.yml", self.root / "compose.yaml")
        for name in ("tls-proxy", "return-policy", "shipping-carriers", "lightsail"):
            shutil.copy(ROOT / f"deploy/compose.{name}.yml", self.root / "deploy")
        cmd = ["docker", "compose", "--env-file", "/dev/null", "-f", "compose.yaml"]
        env = dict(PATH=os.environ["PATH"], HOME=os.environ["HOME"], DB_USERNAME="fixture",
                   DB_PASSWORD="fixture", REDIS_PASSWORD="fixture", MYSQL_ROOT_PASSWORD="fixture",
                   JWT_SECRET="fixture", SHIPPING_CARRIERS_FILE=str(self.base / "shipping-carriers.yml"),
                   RETURN_POLICY_FILE=str(self.base / "return-policy.yml"))

        def model(ok=True):
            result = subprocess.run(cmd + ["config", "--format", "json"], cwd=self.root,
                                    env=env, capture_output=True)
            self.assertEqual(result.returncode == 0, ok)
            if ok:
                return json.loads(result.stdout)

        base = model()
        self.assertEqual(base["services"]["app"]["environment"]["SHIPPING_FREESHIPPINGTHRESHOLDWON"], "")
        env.update(SHIPPING_FLATFEEWON="3000", SHIPPING_FREE_THRESHOLD_WON="100000")
        self.assertNotIn("SERVER_SERVLET_SESSION_COOKIE_SECURE", base["services"]["app"]["environment"])
        for name in ("shipping-carriers", "return-policy", "tls-proxy"):
            cmd.extend(["-f", f"deploy/compose.{name}.yml"])
        model(False)
        env["APP_DOMAIN"] = "shop.example.test"
        merged = model()
        self.assertEqual(merged["services"]["mysql"], base["services"]["mysql"])
        proxy = merged["services"]["caddy"]
        self.assertFalse(proxy["environment"]["ACME_OPTION"])
        self.assertTrue(proxy["read_only"])
        self.assertEqual(proxy["healthcheck"]["test"][1:4], ["wget", "-Y", "off"])
        self.assertEqual(proxy["cap_drop"], ["ALL"])
        self.assertEqual({p["target"] for p in proxy["ports"]}, {80, 443})
        app = merged["services"]["app"]
        self.assertEqual(app["environment"]["SERVER_SERVLET_SESSION_COOKIE_SECURE"], "true")
        self.assertEqual(app["environment"]["SERVER_FORWARD_HEADERS_STRATEGY"], "native")
        self.assertEqual(app["ports"], base["services"]["app"]["ports"])
        env["ACME_EMAIL"] = "ops@example.test"
        self.assertEqual(model()["services"]["caddy"]["environment"]["ACME_OPTION"], "email ops@example.test")

        cmd.extend(["-f", "deploy/compose.lightsail.yml"])
        model(False)
        env.update(PRODUCT_IMAGE_HOST_PATH=str(self.base), PRODUCT_IMAGE_STORAGE_MODE="local")
        subprocess.run(cmd + ["config", "--quiet"], cwd=self.root, env=env, check=True, capture_output=True)
        services = model()["services"]
        for name, limit in dict(app=1400, mysql=1024, redis=256, caddy=128).items():
            self.assertEqual(int(services[name]["mem_limit"]), limit * 1024**2)
        self.assertEqual(services["mysql"]["volumes"], base["services"]["mysql"]["volumes"])
        self.assertIn("--innodb-buffer-pool-size=512M", services["mysql"]["command"])
        self.assertIn("maxmemory-policy noeviction", services["redis"]["command"][-1])
        self.assertNotIn("fixture", services["redis"]["command"][-1])
        appenv = services["app"]["environment"]
        self.assertEqual(appenv["SHIPPING_FREESHIPPINGTHRESHOLDWON"], "100000")
        self.assertEqual(appenv["SHIPPING_FLATFEEWON"], "3000")
        self.assertIn("MaxRAMPercentage=65.0", appenv["JAVA_TOOL_OPTIONS"])
        self.assertEqual(appenv["PRODUCT_IMAGE_LOCAL_DIR"], "/var/lib/nanacocoa/product-images")
        for name, target in (("app", appenv["PRODUCT_IMAGE_LOCAL_DIR"]), ("caddy", "/srv/product-images")):
            mount, = [v for v in services[name]["volumes"] if v["target"] == target]
            self.assertEqual(mount["source"], str(self.base))
            self.assertEqual(mount.get("read_only", False), name == "caddy")
            self.assertFalse(mount["bind"].get("create_host_path", False))
        env["JAVA_TOOL_OPTIONS"] = "-Xmx700m"
        self.assertEqual(model()["services"]["app"]["environment"]["JAVA_TOOL_OPTIONS"], "-Xmx700m")


if __name__ == "__main__":
    unittest.main()
