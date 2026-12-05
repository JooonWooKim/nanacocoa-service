# 이슈 #97 · 출고 송장 CSV 사전검사

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 송장 파일을 검사하고 확인이 필요한 주문 상세를 연다.

## 하지 않는 일

실제 출고는 기존 상세에서 처리한다. 배포 대상의 택배사 설정과 실제 송장 대조는 운영 인수에서 진행한다.

## 현재 증거

[이슈 #97](https://github.com/JooonWooKim/nanacocoa-service/issues/97) · [구현 PRD](../../product-specs/shipping-csv-check-prd.md) · 기준 `7c38a01`.

## 결정

브라우저에서 파일을 읽고 기존 배송 상태 쿼리와 송장 검증을 서버에서 재사용한다. 여러 주문의 상태는 한 번에 읽고, 검사 결과에는 송장 번호를 반환하지 않는다.

## 작업 분해

- [x] 원격 기준 확인과 추적 브랜치 준비
- [x] CSV 입력, 읽기 전용 검사, 상세 연결
- [x] Java·MySQL·브라우저 검증

## 진행 상황

- 2026-12-05: 기존 출시 PRD 변경을 보존하고 `feature/97`에 CSV 입력과 검사를 연결했다.

- 2026-12-05: 모의 PG 주문으로 행 판정, 송장 앞자리 0 보존, 상세 이동과 검사 전후 배송 이력을 검증했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `node --test src/test/js/*.test.cjs` | PASS | JavaScript 14개 파일 |
| `./gradlew test --rerun-tasks` | PASS | Java 284개, 실패·skip 0개. 송장 검사 회귀 1개 등록 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 73개, 실패·skip 0개 |
| Chrome | PASS | 390px·1280px, CSV 형식·중복, 키보드 상세 이동과 초점 복원, 권한 차단·지연 목록 요청 취소 및 배송 정보 보존 |
| `python3 -B src/test/python/commerce_e2e_http.py` | PASS | 모의 PG 구매·배송·취소·반품·환불 시나리오 6개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java·문서·이행·평가·Compose smoke 통과 |
| `doctor` | SKIPPED | 로컬 설정 준비 상태와 사용 중인 8080 포트의 소유자 확인은 생략. Compose smoke 통과 |

## 위험과 롤백

검사는 DB 쓰기 및 택배사 호출 없이 수행한다. 별도 스키마 변경 없이 이전 앱으로 롤백할 수 있다.

## 미해결 항목

배포 대상 택배사 설정과 실제 송장 파일 인수.

## 완료 조건

- [x] 권한·행 검증·출고 회귀 기록
