# CI 계약

상태: 공통 설정과 GitHub 품질 workflow 로컬 구현 · 원격 실행 확인 대기

저장소 루트에서 Quality의 네 잡을 각각 재현할 수 있습니다.

```sh
./scripts/setup-release-config.sh
./scripts/harness check
./scripts/harness mysql-quality
./scripts/harness test-js
./scripts/harness test-python
```

`check`는 아키텍처, 보안, 마이그레이션, 문서, 하네스 자체 검사, 엔트로피 진단,
기준선 래칫 테스트, 위험 평가, 선택적 읽기 전용 smoke 검사,
`git diff --check`를 실행합니다. 로그와 기계 판독 상태는 `build/harness`에
저장합니다.

## JavaScript와 Python 단위 테스트

`main` 대상 PR과 `main` push에서 다음 잡이 Harness check 및 MySQL 8.4 quality와 병렬로 실행됩니다.
각 잡은 Ubuntu 24.04에서 10분 제한으로 실행하며 테스트 명령의 실패가 그대로 잡 실패가 됩니다.

| 잡 이름 | 런타임 | 실행 명령 |
| --- | --- | --- |
| JavaScript 단위 테스트 | Node.js 24.22.3 | `node --test src/test/js/*.test.cjs` |
| Python 단위 테스트 | Python 3.12.14 | `python3 -B -m unittest discover -s src/test/python` |

액션은 커밋 SHA로 고정하고 checkout 자격 증명을 유지하지 않습니다. 별도 패키지 설치나 운영 설정은 필요하지 않습니다. 일부 Python 테스트는 HEAD를 조회하므로 Git checkout이 필요하며 기본 깊이 1로 충분합니다.
두 모음은 `check`에 묶지 않습니다. Node.js 없는 환경에서 하네스를 계속 실행할 수 있고 각 모음의 실패를 독립적으로 확인할 수 있습니다.
하네스 자체 검사는 일부 Python 테스트와 workflow 설정을 확인합니다. 전체 Python 모음은 별도 잡에서 확인하세요.

## 호스팅 실행기 요구사항

- Java 17
- Python 3
- 실행 가능한 Gradle wrapper
- POSIX shell과 표준 Unix 텍스트 도구
- 운영 비밀값 없음
- runner의 일반 정책 아래 의존성 해석에만 사용하는 네트워크
- 전체 Gradle 테스트에 적절한 timeout
- 대체된 이전 실행 취소
- wrapper·build 입력을 key로 사용하는 Gradle 의존성 cache
- 실패 시 하네스 게이트 상태, JUnit 집계, 실패 테스트 식별자 업로드
- 하네스 계약 주변에 `continue-on-error` 사용 금지

`.github/workflows/quality.yml`은 `main` 대상 일반 PR과 `main` push에서
읽기 권한으로 공통 설정과 기존 하네스를 실행합니다. 동일 PR·브랜치의 이전
실행은 취소합니다. 실패 요약은 원문 로그·테스트 출력과 분리해 7일간 보관합니다.
PR 설명 자동화는 별도 workflow에서 실행합니다. NC-CI-001의 원격 실행 확인과
브랜치 보호 설정은 별도입니다.

NC-TEST-001은 feature/30에서 해소해 제품 실패 기준선이 비어 있습니다. NC-ARCH-001 해소 후 `architecture`는 예외 없이 PASS입니다.
기존 보안 예외 NC-DATA-001이 유지되면 전체 `check`는
BASELINED를 표시하면서 종료 코드 0을 반환할 수 있습니다. 기준선 증가나
조용한 해소는 실패하며 리뷰가 필요합니다. 엄격한 release gate는 빈 기준선과
`./scripts/harness test` 통과를 추가로 요구해야 합니다.

## 격리 MySQL 품질 검사

`./scripts/harness mysql-quality`는 Java 17, Python 3, 로컬 Docker daemon을 사용합니다.
공용 템플릿과 합성 DB만 사용하며, 앞선 H2 검사와 분리된 Gradle 작업을 실행합니다.
컨테이너는 호스트에서 동적 loopback 포트로만 접속할 수 있고 실행이 끝나면 정리됩니다.
요약은 `build/harness/mysql-quality/summary.json`에서 확인합니다.
GitHub는 실패 시 이 파일을 보관합니다. [검사 범위와 인수 기준](../product-specs/mysql-quality-gate-prd.md)

