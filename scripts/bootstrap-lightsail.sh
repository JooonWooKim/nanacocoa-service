#!/bin/sh
set -eu
operator=${SUDO_USER:-ubuntu}
images=/var/lib/nanacocoa/product-images
backup=/home/$operator/nanacocoa-backups
summary() {
    swapon --show
    docker --version
    docker compose version
    ufw status verbose
    stat -c '%n %u:%g %a' /etc/nanacocoa "$images" "$backup"
}
[ "$(id -u)" = 0 ] || { echo 'sudo로 실행하세요.' >&2; exit 1; }
case "$*" in
    --check) summary; exit 0 ;;
    "") ;;
    *) echo '사용법: sudo ./scripts/bootstrap-lightsail.sh [--check]' >&2; exit 2 ;;
esac
. /etc/os-release
case "$ID:$VERSION_ID" in
    ubuntu:24.04|ubuntu:22.04) ;;
    *) echo 'Ubuntu 24.04 또는 22.04가 필요합니다.' >&2; exit 1 ;;
esac
[ "$operator" != root ] && [ "$(getent passwd "$operator" | cut -d: -f6)" = "/home/$operator" ] ||
    { echo '일반 운영 계정의 홈 경로를 확인하세요.' >&2; exit 1; }
if getent group 10001 >/dev/null && [ "$(getent group 10001 | cut -d: -f1)" != nanacocoa ]; then
    echo '기존 GID 10001 충돌을 확인하세요.' >&2
    exit 1
fi
tmp=$(mktemp -d)
trap 'rm -f "$tmp/key" "$tmp/config"; rmdir "$tmp"' EXIT
# 새 파일만 생성한다. 기존 설정의 내용은 출력하지 않는다.
preserve() {
    cat >"$tmp/config"
    if [ -e "$1" ] || [ -L "$1" ]; then
        cmp -s "$tmp/config" "$1" || echo "경고: 기존 설정 보존 $1" >&2
    else
        install -m 644 "$tmp/config" "$1"
    fi
}
directory() {
    if [ -e "$1" ] || [ -L "$1" ]; then
        [ ! -L "$1" ] && [ -d "$1" ] || { echo "경로 충돌 $1" >&2; exit 1; }
        [ "$(stat -c '%u:%g:%a' "$1")" = "$2:$3:$4" ] || echo "경고: 기존 권한 보존 $1" >&2
    else
        install -d -o "$2" -g "$3" -m "$4" "$1"
    fi
}
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y ca-certificates curl openssl python3 ufw unattended-upgrades
if ! command -v docker >/dev/null || ! docker compose version >/dev/null 2>&1; then
    mkdir -p /etc/apt/keyrings
    curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o "$tmp/key"
    preserve /etc/apt/keyrings/docker.asc <"$tmp/key"
    preserve /etc/apt/sources.list.d/docker.list <<REPO
deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $VERSION_CODENAME stable
REPO
    apt-get update
    apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
fi
mkdir -p /etc/docker
python3 -I "$(dirname "$0")/lightsail_daemon.py"
systemctl enable --now docker
# 기존 워크로드를 중단하지 않는다.
if [ -z "$(docker ps -aq)" ]; then systemctl restart docker; fi
getent group nanacocoa >/dev/null || groupadd -g 10001 nanacocoa
[ "$(getent group nanacocoa | cut -d: -f3)" = 10001 ] || exit 1
usermod -aG docker,nanacocoa "$operator"
directory /etc/nanacocoa 0 10001 750
directory "$images" 10001 10001 750
directory "$backup" "$(id -u "$operator")" "$(id -g "$operator")" 700

if [ ! -e /swapfile ] && [ ! -L /swapfile ]; then
    (umask 077; dd if=/dev/zero of=/swapfile bs=1M count=2048 oflag=excl status=none)
    chmod 600 /swapfile
    mkswap /swapfile >/dev/null
    swapon /swapfile
else
    echo '기존 /swapfile 보존. 활성화 및 크기를 확인하세요.'
fi
if grep -q '^/swapfile[[:space:]]' /proc/swaps && ! grep -Eq '^[[:space:]]*/swapfile[[:space:]]' /etc/fstab; then
    printf '\n/swapfile none swap sw 0 0\n' >>/etc/fstab
fi
sys=/etc/sysctl.d/99-nanacocoa.conf
preserve "$sys" <<'SYS'
vm.swappiness=10
vm.vfs_cache_pressure=50
vm.overcommit_memory=1
net.core.somaxconn=1024
SYS
if cmp -s "$tmp/config" "$sys"; then sysctl -p "$sys"; fi
preserve /etc/apt/apt.conf.d/20auto-upgrades <<'APT'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
APT
systemctl enable --now unattended-upgrades apt-daily.timer apt-daily-upgrade.timer
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw default deny incoming
ufw default allow outgoing
ufw --force enable
summary
echo '재로그인 후 그룹을 확인하세요. Lightsail 콘솔도 TCP 22(관리 IP), 80, 443만 허용하세요.'
