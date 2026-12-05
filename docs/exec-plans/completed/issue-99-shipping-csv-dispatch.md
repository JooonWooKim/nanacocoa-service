# 이슈 #99 · 선택한 CSV 송장 일괄 출고 등록

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 확인한 송장 행을 선택해 주문별로 등록하고 각 결과를 확인한다.

## 하지 않는 일

실제 송장 대조와 물품 인계는 배포 대상 인수에서 진행한다.

## 현재 증거

[이슈 #99](https://github.com/JooonWooKim/nanacocoa-service/issues/99) · [구현 PRD](../../product-specs/shipping-csv-dispatch-prd.md) · 기준 `c9e607d`.

## 결정

사전검사의 배송 버전을 기존 출고 API에 전달한다. 주문별 트랜잭션과 멱등 키를 재사용하며, 응답이 유실된 행에는 같은 직렬화 요청만 재전송한다.

## 작업 분해

- [x] 이슈와 추적 브랜치 준비
- [x] 선택 확인, 기존 출고 API 연결, 행별 결과
- [x] H2·격리 MySQL·브라우저 확인

## 진행 상황

- 2026-12-05: 출시 PRD의 기존 변경을 보존하고 `feature/99`에서 선택 등록을 연결했다.

- 2026-12-05: 격리 MySQL과 Chrome에서 검사 이후 취소 충돌, 저장 후 응답 유실, 같은 요청의 재전송, 권한 중단을 검증했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `node --test src/test/js/*.test.cjs` | PASS | JavaScript 14개 파일 |
| `./gradlew test --rerun-tasks` | PASS | Java 285개, 실패·skip 0개. 일괄 출고 회귀 1개 등록 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 74개, 실패·skip 0개 |
| Chrome | PASS | 390px·1280px, 확인 취소, 출고·취소 충돌 혼합, 저장 이후 응답 유실과 동일 재요청, 권한 오류 후 후속 요청 중단 |
| `python3 -B src/test/python/commerce_e2e_http.py` | PASS | 모의 PG 구매·배송·취소·반품·환불 시나리오 6개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java·문서·이행·평가·Compose smoke 통과 |
| `doctor` | SKIPPED | 로컬 환경 준비 상태와 기존 8080 포트 소유자 확인은 생략. Compose smoke 통과 |

## 위험과 롤백

기존 출고 이력과 잠금을 사용한다. 응답 유실 시 검증 없이 새 키로 다시 요청하지 않는다. 배포 코드 롤백은 신규 UI만 제거하며 이미 확정된 출고는 기존 상세에서 확인한다.

## 미해결 항목

배포 환경의 택배사 설정과 실제 인계 절차.

## 완료 조건

- [x] 선택, 취소 경합, 동일 키 재전송, 권한 오류 중단과 회귀 증거 기록
