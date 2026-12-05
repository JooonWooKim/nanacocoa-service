# 이슈 #109 · 운영자 판매 활성화 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 판매 중지 상태인 실재고 보유 상품을 조회하고 선택한 상품을 판매 중으로 전환한다.

## 하지 않는 일

실제 판매 개시 승인과 배포 대상 인수는 운영 절차에서 진행한다.

## 현재 증거

[이슈 #109](https://github.com/JooonWooKim/nanacocoa-service/issues/109) · [구현 PRD](../../product-specs/inventory-sale-activation-prd.md) · [선행 PR #108](https://github.com/JooonWooKim/nanacocoa-service/pull/108) · 기준 main `99251b6`.

## 결정

후보는 서버에서 검색하며, 상태 전환은 현재 권한 확인과 상품 행 잠금 이후 버전을 검사한다. 기존 조정 이력 계약과 순차 저장의 결과·중단 처리를 공유한다.

## 작업 분해

- [x] 준비 PRD와 기존 상태 전이·권한 확인
- [x] 후보 조회·상태 전환·운영자 화면 구현
- [x] Java·MySQL·JavaScript·Chrome 검증
- [x] 전체 하네스 검사
- [x] 출시 PRD와 운영 절차 갱신

## 진행 상황

- 2026-12-05: `feature/109`의 작업 트리와 이전 병합 상태를 기록한 PRD 편집을 확인했다.
- 2026-12-05: 관리자 후보 API와 상품별 전환 API, 화면을 구현했다. 기존 재고 변경 이력과 CSV 조정의 순차 전송을 공유한다. Java 전체 실행에서 새 테스트 ID 세 건만 등록했다.
- 2026-12-05: 격리 MySQL 85개와 Chrome 모바일·데스크톱을 통과했다. 서버에서 한 건이 반영된 뒤 응답을 잃는 상황에서 결과 미확인과 미전송을 구분했다.
- 2026-12-05: 전체 하네스 종료 코드 0과 출시 PRD의 로컬 구현·검증 상태를 확인했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 추적 브랜치와 기존 준비 문서 확인 |
| `./gradlew test` | PASS | Java 296개, 실패·오류·skip 0. 후보 조회, 세션·권한·CSRF, 구매 가능 상태와 동시 전환 검증 |
| `node --test src/test/js/*.test.cjs` | PASS | 16개 파일. 정밀한 ID·버전 전송, 취소 뒤 후속 전송 억제, 기존 CSV 회귀 |
| `./scripts/harness generate-docs` | PASS | 새 DTO 2개와 정적 자원 2개를 반영. 스키마 문서 차이 없음 |
| `./scripts/harness mysql-quality` | PASS | MySQL 8.4.10 검사 85개, 실패·skip·누락 0개 |
| `node /private/tmp/nc-inventory109-browser.cjs` | PASS | Chrome 390px·1280px에서 조회·페이지, 확인 취소·키보드, 부분 성공·충돌, 응답 유실, CSRF·세션 만료 |
| `node /private/tmp/nc-inventory107-browser.cjs` | PASS | 기존 실재고 CSV 선택 조정·응답 유실·권한 회귀 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3건·보안 예외 1건 유지. 문서·이행·Java·평가·Compose smoke 통과 |

## 위험과 롤백

상태와 조정 이력은 같은 트랜잭션으로 반영한다. 통신 결과를 확인할 수 없으면 이후 전환을 중단하고 조회와 조정 이력으로 확인한다.

## 미해결 항목

PR 검토·병합과 배포 대상 V21 적용, 실재고 대조·등록, 판매 승인과 활성화 및 구매자 확인.

## 완료 조건

- [x] 대상 필터·권한·상태 전환·버전 경쟁·수량 보존·행별 결과를 검증하고 출시 PRD에 결과를 기록한다.