## 배포 후보 격리 리허설

검토한 후보를 체크아웃한 뒤 로컬 Docker와 Compose에서 실행합니다.

```sh
./scripts/harness release-rehearsal --candidate "$(git rev-parse HEAD)"
```

후보 이미지와 임시 MySQL·Redis를 기동하고, 합성 데이터가 앱 재시작과 별도 DB 복원 뒤에도
같은지 확인합니다. stdout JSON의 종료 코드는 PASS 0, FAIL 1, BLOCKED 2입니다.
PASS의 `check` 객체를 같은 SHA의 사전점검 입력 `checks` 배열에 넣습니다. JSON에는
상태, 완료 단계, 비식별 증거만 남습니다. [리허설 PRD](../product-specs/release-rehearsal-prd.md)

## 배포 후보 롤백 리허설

후보를 체크아웃하고 되돌릴 이전 버전의 전체 SHA를 지정합니다.

```sh
./scripts/harness release-rollback --previous "$PREVIOUS_RELEASE_SHA" --candidate "$(git rev-parse HEAD)"
```

이전 버전에서 만든 합성 DB 백업으로 후보 이행과 이전 앱 복원을 각각 격리 검증합니다.
이전 앱에서 결제 완료 주문까지 조회합니다. 출력은 기술 검토에 첨부할 비식별 JSON입니다.
운영 승인과 트래픽을 연 뒤의 거래 보존은 기존 출시 절차를 따릅니다. [롤백 리허설 PRD](../product-specs/release-rollback-prd.md)

## 운영 배포 사전점검

