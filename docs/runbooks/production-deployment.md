# 단일 서버 HTTPS 배포와 DB 복구

[Lightsail 4GB 초기화와 단계별 공개](lightsail-4gb-deployment.md)를 먼저 확인한다. 이 절차는 Linux 호스트 한 대의 Compose 프로젝트를 대상으로 한다. app 교체 중 짧은 중단이 생길 수 있다. 배포 성공은 판매 승인과 별도로 기록한다.

## 사용자 입력·승인이 필요한 항목

- [ ] 운영 서버, 접근 권한, 점검 시간, 배포·중단·복구 승인자, 허용 중단 시간과 데이터 손실 범위
- [ ] 소유 도메인과 DNS 변경 권한, 선택 ACME 연락처, 방화벽과 공개 시점
- [ ] DB·Redis·JWT 비밀값, 이미지 저장소와 접근 역할, 결제 상점·라이브 키·복구 운영 여부
- [ ] 사업자 정보와 문의처, 이용약관·개인정보·가입 동의 원문 및 게시 버전, 배송비·택배사·반품·환불 조건
- [ ] 알림 시작 UTC 시각, 가입·주문 접수 전환 시점, 승인된 시험 상품과 실제 결제·환불 인수
- [ ] 암호화 백업 위치, 접근자·보존 기간, 별도 서버 복제와 복원 검증 주기

## 서버와 입력 준비

1. Git, Python 3.10 이상, curl, Docker Engine과 Compose v2(검증 버전 2.40.3), 시간 동기화, 백업 여유 공간을 준비한다. Docker 접근은 신뢰한 운영 계정으로 제한한다. 운영 프로젝트 이름과 기존 mysql-data 볼륨 연결을 확인한다. 다른 프로젝트나 테스트 DB를 재사용하지 않는다.
2. A와 사용하는 경우 AAAA를 서버로 연결한다. TCP 80/443만 웹에 공개하고 관리 포트는 제한한다. DNS 조회와 ACME 발급용 외부 HTTPS를 허용한다. 앱은 127.0.0.1에만 바인딩하며 MySQL 디버그 오버레이를 사용하지 않는다. 전달 헤더를 신뢰하므로 로컬 포트와 Compose 네트워크 접근도 제한한다.
3. 후보 전용 깨끗한 checkout에서 `./scripts/setup-release-config.sh`를 실행한다. 기존 생성 파일이 다르면 중단되므로 차이를 검토하고 새 checkout에 생성한다. `deploy/Caddyfile`은 템플릿과 동일해야 한다. Caddy가 HTTP를 HTTPS로 전환하고 인증서를 자동 관리한다. caddy-data의 개인 키와 caddy-config를 보호하고 지속 보관한다.
4. `.env.example`을 참고해 서버의 비공개 `.env`(600)나 프로세스 환경으로 아래 값을 제공한다. 셸 환경이 파일보다 우선한다. 설정을 셸에서 직접 실행하거나 Compose 전체 구성, 환경, 비밀값을 기록하지 않는다.

