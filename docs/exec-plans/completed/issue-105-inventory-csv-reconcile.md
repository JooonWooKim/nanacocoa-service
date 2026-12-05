# 이슈 #105 · 운영자 실재고 CSV 대조 구현

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 파일의 판매 가능 수량과 조회 시점의 시스템 수량을 비교해 차이를 확인한다.

## 하지 않는 일

실제 수량 등록과 배포 대상 인수는 운영 절차에 따라 진행한다.

## 현재 증거

`feature/105` · 기준 `main` `a301a8e` · [이슈 #105](https://github.com/JooonWooKim/nanacocoa-service/issues/105) · [구현 PRD](../../product-specs/inventory-csv-reconcile-prd.md).

## 결정

기존 재고 관리자 검사와 CSRF 정책을 재사용한다. 유효한 상품 집합의 현재 수량을 단일 읽기에서 확인하며, CSV 파싱은 기존 배송 화면과 공용 규칙을 사용한다.

## 작업 분해

- [x] 준비 브랜치와 선행 계약 확인
- [x] 읽기 전용 API와 화면 구현
- [x] H2·MySQL·브라우저 검증
- [x] 하네스 검증
- [x] 실행 증거와 출시 PRD 갱신

## 진행 상황

- 2026-12-05: 기존 출시 PRD 편집 및 준비 문서가 있는 현재 작업 트리에서 구현을 시작했다.
- 2026-12-05: 파일·행·권한 검증과 행별 판정, 조회 시점 안내를 추가했다. 첫 Java 실행에서 실패한 JSON 배열 단언을 순서 보존을 확인하는 Hamcrest 단언으로 수정했다. 전체 Java 재실행 후 신규 발견 ID 3개만 등록했다.
- 2026-12-05: Chrome 데스크톱과 모바일에서 새 API와 화면을 연결해 검증했다. 공용 CSV 파서를 쓰는 배송 대조와 기존 재고 조정 이력도 브라우저에서 재검증했다.
- 2026-12-05: 격리 MySQL 8.4.10 품질 검사 81개가 통과했다. 검증 결과와 배포 대상 인수 범위를 구현 PRD와 출시 PRD에 기록했다.
- 2026-12-05: 첫 전체 검사에서 신규 Java DTO와 정적 자원이 저장소 지도에 빠졌음을 확인하고 자동 생성 문서를 갱신했다.
- 2026-12-05: 전체 재검사는 기존 예외가 유지된 `BASELINED`로 종료됐다. 신규 기능과 재고 조정·배송 대조 회귀를 확인했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 로컬 `feature/105`가 `origin/feature/105`를 추적 |
| `./gradlew test` | PASS | Java 292개, 실패·오류·skip 0. 판정·DB 무변경·권한·CSRF·요청 한도 |
| `node --test src/test/js/*.test.cjs` | PASS | 15개 파일. CSV·UTF-8·행 번호·요청 취소·실패 후 화면 확인 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 검사 81개. 실패·skip·누락 0개 |
| `node /private/tmp/nc-inventory105-browser.cjs` | PASS | Chrome 390px·1280px에서 키보드·표 스크롤·읽기 전용 대조·파일 교체·지연 응답·500·CSRF·403 확인 |
| `node /private/tmp/nc-ship101-browser.cjs` | PASS | 공용 CSV 파서를 적용한 기존 배송 대조·사전검사 회귀 |
| `node /private/tmp/nc-inventory103-browser.cjs` | PASS | 기존 재고 카드의 조정 저장·이력·초점 복귀 회귀 |
| `./scripts/harness docs` | FAIL | 첫 전체 검사에서 생성 저장소 지도 갱신 필요 확인 |
| `./scripts/harness generate-docs` | PASS | Java·정적 자원 수 갱신, DB 스키마 문서 차이 없음 |
| `./scripts/harness check` | BASELINED | 종료 코드 0. 기존 아키텍처 3건·보안 1건 예외 유지. 문서·이행·Java 회귀·평가·Compose smoke 통과 |

## 위험과 롤백

CSV와 재고 응답에 쓰기 동작이 연결되지 않도록 확인한다. 조회 시점 이후 저장은 기존 별도 재고 조정과 버전 검사로 처리한다.

## 미해결 항목

PR 검토·병합, 배포 대상의 V21 적용·실재고 대조와 등록·판매 활성화.

## 완료 조건

- [x] PRD의 파일·판정·권한·무변경·브라우저 기준을 확인하고 출시 PRD에 현재 상태를 기록한다.
