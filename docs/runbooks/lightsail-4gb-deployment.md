# Lightsail 4GB 단일 서버 배포

서울(ap-northeast-2)의 Ubuntu 24.04 LTS, 2 vCPU, RAM 4GB, SSD 80GB 한 대를 기준으로 한다. 초기화는 Ubuntu 22.04도 지원한다. 서버 장애 시 전체 서비스가 중단된다. [배포와 복구](production-deployment.md)의 후보 검증과 [출시 사전점검](../product-specs/production-release-preflight-prd.md)을 함께 적용한다.

## 사용자가 준비하고 승인할 항목

- [ ] 서버와 고정 IPv4, SSH 키와 관리 IP, 도메인 구매·A 레코드, IPv6 서비스 시 AAAA 레코드와 방화벽, 선택 ACME 연락 이메일
- [ ] 사업자 표시 정보와 문의처, 약관·개인정보·동의 문서, 배송비·배송·반품·환불 원문과 택배사 목록
- [ ] Toss 운영 상점 계약과 같은 상점의 라이브 키 쌍, 시험 상품·결제·환불 승인자, 가입·접수·알림 전환 시각
- [ ] 서버 밖 암호화 백업 위치, 키 관리자·보존 기간·복구 목표와 점검 시간

## 첫 설치

1. 고정 IP를 연결한다. Lightsail IPv4·IPv6 방화벽에서 TCP 22는 관리 IP로 제한하고 80·443만 웹에 공개한다. SSH가 표준 22인지 확인하고 복구용 콘솔 접근을 확보한다. Docker 공개 포트는 UFW를 우회할 수 있다. DB·Redis·8080을 열지 않는다.
2. Git을 설치한 일반 운영 계정의 홈에서 승인한 40자리 소문자 SHA를 지정한다. 아래 명령은 신규 호스트 기준이다.

```sh
cd "$HOME"
git clone https://github.com/JooonWooKim/nanacocoa-service.git
cd nanacocoa-service
git checkout --detach "${CANDIDATE_SHA:?}"
sudo ./scripts/bootstrap-lightsail.sh
```

3. 재로그인하고 저장소로 돌아온다. `id`로 docker와 nanacocoa 그룹을 확인한다. Docker 접근은 root 권한에 준한다. GID 10001은 앱·Caddy·운영자의 공유 읽기 전용 그룹으로 예약한다. `sudo ./scripts/bootstrap-lightsail.sh --check`로 요약을 확인한다. 기존 설정 충돌 경고는 직접 대조한다. 기존 컨테이너가 있으면 점검 시간에 Docker 재시작 후 로그 제한과 live-restore를 확인한다. 기존 UFW 규칙과 자동 업데이트 설정도 검토한다.
4. [배송](shipping.md) 및 [반품](returns.md) 승인 파일을 아래처럼 배치한다. 격리 검증에서만 deploy/templates의 shipping-carriers.example.yml과 return-policy.example.yml을 사용할 수 있다. 예시는 운영 승인을 대신하지 않는다. 운영 파일을 교체하기 전에 이전 버전을 백업한다.

```sh
sudo install -o root -g 10001 -m 640 "${CARRIERS_SOURCE:?}" /etc/nanacocoa/shipping-carriers.yml
sudo install -o root -g 10001 -m 640 "${RETURN_SOURCE:?}" /etc/nanacocoa/return-policy.yml
./scripts/setup-release-config.sh
test ! -e .env && (umask 077; cp deploy/lightsail.env.example .env)
./scripts/init-env.sh
```

5. 기존 .env와 DB의 비밀값을 유지한다. 신규 설치에서는 init-env가 빈 사용자명과 비밀값을 채운다. DB_NAME이 비면 nanacocoa다. 권한 600인 .env에서 APP_DOMAIN과 PRODUCT_IMAGE_PUBLIC_BASE_URL 두 곳의 도메인을 변경하고 선택 ACME_EMAIL을 넣는다. 공개 URL은 정확히 `https://<domain>/product-images`로 끝난다. SHIPPING_CARRIERS_FILE은 Compose 전용이다. 직접 Java 실행 시 이 변수를 전달하면 Spring이 택배사 코드로 해석한다. 환경을 셸에서 실행하거나 해석된 Compose 설정을 출력하지 않는다. DNS 전파와 외부에서 80·443 도달을 확인한다.
6. 재로그인 후 후보 SHA를 다시 지정한다. 빌드는 별도 신뢰한 환경에서 수행해 같은 태그·revision으로 전달해도 된다. 4GB 서버에서 빌드와 운영 부하를 겹치지 않는다. 아래 함수는 같은 셸에서 사용한다.

