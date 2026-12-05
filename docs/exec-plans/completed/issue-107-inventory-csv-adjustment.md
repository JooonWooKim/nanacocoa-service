# 이슈 #107 · 운영자 실재고 CSV 선택 조정 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 CSV 대조에서 선택한 상품의 실재고를 조정하고 각 상품의 저장 상태를 확인한다.

## 하지 않는 일

실제 운영 수량 등록과 판매 활성화는 배포 대상 인수에서 진행한다.

## 현재 증거

[이슈 #107](https://github.com/JooonWooKim/nanacocoa-service/issues/107) · [구현 PRD](../../product-specs/inventory-csv-adjustment-prd.md) · [선행 PR #106](https://github.com/JooonWooKim/nanacocoa-service/pull/106) · 기준 main `56bd096`.

## 결정

대조 시점의 판매 설정과 버전을 사용해 기존 단건 API에서 상품별로 저장한다. 결과가 불확실하면 후속 전송을 중단하고 기존 대조와 이력에서 확인한다.

## 작업 분해

- [x] 준비 PRD와 기존 재고 저장 계약 확인
- [x] 대조 응답과 선택·확인·저장 화면 구현
- [x] Java·MySQL·JavaScript·Chrome 검증
- [x] 전체 하네스 검사
- [x] 출시 PRD와 운영 절차 갱신

## 진행 상황

- 2026-12-05: 로컬 `feature/107`과 기존 출시 PRD 및 준비 문서를 확인했다.
- 2026-12-05: 대조 응답에 차이 행의 버전과 판매 설정을 추가하고 선택 확인, 단건 저장, 행별 결과를 연결했다. Java 전체 실행 결과에서 새 테스트 ID 한 건만 등록했다.
- 2026-12-05: 격리 MySQL과 Chrome 모바일·데스크톱에서 확인했다. Chrome에서 첫 저장이 서버에 반영된 뒤 응답만 끊기도록 재현해 후속 요청이 전송되지 않는 것을 확인했다.
- 2026-12-05: 전체 하네스가 종료 코드 0의 `BASELINED`로 완료됐다. 검증 결과를 출시 PRD에 기록했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 기존 준비 문서와 현재 추적 브랜치 확인 |
| `./gradlew test` | PASS | Java 293개. 큰 버전 값의 무손실 전달, 예약과 이력 보존, 오래된 버전 거부 검증 |
| `node --test src/test/js/*.test.cjs` | PASS | 15개 파일. 선택·확인, 결과 미확인 후 중단과 기존 CSV 대조 회귀 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 검사 82개, 실패·skip·누락 0개 |
| `node /private/tmp/nc-inventory107-browser.cjs` | PASS | Chrome 390px·1280px. 취소, 키보드, 일부 성공·충돌, 응답 유실, CSRF 및 세션 만료 |
| `node /private/tmp/nc-inventory103-browser.cjs` | PASS | 기존 단건 저장과 조정 이력·초점 복귀 회귀 |
| `./scripts/harness check` | BASELINED | 아키텍처 예외 3건과 보안 예외 1건 유지. 문서·이행·Java·평가·Compose smoke 통과 |

## 위험과 롤백

재고는 기존 상품별 트랜잭션과 버전 검사에서 변경한다. 이전 화면으로 되돌릴 때 이미 저장된 조정 이력은 유지한다.

## 미해결 항목

PR 검토·병합과 배포 대상의 V21 적용·실재고 대조·등록·판매 활성화.

## 완료 조건

- [x] 선택·취소·충돌·응답 유실·권한·DB 이력 계약을 검증하고 출시 PRD에 결과를 기록한다.
