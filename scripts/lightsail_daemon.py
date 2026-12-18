"""Merge only missing Docker defaults. Never log daemon settings."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile


def merge(config):
    config.setdefault("live-restore", True)
    config.setdefault("log-driver", "json-file")
    if config["log-driver"] == "json-file":
        opts = config.setdefault("log-opts", {})
        opts.setdefault("max-size", "10m")
        opts.setdefault("max-file", "3")
        return config["live-restore"] is True and opts["max-size"] == "10m" and opts["max-file"] == "3"
    return False


def configure(path):
    if path.is_symlink():
        raise ValueError
    original = path.read_bytes() if path.exists() else b"{}"
    config = json.loads(original)
    if not merge(config):
        print("경고: 기존 Docker 로깅 또는 live-restore 설정을 보존했습니다.", file=sys.stderr)
    if json.loads(original) == config:
        return
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as tmp:
        staged = Path(tmp.name)
    try:
        staged.write_text(json.dumps(config, indent=2) + "\n")
        subprocess.run(["dockerd", "--validate", "--config-file", str(staged)],
                       capture_output=True, check=True)
        if path.exists():
            info = path.stat()
            os.chown(staged, info.st_uid, info.st_gid)
            staged.chmod(info.st_mode & 0o777)
            backup = path.with_suffix(".json.before-nanacocoa")
            if not backup.exists():
                os.link(path, backup)
        os.replace(staged, path)
        print("Docker 설정 반영 후 기존 서버는 점검 시간에 Docker를 재시작하세요.")
    finally:
        staged.unlink(missing_ok=True)


if __name__ == "__main__":
    try:
        configure(Path("/etc/docker/daemon.json"))
    except (ValueError, AttributeError, TypeError, OSError, subprocess.SubprocessError):
        sys.exit("Docker 설정 검증 실패. 기존 파일과 권한을 확인하세요.")