```sh
set -eu
test "$(git rev-parse HEAD)" = "${CANDIDATE_SHA:?}"
test -z "$(git status --porcelain)"
export APP_IMAGE_TAG="$CANDIDATE_SHA"
export BACKUP_DIR="$HOME/nanacocoa-backups"
stack() {
  docker compose -f compose.yaml -f deploy/compose.shipping-carriers.yml \
    -f deploy/compose.return-policy.yml -f deploy/compose.tls-proxy.yml \
    -f deploy/compose.lightsail.yml "$@"
}
stack config --quiet
docker build --label "org.opencontainers.image.revision=$CANDIDATE_SHA" -t "nanacocoa-server:$CANDIDATE_SHA" .
# 최초 설치에서만 실행한다.
stack up -d --wait mysql redis
./scripts/deploy-release.sh "$CANDIDATE_SHA"
stack ps
free -h
swapon --show
docker stats --no-stream
curl -fsS http://127.0.0.1:8080/actuator/health
curl -fsS "${PUBLIC_TARGET_ORIGIN:?}/actuator/health"
./scripts/harness smoke
```

PUBLIC_TARGET_ORIGIN은 운영 HTTPS 원점으로 미리 지정한다. 두 health가 UP이고 네 서비스가 healthy인지 확인한다. 배포 명령은 현재 DB를 백업한 후 app·caddy만 교체한다. 기존 서버의 DB·Redis 옵션 변경은 백업과 별도 점검 시간을 확보하고 결제 작업을 멈춘 후 진행한다. Redis 재시작 시 진행 중 락이 사라진다.

## 자원 예산

| 대상 | 상한·여유 | 확인할 설정 |
| --- | ---: | --- |
| app | 1400 MiB | 기본 힙 65%, G1, 메타스페이스 256 MiB, 코드 캐시 128 MiB. JAVA_TOOL_OPTIONS 재정의 시 전체 옵션을 대조 |
| MySQL | 1024 MiB | 버퍼 풀 512 MiB, 연결 50개, binlog 3일, performance_schema 비활성 |
| Redis | 256 MiB | 락 전용 64 MiB noeviction, 영속화 없음. 메모리 부족 시 새 쓰기 거부를 경보 |
| Caddy | 128 MiB | TLS와 정적 이미지 |
| OS·Docker·페이지 캐시 | 약 1288 MiB | 4096 MiB에서 컨테이너 합계 2808 MiB 차감 |
| 호스트 swap | 2 GiB | 일시적 압력 완화용. app은 스왑 사용 불가 |

## 단계별 공개와 긴급 중지