후보의 `main` Quality 실행 번호와 [리허설 JSON](#배포-후보-격리-리허설)을 확보한 뒤
기술 증거 입력을 생성합니다. `QUALITY_RUN_ID`는 GitHub Actions 실행 번호입니다.

```sh
./scripts/harness release-evidence --candidate "$(git rev-parse HEAD)" \
  --quality-run "$QUALITY_RUN_ID" --rehearsal rehearsal.json --target production > preflight.json
./scripts/harness release-preflight --input preflight.json
```

네 잡이 같은 실행 시도에서 모두 성공해야 합니다. 두 잡만 있던 과거 실행이나 새 잡을 건너뛴 실행은 BLOCKED입니다. 일부 작업만 재실행한 시도에서 작업이 빠졌다면
전체 작업을 다시 실행한 뒤 결과를 확인합니다. `release-quality-<시도>` 요약은 30일간 보관합니다.
기준선 승인과 운영 증거는 담당자가 추가합니다. [증거 수집 PRD](../product-specs/release-evidence-prd.md)

운영 담당자는 비식별 증거를 [사전점검 PRD](../product-specs/production-release-preflight-prd.md)의
JSON 형식으로 준비한 뒤 `./scripts/harness release-preflight --input <파일>`을 실행합니다.
콘솔 안내는 표준 오류, JSON은 표준 출력으로 전달됩니다. 종료 코드 0은 증거 요건 충족,
1은 실패, 2는 미충족입니다. 후보 커밋과 대상 환경이 일치하는지 확인하고
실제 배포는 출시 승인 담당자의 절차를 따릅니다.

정책·배송비 대조 후에는 공개 경로에서 배포 대상의 판매·가입 상태를 확인합니다. 판매 공개 전에는 `--expected-order-intake true --expected-payment-configured true`로 주문 접수와 결제 설정 상태를 확인합니다. 접수 중지나 결제 비활성 리허설에서는 해당 옵션에 `false`를 지정합니다. 결과를 대상 인수 기록에 남기고, 결제 승인과 환불은 운영 시험 주문으로 대조합니다. [첫 판매 공개 경로 점검](../product-specs/first-sale-public-path-check-prd.md#실행-계약)

판매 공개 직전에는 최종 후보의 사전점검 입력, 같은 주문의 결제·전체 환불 및 출고·배송 자료, 현재 공개 경로를 함께 검사합니다. 운영 기록에서 후보를 제공하는 원점과 대상 별칭의 연결을 확인하고, 승인 상품 ID와 게시 정책 리비전을 지정합니다.

```sh
./scripts/harness first-sale-preflight --preflight "$PREFLIGHT_INPUT" \
  --payment "$PAYMENT_SUMMARY" --shipping "$SHIPPING_SUMMARY" \
  --candidate "$RELEASE_CANDIDATE_SHA" --target "$RELEASE_TARGET" \
  --public-origin "$PUBLIC_TARGET_ORIGIN" --public-product-id "$APPROVED_PRODUCT_ID" \
  --public-policy-revision "$APPROVED_POLICY_REVISION"
```

`REVIEWABLE`(0)은 같은 후보·대상·주문의 필수 증거와 요청한 공개 경로가 모두 충족됐다는 뜻입니다. `FAIL`(1)은 불일치 또는 입력 오류, `BLOCKED`(2)는 자료 누락, 미승인 또는 일시적인 공개 조회 장애를 뜻합니다. 자료만 검토할 때는 세 공개 경로 옵션을 생략할 수 있습니다. 담당자는 원본과 판정 결과를 확인한 뒤 공개 여부를 결정합니다. [공개 경로 통합 점검 PRD](../product-specs/first-sale-public-path-preflight-prd.md)

## 신규 주문 접수 일시 중지

첫 판매 공개 전 또는 장애·롤백 준비 시 새 주문 접수를 일시 중지할 수 있습니다. 배포용 Compose에서 `CHECKOUT_ACCEPTING_NEW_ORDERS=false`를 지정합니다. 기존 `compose.yaml`은 초기화가 덮어쓰지 않으므로 앱에 `COMMERCE_CHECKOUT_ACCEPTINGNEWORDERS`를 전달하는 공용 템플릿 매핑을 확인합니다. Compose 외 환경에서는 Spring 설정 `commerce.checkout.accepting-new-orders=false`를 사용합니다.

1. 모든 앱 인스턴스에 같은 설정을 적용합니다. 롤링 교체 중에는 이전 인스턴스가 주문을 접수할 수 있으므로, 모든 인스턴스의 적용을 확인한 시점을 중지 시각으로 기록합니다.
2. 승인된 운영 확인 범위에서 공개 `GET /api/orders/intake-status`와 인증된 `GET /api/orders/checkout-fee`의 `acceptingNewOrders`가 `false`인지 확인합니다. 판매 중인 상품 상세의 바로 구매, 장바구니의 선택 상품 주문, 기존 회원 주문서의 결제 버튼에 중지 상태가 표시되는지 확인합니다. 이미 열린 화면의 신규 제출은 HTTP 503 `ORDER_08`로 처리됩니다. [구매자 중지 안내 PRD](../product-specs/first-sale-order-intake-notice-prd.md)
3. 기존 주문은 주문 상세에서 상태를 확인하고 결제 확인·출고·취소·환불 절차를 따릅니다. 이 설정을 지원하기 전의 이미지로 되돌릴 경우 배포 운영 경로에서 새 주문 접수를 통제합니다.
4. 운영 담당자가 재개를 승인하면 모든 인스턴스에 `true`를 적용합니다. 주문서의 상태 재확인 후 구매자가 최종 금액을 보고 직접 결제합니다. [신규 주문 접수 일시 중지 PRD](../product-specs/first-sale-order-intake-pause-prd.md)

## PR Description 자동화

`PR Description` workflow는 PR이 열리거나 커밋이 추가되거나 다시 열리거나
review 준비 상태가 될 때 실행됩니다. `workflow_dispatch`에서 PR 번호를 입력해
수동으로도 실행할 수 있습니다.

이 workflow는 `pull_request_target`의 쓰기 토큰을 사용하므로 다음 경계를
유지합니다.

- 기본 branch의 workflow와 Node 스크립트만 checkout합니다.
- PR head, merge ref, artifact를 checkout하거나 실행하지 않습니다.
- 권한은 `contents: read`, `pull-requests: write`로 제한합니다.
- PR 파일과 커밋은 GitHub REST API에서 데이터로만 읽습니다.
- PR별 동시 실행은 하나만 유지하며 새 커밋이 오면 이전 실행을 취소합니다.

실제 설정, 외부 전송 범위, 폴백과 수동 실행 절차는
[automation.md](automation.md#ai-pr-description)를 따릅니다.