| 입력 | 확인할 내용 |
| --- | --- |
| APP_DOMAIN, ACME_EMAIL | 스킴·경로 없는 소문자 호스트명, 선택 이메일. DNS를 서버로 직접 연결한다. |
| SPRING_PROFILES_ACTIVE, APP_PORT | mysql,prod와 loopback 포트(기본 8080). TLS 오버레이만 native 전달 헤더와 Secure 세션 쿠키를 적용한다. |
| DB_NAME, DB_USERNAME, DB_PASSWORD, MYSQL_ROOT_PASSWORD, REDIS_PASSWORD, JWT_SECRET | 기존 컨테이너와 동일한 DB 이름 및 계정. 앱 DB에 한정된 사용자와 무작위 비밀값을 사용한다. |
| SHIPPING_CARRIERS_FILE, RETURN_POLICY_FILE | 저장소 외부의 승인된 YAML 절대 경로. UID 10001 읽기 권한과 내용 검토가 필요하다. [배송](shipping.md)과 [반품](returns.md) 절차를 따른다. |
| POLICY_SIGNUP_ENABLED, CHECKOUT_ACCEPTING_NEW_ORDERS | 공개 승인 전 두 스위치를 명시적으로 false로 설정한다. 배송비와 [정책](service-policy.md) revision을 검토한다. 승인 문서와 이력은 src/main/resources/policies/catalog.json에 포함해 후보를 다시 만든다. |
| SHIPPING_FLATFEEWON, SHIPPING_FREE_THRESHOLD_WON | [배송비 기준](shipping.md#주문당-배송비)은 각각 3000, 100000이다. 기준이 비면 항상 기본 요금을 적용한다. 정책 검사는 기본값을 비교하고 무료 기준은 승인 배송·반품 원문과 별도로 대조한다. |
| NOTIFICATIONS_ENABLED, NOTIFICATIONS_STARTS_AT | [알림](order-notifications.md)을 켤 때 승인된 UTC 시각을 Z 형식으로 넣는다. 재개 시 기존 값을 유지한다. |
| TOSS_PAYMENTS_ENABLED, TOSS_PAYMENTS_BASE_URL, TOSS_PAYMENTS_CLIENT_KEY, TOSS_PAYMENTS_SECRET_KEY, PAYMENT_RECONCILIATION_ENABLED | [결제](payment-environment.md) 운영 조건과 상점 일치를 확인한다. 승인 전 결제와 자동 복구는 끈다. |
| PRODUCT_IMAGE_STORAGE_MODE=local | PRODUCT_IMAGE_HOST_PATH는 저장소 밖 실제 전용 디렉터리다. PRODUCT_IMAGE_PUBLIC_BASE_URL은 https://도메인/product-images, 앱 내부 경로는 /var/lib/nanacocoa/product-images로 고정한다. |
| PRODUCT_IMAGE_STORAGE_MODE=s3 | PRODUCT_IMAGE_BUCKET, PRODUCT_IMAGE_PUBLIC_BASE_URL, AWS_REGION 및 최소 권한 자격 증명을 확인한다. 기존 URL을 위해 호스트 경로와 Caddy 마운트도 유지한다. |
| BACKUP_DIR | 호스트 셸에 export한다. 기본은 checkout 상위의 nanacocoa-backups다. 저장소 밖 본인 소유 700 디렉터리를 모든 작업에서 동일하게 사용한다. |

## 배포 전 확인

- [ ] 승인 후보의 소문자 40자리 SHA와 이전 운영 SHA, 이미지 ID·출처, 설정 버전을 대조한다. 같은 태그를 다시 붙이지 않는다. 기존 앱이 latest이면 먼저 운영 이미지 식별과 SHA 고정을 완료한다.
- [ ] 같은 후보의 원격 품질·MySQL 검사, 기준선 승인, 격리 리허설과 복원 결과를 보관한다. [사전점검](../product-specs/production-release-preflight-prd.md)에 따라 `./scripts/harness release-preflight --input "$EVIDENCE_FILE"`을 실행한다. 누락된 운영 증거는 공개 전에 보완한다.
- [ ] 정책·택배사·반품 파일 내용, 알림 시각, 이전 앱과 [Flyway](database-migrations.md) 호환성, 결제·주문 처리 중지 계획을 확인한다. 자동 검사는 문서의 법적 승인과 외부 키 유효성을 보증하지 않는다.
- [ ] MySQL과 Redis가 정상이며 복구 가능한 별도 백업이 있는지 확인한다. 최초 설치에만 `docker compose -f compose.yaml -f deploy/compose.shipping-carriers.yml -f deploy/compose.return-policy.yml -f deploy/compose.tls-proxy.yml -f deploy/compose.lightsail.yml up -d --wait mysql redis`로 준비한다. 빈 DB 백업은 실제 데이터 복원 증거가 될 수 없다.

## 배포

신뢰한 빌드에서 아래처럼 이미지를 만들고 배포 호스트에 동일한 태그와 revision으로 전달한다. 호스트의 HEAD도 동일해야 한다. APP_IMAGE_TAG는 배포 프로세스가 지정한다.

```sh
set -eu
test "$(git rev-parse HEAD)" = "$CANDIDATE_SHA"
test -z "$(git status --porcelain)"
./scripts/setup-release-config.sh
docker build --label "org.opencontainers.image.revision=$CANDIDATE_SHA" \
  -t "nanacocoa-server:$CANDIDATE_SHA" .
./scripts/deploy-release.sh "$CANDIDATE_SHA"
```

배포는 기본·배송·반품·TLS·Lightsail 다섯 Compose 파일을 합쳐 설정과 이미지 revision을 검증하고 현재 DB를 백업한다. MySQL과 Redis를 재생성하지 않고 app과 caddy를 기동한다. 컨테이너 준비 후 loopback과 공개 HTTPS의 /actuator/health가 모두 UP이어야 성공한다. 서버에서 자기 도메인으로 접근 가능해야 한다. 기존 앱이 없으면 첫 배포 실패 시 사용할 이전 이미지가 없을 수 있다.

## 배포 후 확인

- [ ] `./scripts/harness smoke`와 외부 네트워크의 HTTPS health 확인을 모두 수행한다. HTTP 리디렉션, 인증서 체인과 갱신, 로그인 세션의 Secure, 로그아웃, CSRF를 확인한다.
- [ ] 접근 제한된 환경에서 앱·프록시 로그의 기동, Flyway, 정책 적재, ACME 오류만 확인한다. 키·쿠키·고객 정보·원본 로그를 증거에 붙이지 않는다.
- [ ] 승인된 판매 상태에서 아래 [공개 경로 검사](../product-specs/first-sale-public-path-check-prd.md)를 실행한다. 주문 중지·결제 비활성 단계에서는 예상값을 실제 승인 상태에 맞춘다. 구매·배송·취소·환불과 알림은 별도 인수한다.

```sh
./scripts/harness public-path-check --base-url "$PUBLIC_TARGET_ORIGIN" \
  --product-id "$APPROVED_PRODUCT_ID" --expected-availability ON_SALE \
  --expected-policy-revision "$APPROVED_POLICY_REVISION" --expected-signup-ready true \
  --expected-order-intake true --expected-payment-configured true
```

## 롤백과 DB 복원

1. 신규 주문과 쓰기를 차단하고 결제사 상태를 대조한다. 실패한 배포의 자동 복원은 없다. 이전 이미지·설정과 현재 스키마가 호환되면 아래 명령으로 앱을 복구한다. 프록시 설정 문제는 이전 템플릿과 동일한 승인 구성을 복구하고 Caddy도 다시 기동한다. 두 health와 공개 경로 검사를 반복한다.
2. DB 복원이 필요하면 별도 승인을 받고 먼저 격리 DB에서 검증한다. `./scripts/backup-db.sh`는 일관된 InnoDB 스냅샷을 생성한다. DDL과 다른 배포를 동시에 실행하지 않는다. 600 SQL은 평문이므로 암호화 저장·전송하고 파일명과 체크섬을 유지한다. 체크섬은 출처를 증명하지 않으므로 신뢰한 백업만 사용한다.
3. 앱과 외부 쓰기를 중지하고 실제 DB 이름과 복원 시점을 재확인한다. 복원은 직전 백업에 성공한 뒤 기존 테이블을 덮어쓴다. 덤프에 없는 테이블은 남을 수 있고 중간 실패가 자동으로 되돌아가지 않는다. 실패하면 쓰기를 계속 차단하고 직전 백업과 스키마를 대조한다. 누락된 주문·결제·환불을 대사한 뒤 서비스를 재개한다. 기존 백업과 볼륨은 유지한다.

```sh
# 앱 롤백
APP_IMAGE_TAG="${PREVIOUS_SHA:?}" docker compose -f compose.yaml \
  -f deploy/compose.shipping-carriers.yml -f deploy/compose.return-policy.yml \
  -f deploy/compose.tls-proxy.yml -f deploy/compose.lightsail.yml up -d --no-build --no-deps app
```

```sh
# 별도 승인된 DB 복원에만 사용
docker compose -f compose.yaml stop app
./scripts/restore-db.sh "$APPROVED_BACKUP" --confirm "${DB_NAME:?}"
```
