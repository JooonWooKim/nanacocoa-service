# 이슈 #101 · 출고 CSV 결과 대조 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 원본 송장 CSV와 DB의 최신 배송 기록을 비교하고 확인이 필요한 주문을 상세에서 연다.

## 하지 않는 일

실제 택배사 송장과 물품 인계 확인은 배포 대상에서 수행한다.

## 현재 증거

원격 `main` `1c3d16a` · [이슈 #101](https://github.com/JooonWooKim/nanacocoa-service/issues/101) · [구현 PRD](../../product-specs/shipping-csv-reconcile-prd.md).

## 결정

기존 CSV 파일 처리와 배송 상태 계산을 재사용한다. 관리 화면에서 비교 결과를 제공하고 고객 배송 정보와 현재 송장 원문은 기존 주문 상세에서 확인한다.

## 작업 분해

- [x] 준비 브랜치와 PRD 확인
- [x] 관리자 대조 API와 화면 연결
- [x] Java·격리 MySQL·브라우저 검증

## 진행 상황

- 2026-12-05: `feature/101`에서 기존 출시 PRD 편집을 보존하고 읽기 전용 조회와 결과 표시를 연결했다.

- 2026-12-05: H2·격리 MySQL과 Chrome에서 최신 송장 및 기록 보존, 파일·권한·오류 전환을 확인했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `node --test src/test/js/*.test.cjs` | PASS | 기존 JavaScript 14개 파일 |
| `./gradlew test --rerun-tasks` | PASS | Java 286개, 실패·skip 0개. 송장 대조 회귀 1개 등록 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 75개, 실패·skip 0개 |
| `node /private/tmp/nc-ship101-browser.cjs` | PASS | Chrome 390px·1280px, 최신 송장 비교, 상세·초점 복귀, 재로그인·파일 선택, 500·403 후 이전 결과 제거 |
| `node /private/tmp/nc-ship99-browser.cjs` | PASS | 기존 선택 출고, 부분 실패, 동일 요청 재시도, 권한 오류 중단 |
| `python3 -B src/test/python/commerce_e2e_http.py` | PASS | 모의 PG 구매·배송·취소·반품·환불 시나리오 6개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java·문서·이행·평가·Compose smoke 통과 |
| `doctor` | SKIPPED | 로컬 설정 준비 상태와 기존 8080 포트 소유자 확인은 생략. Compose smoke 통과 |

## 위험과 롤백

대조는 배송 정보를 읽기만 하며 기존 출고 요청과 분리된다. 별도 스키마 변경 없이 앱을 롤백할 수 있다.

## 미해결 항목

배포 환경의 송장·물품 인계 인수.

## 완료 조건

- [x] 송장 대조, 권한, 상태 보존과 회귀 증거 기록
