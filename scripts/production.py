"""Host-side operations. Never print Compose configuration or subprocess diagnostics."""
import datetime as dt
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
BASE = ["docker", "compose", "-f", "compose.yaml"]
STACK = BASE + ["-f", "deploy/compose.shipping-carriers.yml",
                "-f", "deploy/compose.return-policy.yml", "-f", "deploy/compose.tls-proxy.yml",
                "-f", "deploy/compose.lightsail.yml"]
SHA = r"[0-9a-f]{40}"


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def run(args, *, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE):
    return subprocess.run(args, cwd=ROOT, stdin=stdin, stdout=stdout,
                          stderr=subprocess.DEVNULL, check=True).stdout


def config(command):
    return json.loads(run(command + ["config", "--format", "json"]))["services"]


def db_command(db, action, **streams):
    # Credentials stay inside the existing MySQL container. Pass only the expected name.
    script = '''set -eu
[ "$MYSQL_DATABASE" = "$1" ]
export MYSQL_PWD="$MYSQL_PASSWORD"
''' + action
    return run(BASE + ["exec", "-T", "mysql", "sh", "-c", script, "mysql", db], **streams)


def fingerprint(stream):
    stream.seek(0)
    digest = hashlib.sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(block)
    stream.seek(0)
    return digest.hexdigest()


def backup(db, directory):
    stamp = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%dT%H%M%S%fZ")
    with tempfile.NamedTemporaryFile(dir=directory, prefix=".snapshot-") as out:
        db_command(db, 'exec mysqldump --single-transaction --quick --no-tablespaces '
                   '--set-gtid-purged=OFF --column-statistics=0 -u "$MYSQL_USER" "$1"', stdout=out)
        require(out.tell() > 0, "빈 DB 백업을 거부했습니다.")
        os.fsync(out.fileno())
        target = directory / f"{db}-{stamp}-{fingerprint(out)}.sql"
        os.link(out.name, target)  # Never overwrite a prior snapshot.
        fd = os.open(directory, os.O_DIRECTORY)
        try:
            os.fsync(fd)
        finally:
            os.close(fd)
    print(f"백업 완료 {target}", flush=True)


def restore(db, directory, args):
    require(len(args) == 3 and args[1:] == ["--confirm", db],
            "restore-db.sh FILE --confirm DB_NAME 확인값이 필요합니다.")
    path = Path(args[0])
    match = re.fullmatch(re.escape(db) + r"-\d{8}T\d{12}Z-([a-f0-9]{64})\.sql", path.name)
    require(match and not path.is_symlink() and path.is_file() and path.stat().st_size,
            "대상 DB와 일치하는 일반 백업 파일이 필요합니다.")
    with path.open("rb") as source:
        require(fingerprint(source) == match[1], "백업 체크섬 불일치")
        require(not run(BASE + ["ps", "--status", "running", "-q", "app"]).strip(),
                "복원 전 앱과 모든 쓰기 작업을 중지하세요.")
        backup(db, directory)
        db_command(db, 'exec mysql --binary-mode --one-database -u "$MYSQL_USER" "$1"',
                   stdin=source, stdout=subprocess.DEVNULL)
    print("복원 완료. 스키마와 데이터 검증 후 앱을 시작하세요.")


def validate(services):
    app = services["app"]
    env = app["environment"]
    profiles = {x.strip() for x in env["SPRING_PROFILES_ACTIVE"].split(",")}
    require(profiles == {"mysql", "prod"}, "운영 프로필 mysql,prod가 필요합니다.")
    proxy = services["caddy"]["environment"]
    domain = proxy["APP_DOMAIN"]
    label = r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
    require(len(domain) <= 253 and re.fullmatch(rf"({label}\.)+[a-z]{{2,63}}", domain),
            "APP_DOMAIN을 확인하세요.")
    require(re.fullmatch(r"(?:email [A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,})?",
                         proxy.get("ACME_OPTION") or ""), "ACME_EMAIL을 확인하세요.")
    require((ROOT / "deploy/Caddyfile").read_bytes() ==
            (ROOT / "deploy/templates/Caddyfile.template").read_bytes(), "TLS 설정을 확인하세요.")
    for name in ("shipping-carriers", "return-policy"):
        source = next((v["source"] for v in app["volumes"]
                       if v["target"] == f"/run/nanacocoa/{name}.yml"), None)
        require(source and Path(source).is_file() and Path(source).stat().st_size
                and ROOT not in Path(source).resolve().parents, "외부 배송·반품 파일을 확인하세요.")
    if env.get("PRODUCT_IMAGE_STORAGE_MODE", "").lower() == "local":
        require(env.get("PRODUCT_IMAGE_PUBLIC_BASE_URL") == f"https://{domain}/product-images",
                "로컬 이미지 공개 URL을 확인하세요.")
        target = "/var/lib/nanacocoa/product-images"
        require(env.get("PRODUCT_IMAGE_LOCAL_DIR") == target, "앱 이미지 경로를 확인하세요.")
        mounts = []
        for service, path, readonly in ((app, target, False), (services["caddy"], "/srv/product-images", True)):
            mount = next((v for v in service["volumes"] if v["target"] == path), None)
            require(mount and mount["type"] == "bind" and mount.get("read_only", False) == readonly,
                    "상품 이미지 마운트 권한을 확인하세요.")
            source = Path(mount["source"])
            require(source.is_absolute() and not source.is_symlink() and source.is_dir(),
                    "PRODUCT_IMAGE_HOST_PATH 실제 디렉터리가 필요합니다.")
            mounts.append(source.resolve())
        host = mounts[0]
        require(host == mounts[1] and not host.is_relative_to(ROOT) and not ROOT.is_relative_to(host),
                "저장소 외부의 동일한 이미지 전용 디렉터리가 필요합니다.")
    catalog = json.loads((ROOT / "src/main/resources/policies/catalog.json").read_bytes())
    if env["POLICY_SIGNUP_ENABLED"].lower() == "true":
        require(catalog["documents"], "가입 활성화에 필요한 정책 문서가 없습니다.")
    if env["NOTIFICATIONS_ENABLED"].lower() == "true":
        start = env["NOTIFICATIONS_STARTS_AT"]
        require(start.endswith("Z") and "T" in start, "알림 UTC 시작 시각이 필요합니다.")
        dt.datetime.fromisoformat(start[:-1])
    port = next(p["published"] for p in app["ports"]
                if p["host_ip"] == "127.0.0.1" and p["target"] == 8080)
    return domain, port