템플릿은 `SHIPPING_FLATFEEWON=3000`, `SHIPPING_FREE_THRESHOLD_WON=100000`으로 설정한다.
기존 .env는 자동 변경되지 않는다. [배송비 기준](shipping.md#주문당-배송비)과 승인 배송·반품 원문을 대조하고 재배포한다.

설정 변경 후 아래 표의 재배포는 `./scripts/deploy-release.sh "$CANDIDATE_SHA"`를 의미한다. 정책을 패키징할 때는 승인된 새 커밋으로 후보와 이미지 태그를 갱신하고 빌드부터 반복한다. 단순 restart는 환경 변경을 반영하지 않는다.

| 단계 | .env 변경 | 적용·확인 | 긴급 중지 |
| --- | --- | --- | --- |
| ① TLS 초기 공개 | POLICY_SIGNUP_ENABLED=false, CHECKOUT_ACCEPTING_NEW_ORDERS=false, TOSS_PAYMENTS_ENABLED=false, PAYMENT_RECONCILIATION_ENABLED=false, NOTIFICATIONS_ENABLED=false | 재배포 후 health, 아래 기대값 false/false/false | 위험하면 `stack stop caddy`로 공개 중지 |
| ② 가입·주문 접수 승인 | [정책](service-policy.md) 카탈로그 패키징 후 POLICY_SIGNUP_ENABLED=true, CHECKOUT_ACCEPTING_NEW_ORDERS=true, 배송비 확정. [알림](order-notifications.md) 사용 시 NOTIFICATIONS_ENABLED=true와 NOTIFICATIONS_STARTS_AT에 UTC Z 시각 지정 | 재배포 후 true/true/false. 결제 전 주문이 생길 수 있어 제한 인수 중에만 연다 | 가입·접수 false 후 앱 재생성 |
| ③ 결제 승인 | [Toss](payment-environment.md) TOSS_PAYMENTS_CLIENT_KEY와 TOSS_PAYMENTS_SECRET_KEY에 각각 `live_ck_`, `live_sk_` 접두 키 입력. TOSS_PAYMENTS_BASE_URL=https://api.tosspayments.com, TOSS_PAYMENTS_ENABLED=true, 자동 복구 승인 시 PAYMENT_RECONCILIATION_ENABLED=true | 재배포 후 true/true/true 및 실제 시험 승인·환불 대사 | 접수·결제·자동 복구 false 후 앱 재생성, 진행 결제 대사 |

긴급 앱 재생성은 현재 실행 SHA를 APP_IMAGE_TAG에 고정하고 `stack up -d --no-build --no-deps --force-recreate --wait app`을 실행한다. health와 접수 중지를 확인한다. 알림 중지 시 NOTIFICATIONS_ENABLED=false로 바꾸고 재개 시 기존 시작 시각을 유지한다.

승인된 공개 시험 상품과 정책 revision(빈 카탈로그 0)이 준비되면 다음을 실행한다. 상품이 없으면 경로 인수를 보류한다. ②에서는 앞의 두 값을 true로, ③에서는 마지막도 `--expected-payment-configured true`로 바꾼다.

```sh
./scripts/harness public-path-check --base-url "$PUBLIC_TARGET_ORIGIN" \
  --product-id "$APPROVED_PRODUCT_ID" --expected-availability ON_SALE \
  --expected-policy-revision "$APPROVED_POLICY_REVISION" --expected-signup-ready false \
  --expected-order-intake false --expected-payment-configured false
```

## 이미지와 S3 이전

기본 local은 호스트 /var/lib/nanacocoa/product-images(10001:10001, 750)에 저장하고 Caddy가 읽기 전용으로 제공한다. 일반 Linux 파일시스템의 하드 링크를 사용한다. 전용 경로에 다른 파일이나 심볼릭 링크를 두지 않는다. 업로드 후 /product-images/products/연도/월/파일 경로로 조회하고 장기 캐시와 nosniff를 확인한다. 문의 사진은 DB에 남는다.

다중 서버, CDN, 외부 복제 또는 80GB 디스크 용량 압력이 예상되면 다음 순서로 이전한다.

1. 이미지 변경을 멈추고 DB와 파일을 함께 백업한다. ap-northeast-2 버킷과 공개 읽기용 CDN 원점을 준비한다. 앱 IAM 사용자는 products/ 아래 PutObject·DeleteObject만 허용하고 동기화용 ListBucket·읽기 권한은 별도 작업자에게 제한한다.
2. AWS CLI의 별도 운영 프로필로 `aws s3 sync /var/lib/nanacocoa/product-images/products/ "s3://${BUCKET:?}/products/"`를 실행한다. 키·개수·체크섬과 샘플 URL을 대조한다.
3. .env(600)에 AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_REGION=ap-northeast-2, PRODUCT_IMAGE_BUCKET, PRODUCT_IMAGE_PUBLIC_BASE_URL(CDN 원점), PRODUCT_IMAGE_STORAGE_MODE=s3를 지정하고 재배포한다. 기존 DB의 절대 URL을 위해 PRODUCT_IMAGE_HOST_PATH와 로컬 파일·Caddy 라우트를 유지한다. URL 이관과 이전 경로 검증 전에는 삭제하지 않는다.

## 보관·복원과 장애 점검

- 매일 `BACKUP_DIR="$HOME/nanacocoa-backups" ./scripts/backup-db.sh`를 실행한다. 이미지 변경을 멈춘 일관된 시점에 이미지 디렉터리, .env, /etc/nanacocoa, Caddy 인증서와 설정도 별도 암호화해 서버 밖으로 보관한다. Lightsail 자동 스냅샷과 업데이트 전 스냅샷을 준비하고 정기적으로 격리 복원을 검증한다.
- [복원 절차](production-deployment.md#롤백과-db-복원)에 따라 승인 후 쓰기와 앱을 멈추고 `./scripts/restore-db.sh "$APPROVED_BACKUP" --confirm "${DB_NAME:?}"`을 실행한다. 셸 DB_NAME에는 실제 DB명을 지정한다. 동일 시점 이미지·설정·소유권과 결제 상태를 대조하고 재배포한다.
- 매일 `df -h`, `free -h`, `swapon --show`, `docker stats --no-stream`으로 SSD 80% 도달, 메모리 압력·지속 스왑을 경보한다. 백업과 빌드 공간까지 계산한다. 주간 자동 보안 업데이트 결과와 재부팅 필요 여부를 검토한다.
- 장애 시 `journalctl -k`의 OOM, 컨테이너 재시작 횟수, `stack logs --tail 100 caddy mysql`의 인증서·DNS·DB 기동 오류를 제한된 터미널에서 확인한다. 민감한 로그를 공유하지 않는다. 앱 롤백은 이전 SHA와 스키마 호환성을 먼저 확인한다.
