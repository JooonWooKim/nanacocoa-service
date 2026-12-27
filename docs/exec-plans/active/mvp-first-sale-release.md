# 쇼핑몰 MVP 첫 판매 인수

상태: 활성

| 항목 | 내용 |
| --- | --- |
| 기술 검증 후보 | 원격 `main` `6d993b118445f661040ae76edafa9711d23c794e` |
| 출시 범위 | 회원 바로 구매, 주문당 송장 1개, 전체 취소·반품·환불, 결제·출고·환불 사이트 알림 |
| 현재 구현 작업 | 승인용 정책 초안, 가입 후 주문서 복귀, 기본 배송비·무료배송 기준과 결제 금액 보존 |

## 목표

한 배포 후보의 품질 검사, 격리 리허설과 운영 증거를 사전점검에 제출한다. 운영 담당자가 승인한 제한된 실구매에서 승인·환불과 구매자 화면을 대조한 뒤 최초 공개 여부를 결정한다.

## 하지 않는 일

이메일·문자 알림, 부분 출고·환불, 자동 배송 수집은 후속 범위다.

## 현재 증거

- 2026-12-07 합성 브라우저 6개, 구매·환불 HTTP 6개, 사이트 알림 11건, 구매자 알림함과 주문 상세 연결을 통과했다. [종단 검증 절차](../../runbooks/commerce-e2e.md)
- 기술 검증 SHA를 원격 `main`에서 고정하고 임시 읽기용 사본에서 검사한다. 후보의 기본 정책 카탈로그에는 게시 문서가 0건이다. 정책 원문은 `classpath:policies/`에서만 읽으므로 운영 승인 문서를 포함해 출시 커밋을 확정하고 그 SHA로 증거를 다시 수집한다. [정책 운영 절차](../../runbooks/service-policy.md#승인-문서-배포) · [후보 Quality 실행](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/47714610330)

## 결정

운영 정책이 들어가기 전 원격 `main`은 기술 리허설 기준으로 사용한다. 롤백 리허설의 비교점은 후보 머지의 첫 번째 부모로 잡고, 운영 복원 대상은 배포 운영 담당자가 실제 이전 버전으로 확정한다.

## 작업 분해

- [x] 같은 SHA의 품질 증거와 기동·Flyway/JPA·백업 복원 리허설 결과를 수집한다.
- [x] 롤백 기술 리허설을 실행한다.
- [x] 판매자 정책 초안과 승인표를 작성한다. [승인용 초안](../../product-specs/mvp-seller-policy-draft.md)
- [x] 상품 바로 구매의 가입 경로와 배송비를 연결한다. 기존 주문 총액을 유지하며, 새 주문에는 실제 접수 당시의 배송비를 저장한다.
- [x] 양수 배송비의 브라우저 결제·환불, 기존 주문 이행, 전체 하네스를 확인한다.
- [ ] 판매자는 약관·개인정보·배송·반품·환불 원문 및 버전을 승인한다. 운영자는 서버 별칭, DB 이행·복원, 판매 예정 상품의 실재고와 송장 설정, 알림 활성화 시각을 확인한다. [정책](../../runbooks/service-policy.md) · [재고](../../runbooks/inventory.md) · [사이트 알림](../../runbooks/order-notifications.md)
- [ ] 결제 담당자는 승인된 운영 상품으로 제한 실구매를 진행하고 실제 결제·전체 환불, 주문 상세, 결제·출고·환불 알림을 대조한다. [결제](../../runbooks/payment-environment.md) · [출고](../../runbooks/shipping.md) · [반품](../../runbooks/returns.md)
- [ ] 같은 후보의 증거로 사전점검을 실행하고 배포 승인과 롤백 준비를 확인한다. [사전점검 계약](../../product-specs/production-release-preflight-prd.md) · [롤백 리허설](../../product-specs/release-rollback-prd.md)

## 운영 인수 순서

1. 승인된 `TERMS`, `PRIVACY`, `SELLER_INFO`, `SHIPPING_RETURN`, `EMAIL_RECEIVE` 문서를 패키징한다. 현재 게시 버전, 승인·적용 시각, 배송비·반품 조건을 대조하고 출시 커밋의 `QUALITY`와 `REHEARSAL`을 갱신한다.
2. 판매 공개 전 승인된 운영 접근 범위에서 건강 상태와 Flyway 이력, 복원 지점, 승인 상품의 실재고와 판매 상태를 대조한다. 정책 게시와 인스턴스 버전을 확인한 뒤 해당 범위에서 가입을 열고, 주문 알림의 `notifications.enabled` 및 `notifications.starts-at`이 앱 프로세스에 전달됐는지 확인한다. 알림 기준 시각은 실구매 시작 전에 확정한다. 승인된 택배사 파일을 앱 인스턴스에 적용하고 배송 관리의 택배사 목록을 확인한다. [택배사 배포 절차](../../runbooks/shipping.md#첫-판매-compose-설정) 배송·반품 원문과 대조한 승인 처리 정책도 같은 버전으로 적용한다. [환불 정책 배포 절차](../../runbooks/returns.md#첫-판매-compose-설정)
3. `--expected-order-intake true --expected-payment-configured true`로 공개 경로 점검을 실행해 신규 주문 접수와 결제 설정을 확인한다. 접수 중지나 결제 비활성 리허설에서는 해당 옵션에 `false`를 사용한다. 결제 담당자가 승인 범위의 상품과 금액으로 신규 구매자 주문 한 건을 승인한다. 앱 주문 상세와 PG 거래 원장에서 금액과 승인 상태를 대조한다. 운영자가 승인된 송장을 등록하고 구매자가 배송 상태와 배송 알림을 확인한다. 승인된 전체 환불을 처리한 뒤 PG 환불 금액, 주문 상세와 환불 알림을 대조한다. 성공 판정에는 사이트의 결제 완료·출고·환불 알림과 주문 상세 연결을 포함한다. [공개 경로 점검 실행 계약](../../product-specs/first-sale-public-path-check-prd.md#실행-계약)
4. 비식별 증거 ID와 담당 역할·확인 시각을 승인된 내부 기록에 연결한다. 운영 대상에 대한 여섯 항목을 사전점검에 제출하고, 배포 승인과 롤백 준비를 확인한 뒤 판매 공개 여부를 결정한다.

## 진행 상황
- 2026-12-27: PR #150 기준으로 [배송비 기준](../../runbooks/shipping.md#주문당-배송비)을 구현했다. 주문 시점 상품 합계로 판정하고 접수 이후 금액을 보존한다. 승인 문서 및 운영 설정 대조는 남아 있다.
- 2026-12-19: PR #149 기준 [Lightsail 단일 서버](../../runbooks/lightsail-4gb-deployment.md) 초기화, 2808 MiB 예산, local 이미지와 단계별 공개 절차를 브랜치에 추가했다. 실서버 초기화·TLS·백업 복원과 판매 승인은 별도다.
- 2026-12-18: main `cee8d85` 기반 [운영 배포 런북](../../runbooks/production-deployment.md), TLS 오버레이와 배포·백업·복원 명령을 브랜치에서 구현했다. 합성 검사와 격리 MySQL 복원은 운영 후보의 인수 증거와 분리한다.

- 2026-12-18: `db26ed9` 기반 미커밋 작업 트리에서 비회원 담기 후 가입 경로와 결제 SDK 로드 실패 처리를 보완했다. 주문서·배송지 기본 제출은 POST로 제한했다. 390px와 1280px에서 각각 9개 시나리오를 통과했다. 실결제 및 운영 증거는 포함하지 않는다.

- 2026-12-07: 원격 `main` SHA를 확인했다. 같은 SHA의 원격 Harness check와 MySQL 8.4 quality가 성공했다. 다운로드한 품질 요약은 `BASELINED`다.
- 2026-12-07: GitHub 저장소의 배포 환경과 배포 기록은 각각 0건이다. 운영 별칭과 내부 승인 기록 위치를 확인 중이다.
- 2026-12-07: 후보 사본에서 Java 테스트 299개와 격리 MySQL 8.4 테스트 88개를 실패·skip 없이 통과했다. Docker 공개 이미지 조회가 지연돼 첫 리허설 시도를 정리하고 임시 Docker 클라이언트 설정으로 다시 실행했다.
- 2026-12-07: 후보 격리 리허설 8단계가 통과했다. 실운영 대상 확인 전 임시 별칭 `production-pending`으로 실행한 공식 사전점검은 1/6 충족으로 `BLOCKED`다. 비식별 JSON은 `build/harness/mvp-first-sale/6d993b1/`에 모았다.
- 2026-12-07: 직전 `main` `85bd9c38f112ef711beaa0d1490ed79ed3bef86a`에서 후보로 데이터를 이행한 뒤, 사전 백업을 독립 DB에 복원해 직전 앱에서 합성 결제 완료 주문을 조회했다. 롤백 리허설 8단계를 통과했다. 운영 이전 이미지·복원 지점과 배포 승인은 확인 대기다.
- 2026-12-07: 이전 후보의 사전점검을 다시 실행해 1/6 결과를 확인했다. 판매자 확인이 필요한 정책·고정 배송비를 승인표에 두고, 같은 주문의 결제와 환불에서 접수 당시 금액을 사용하도록 구현했다.
- 2026-12-07: 로컬 `feature/111`에서 Java 302개, 격리 MySQL 8.4 89개, JavaScript 테스트 파일 17개를 통과했다. Chrome 390px와 1280px에서 각 7개 시나리오를 통과했고, 가입 후 주문서 복귀부터 85,000원 승인·전액 환불과 결제·출고·환불 알림까지 확인했다.
- 2026-12-07: 배송비 0원 모의 PG HTTP 회귀 6개와 사이트 알림 11건을 확인했다. 승인 거절, 승인·환불 확인 중 복구, 환불 재시도, 알림 중복 방지와 주문 소유권을 검증했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `./gradlew test` | PASS | 2026-12-27 342개. 기준 미만·동일·초과, 양방향 배송비 불일치, 유료·무료 주문 전체 환불과 오버플로 검증 |
| `node src/test/js/commerce-signup-browser.cjs` | PASS | 2026-12-27 390px·1280px 각각 9개. 123,000원 무료 표시, 85,000원·86,000원 결제, 이전 배송비 거절과 85,000원 전체 환불(모의 PG) |
| `./scripts/harness test-js` | PASS | 2026-12-27 배송비·동의 갱신 포함 150개 |
| `./scripts/harness test-python` | PASS | 2026-12-27 Compose 환경 매핑 포함 174개 |
| `sh -n scripts/bootstrap-lightsail.sh` | PASS | 2026-12-19 구문 검사. 실제 호스트 변경 없음 |
| `docker compose config --quiet` (운영 5개 파일) | PASS | 합성 입력, MySQL 8.4.10 격리 healthy, 버퍼 풀 512 MiB와 연결 50개 확인 |
| `caddy validate` 및 컨테이너 HTTP 조회 | PASS | 2.10.2에서 x.jpg 200, 숨김 파일 및 목록 404 |
| `docker build` | BLOCKED | 기본 빌드에서 Gradle 배포처 DNS 실패. 호스트 bootJar로 런타임 이미지 빌드와 Java 17 실행 확인 |
| `./gradlew test` | PASS | Java 335개, 실패·건너뜀 0개. 로컬 저장소 설정·게시·삭제·경로 검증 포함 |
| `./scripts/harness test-js` | PASS | 147개 |
| `./scripts/harness test-python` | PASS | 173개 |
| `java -jar` (격리 합성 환경) | PASS | 호스트 Java 17 local 모드와 컨테이너 MySQL·Redis 연결, health UP, 주문·결제 false, Redis 64 MiB noeviction. Docker VFS 공간 제약으로 4개 동시 컨테이너 인수는 보류 |
| `node src/test/js/commerce-signup-browser.cjs` | PASS | 2026-12-18 합성 정책·PG, 72자 한글 가입, 기본 배송지, 같은 주문 결제 재개와 알림 확인 |
| `python3 src/test/python/commerce_e2e_http.py` | PASS | 2026-12-18 기본 배송비 6개, 승인 거절·확인 중 복구·환불·재입고 |
| `./scripts/harness mysql-quality` | PASS | 2026-12-18 MySQL 8.4.10 격리 91개, 실패·누락·skip 없음 |
| `./scripts/harness check` | BASELINED | 기술 후보 사본에서 Java 299개, 이행, 문서, 평가 통과. 구조·보안 예외 유지 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4에서 이행·주문·재고·결제 88개 통과, 실패·skip 0개 |
| GitHub Quality `47714610330` | BASELINED | Harness check와 MySQL 8.4 성공, 품질 요약 후보 SHA·시도 일치 |
| `./scripts/harness release-rehearsal` | PASS | 후보 이미지, 기동, Flyway/JPA, 가입·결제 안전 기본값, 재시작, 백업 복원과 정리 포함 8단계 |
| `./scripts/harness release-rollback` | PASS | 직전 `main` 대비 후보 이행, 독립 DB에 이전 백업 복원, 이전 앱의 결제 완료 주문 조회 |
| `./scripts/harness release-preflight` | BLOCKED | 종료 코드 2. `REHEARSAL` 충족, `QUALITY` 기준선 승인과 운영 증거 대기 |
| `./gradlew test` 및 `node --test src/test/js/*.test.cjs` | PASS | 로컬 변경에서 Java 302개·JavaScript 17개 파일, 실패·skip 0개 |
| `./scripts/harness mysql-quality` | PASS | 변경 후 89개. V22의 이전 주문 총액 보존과 배송비가 바뀐 상태에서 저장된 주문의 재시도 금액 확인 |
| 양수 배송비 Chrome 종단 검증 | PASS | 390px·1280px 각 7개. 배송비 변경 후 다시 동의, 단일 주문·승인, 배송비 포함 85,000원 전액 환불 및 사이트 알림 |
| 배송비 기본값 HTTP와 알림 회귀 | PASS | 모의 PG 6개 시나리오와 중복 없는 알림 11건 |
| `./scripts/harness check` | BASELINED | 로컬 변경의 문서·이행·테스트·평가 통과, 기존 구조·보안 예외 유지 |

## 미해결 항목
- 도메인·서버·정책과 운영 자격 증명 승인 후 새 후보 SHA로 품질·리허설·HTTPS 공개 경로와 롤백을 검증한다.

| 점검 | 상태 | 근거 |
| --- | --- | --- |
| QUALITY | BLOCKED | 후보 품질 요약의 `BASELINED` 승인 기록 확인 대기 |
| POLICY | BLOCKED | 판매자 승인 원문과 승인 기록 확인 대기 |
| TARGET | BLOCKED | 승인된 운영 대상과 실재고·설정 인수 기록 확인 대기 |
| PAYMENT | BLOCKED | 제한 실구매 승인과 실제 결제·환불 대조 기록 확인 대기 |
| ROLLOUT | BLOCKED | 운영의 이전 이미지·복원 지점 및 배포 승인 확인 대기 |

## 위험과 롤백

실구매 결과가 불확실하면 주문과 결제사 상태부터 대조한다. 미확정 거래가 남으면 공개를 보류한다. 기술 리허설의 합성 DB 복원 결과는 이미 운영에서 발생한 거래를 복원할 근거로 사용하지 않는다. 운영 복원 지점과 트래픽 공개 후 거래 보존 절차는 배포 운영 담당자가 승인한다.

## 완료 조건

같은 후보와 운영 대상의 사전점검이 `REVIEWABLE`이고, 담당자가 운영 주문 상세와 알림, 거래 대조 결과를 승인한다. 공개 후 기동 상태와 구매 가능 여부를 다시 확인한다.