def health(origin):
    for attempt in range(12):
        try:
            data = run(["curl", "-q", "-fsS", "--noproxy", "*", "--max-time", "5",
                        origin + "/actuator/health"])
            if json.loads(data).get("status") == "UP":
                return
        except (subprocess.CalledProcessError, ValueError):
            pass
        if attempt < 11:
            time.sleep(5)
    raise SystemExit("상태 확인 실패 " + origin)


def deploy(args, directory):
    require(len(args) == 1 and re.fullmatch(SHA, args[0]), "deploy-release.sh <40자리 소문자 SHA>")
    candidate = args[0]
    require(run(["git", "rev-parse", "HEAD"]).decode().strip() == candidate
            and not run(["git", "status", "--porcelain"]), "깨끗한 후보 SHA checkout이 필요합니다.")
    os.environ["APP_IMAGE_TAG"] = candidate
    services = config(STACK)
    domain, port = validate(services)
    image = "nanacocoa-server:" + candidate
    require(services["app"]["image"] == image, "후보 이미지 불일치")
    revision = run(["docker", "image", "inspect", "--format",
                    '{{index .Config.Labels "org.opencontainers.image.revision"}}', image])
    require(revision.decode().strip() == candidate, "후보 이미지 revision 불일치")
    cid = run(BASE + ["ps", "-q", "app"]).decode().strip()
    previous = None
    if cid:
        current = run(["docker", "inspect", "--format", "{{.Config.Image}}", cid]).decode().strip()
        require(re.fullmatch("nanacocoa-server:" + SHA, current), "이전 앱 이미지 SHA를 먼저 고정하세요.")
        previous = current.split(":")[1]
    backup(database(services), directory)
    try:
        run(STACK + ["up", "-d", "--no-build", "--no-deps", "--wait", "--wait-timeout", "180",
                     "app", "caddy"], stdout=subprocess.DEVNULL)
        health("http://127.0.0.1:" + str(port))
        health("https://" + domain)
    except BaseException:
        tag = previous or "${PREVIOUS_SHA:?}"
        print("스키마 호환성 확인 후 이전 앱 복구 예시", file=sys.stderr)
        print("APP_IMAGE_TAG=" + tag + " " + " ".join(STACK) +
              " up -d --no-build --no-deps app", file=sys.stderr)
        raise
    print("배포 상태 UP", candidate)


def database(services):
    name = services["mysql"]["environment"]["MYSQL_DATABASE"]
    require(re.fullmatch("[A-Za-z][A-Za-z0-9_]{0,63}", name)
            and name.lower() not in {"mysql", "sys", "information_schema", "performance_schema"},
            "DB_NAME을 확인하세요.")
    return name


def main(operation, args):
    directory = Path(os.environ.get("BACKUP_DIR", ROOT.parent / "nanacocoa-backups")).resolve()
    require(directory != ROOT and ROOT not in directory.parents, "저장소 외부 백업 경로가 필요합니다.")
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    require(directory.stat().st_uid == os.getuid() and not directory.stat().st_mode & 0o077,
            "본인 소유의 700 백업 디렉터리가 필요합니다.")
    with (directory / ".operations.lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        if operation == "deploy-release":
            deploy(args, directory)
        elif operation == "restore-db":
            restore(database(config(BASE)), directory, args)
        else:
            require(operation == "backup-db" and not args, "backup-db.sh 인자를 확인하세요.")
            backup(database(config(BASE)), directory)


if __name__ == "__main__":
    try:
        main(sys.argv[1], sys.argv[2:])
    except (OSError, subprocess.SubprocessError, ValueError, KeyError, TypeError, StopIteration):
        sys.exit("운영 작업 실패. Compose 설정, MySQL 기동·접속, 파일 권한과 이미지 상태를 확인하세요.")
