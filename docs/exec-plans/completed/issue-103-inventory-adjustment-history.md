# 이슈 #103 · 운영자 재고 조정 이력 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 실재고 확인 중 상품별 수동 조정의 이전값·이후값, 시각과 담당자를 확인한다.

## 하지 않는 일

실재고 등록과 판매 활성화는 배포 대상 인수에서 진행한다.

## 현재 증거

원격 `main` `1499116` · [이슈 #103](https://github.com/JooonWooKim/nanacocoa-service/issues/103) · [구현 PRD](../../product-specs/inventory-adjustment-history-prd.md).

## 결정

기존 재고 조정과 이력을 같은 트랜잭션에 저장하고, 상품 카드의 관리자 조회에 연결한다. 저장 시각은 UTC이며 담당자는 내부 숫자 ID로 기록한다.

## 작업 분해

- [x] 준비 브랜치·PRD 확인
- [x] V21 이행, 관리자 조회, 기존 재고 카드 연결
- [x] Java·격리 MySQL·Chrome·하네스 검증

## 진행 상황

- 2026-12-05: `feature/103`에서 V21과 재고 저장 이력을 연결했다. 기존 Flyway checksum을 보존했다.

- 2026-12-05: V21 이행에 따라 기존 마이그레이션 개수 기대값을 조정했다. MySQL이 제약 오류를 다르게 감싸므로 롤백 테스트는 실제 SQL 제약 위반과 데이터 상태를 확인하도록 수정했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `./scripts/harness migrations --accept-new` | PASS | V21만 신규 등록 |
| `node --test src/test/js/*.test.cjs` | PASS | 기존 JavaScript 14개 파일 |
| `./gradlew test` | PASS | Java 289개, 실패·skip 0개. 재고 이력 회귀 3개 추가 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 78개. V20→V21 보존·이력 누락 방지·경합·원자성 확인 |
| `node /private/tmp/nc-inventory103-browser.cjs` | PASS | Chrome 390px·1280px에서 키보드, 이력 페이지, 저장 후 갱신, 초점 복귀·빈 결과·500·403 확인 |
| `node /private/tmp/nc-inventory-93-browser.cjs` | PASS | 기존 상품 검색·페이지·재고 조정 브라우저 회귀 |
| `python3 -B src/test/python/commerce_e2e_http.py` | PASS | 모의 PG 주문·배송·환불 등 HTTP 6개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java·문서·이행·평가·Compose smoke 통과 |
| `doctor` | SKIPPED | 로컬 설정 준비 상태와 기존 8080 포트 소유자 확인 생략. Compose smoke 통과 |

## 위험과 롤백

이력 삽입과 판매 가능 수량·판매 상태·재입고 이벤트가 같은 트랜잭션에서 처리된다. 이전 앱으로 되돌리더라도 적용된 V21 테이블과 이력을 보관한다.

## 미해결 항목

배포 대상 V21 적용과 실재고·판매 계획 대조.

## 완료 조건

- [x] 이력 원자성, 권한, V21 데이터 보존과 브라우저 증거 기록
