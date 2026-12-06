# 이슈 #111 · 재고·판매 상태 출시 인수 대조 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 인수 목록의 수량과 공개 판매 상태를 대조하고 같은 조회 결과를 보관한다.

## 하지 않는 일

운영 배포 대상의 실재고 인수, 판매 승인과 최종 공개는 기존 운영 절차에서 진행한다.

## 현재 증거

[이슈 #111](https://github.com/JooonWooKim/nanacocoa-service/issues/111) · [구현 PRD](../../product-specs/inventory-acceptance-reconcile-prd.md) · [선행 PR #110](https://github.com/JooonWooKim/nanacocoa-service/pull/110) · 기준 main `85bd9c3`.

## 결정

기존 CSV의 형식 처리와 일괄 상품 조회를 공유한다. 기대 수량과 공개 상태를 같은 조회 결과로 비교한 뒤 화면과 다운로드에 전달한다.

## 작업 분해

- [x] 준비 PRD와 기존 재고 API·화면 확인
- [x] 읽기 전용 API와 결과 확인·다운로드 구현
- [x] Java·MySQL·JavaScript·Chrome 검증
- [x] 전체 하네스 검사
- [x] 출시 PRD와 운영 절차 갱신

## 진행 상황

- 2026-12-05: `feature/111`의 준비 문서와 이전 병합 상태를 기록한 로컬 편집을 확인했다.
- 2026-12-07: 원격 main과 작업 브랜치가 기준 커밋 `85bd9c3`을 가리키는 것을 재확인했다. 수량과 공개 상태를 같은 읽기에서 대조하고, 화면과 JSON 다운로드가 한 응답을 사용하도록 구현했다.
- 2026-12-07: 전체 Java에서 새 테스트 ID 세 건만 등록했다. 격리 MySQL과 Chrome에서 신규 판정, 기존 재고 동작, 오래된 응답 폐기와 동일 JSON 다운로드를 검증했다.
- 2026-12-07: 전체 하네스가 기존 예외를 유지한 채 종료 코드 0으로 완료됐다. 검증과 잔여 운영 인수를 출시 PRD에 기록했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 작업 브랜치와 기존 준비 문서 확인 |
| `./gradlew test` | PASS | Java 299개, 실패·오류·skip 0. 혼합 판정, 최신 값, 요청 한도, 권한·CSRF·DB 무변경 |
| `node --test src/test/js/*.test.cjs` | PASS | 17개 파일. 헤더·행 번호·이전 응답 폐기와 JSON 동일성 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 검사 88개, 실패·skip·누락 0개 |
| `node /private/tmp/nc-inventory111-browser.cjs` | PASS | Chrome 390px·1280px에서 실제 응답과 다운로드 동일성, 키보드, 늦은 응답, UTF-8·HTTP·CSRF·세션 오류 |
| `node /private/tmp/nc-inventory107-browser.cjs` | PASS | 기존 실재고 CSV 선택 조정과 실패 처리 회귀 |
| `node /private/tmp/nc-inventory109-browser.cjs` | PASS | 기존 판매 활성화의 후보 조회·저장·실패 처리 회귀 |
| `./scripts/harness generate-docs` | PASS | 응답 DTO와 정적 자원을 갱신했다. 스키마 문서 차이 없음 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3건·보안 예외 1건 유지. 문서·이행·Java·평가·Compose smoke 통과 |

## 위험과 롤백

검토 목록의 행과 조회 시점만 표시한다. 파일을 교체하거나 권한이 거부되면 앞선 결과와 다운로드를 폐기한다.

## 미해결 항목

PR 검토·병합과 실제 배포 대상 V21 적용, 실재고 대조·등록, 판매 승인과 활성화 및 구매자 확인.

## 완료 조건

- [x] 판정·권한·DB 무변경과 다운로드의 동일성을 검증하고 출시 PRD를 갱신한다.
