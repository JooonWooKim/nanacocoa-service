# 첫 판매 공개 경로와 통합 사전점검 연결 구현

상태: 완료

## 목표

판매 공개용 통합 사전점검에 현재 공개 경로의 구매 가능 상태를 반영한다. [구현 PRD](../../product-specs/first-sale-public-path-preflight-prd.md)

## 하지 않는 일

실제 결제·출고·환불과 최종 판매 공개는 승인된 운영 절차에서 진행한다.

## 현재 증거

원격 `main` `67cb555`의 통합 사전점검과 공개 경로 조회를 연결했다. [이슈 #141](https://github.com/JooonWooKim/nanacocoa-service/issues/141)

## 결정

승인 원점·상품 ID·정책 리비전을 함께 받은 실행만 기존 일곱 공개 경로를 읽는다. 응답 본문과 관측값은 통합 결과에 포함하지 않고 기존 실패 우선 규칙을 유지한다.

## 작업 분해

- [x] 기존 통합 명령에 선택 입력과 공개 경로 판정 연결
- [x] 합성 HTTP와 격리 Spring 검증
- [x] 출시 PRD와 운영 절차 갱신

## 진행 상황

- 2026-12-18: `feature/141`에서 구현했다. 격리 앱의 주문 접수 가능과 중지 상태가 통합 판정에 반영되는 것을 확인했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `python3 -B -m unittest discover -s src/test/python -p 'test_*preflight.py' -v` | PASS | 합성 사전점검 22개. 공개 경로와 자료 검사 조합, 입력 및 비식별 결과 확인 |
| `python3 -B src/test/python/test_public_path_check.py` | PASS | 공개 경로 회귀 19개 |
| `./gradlew commerceE2e --args='--signup-fixture'` | PASS | 격리 앱에서 접수 가능 시 `REVIEWABLE`, 중지 시 공개 접수 검사 `FAIL` |
| `./scripts/harness check` | BASELINED | 원격 기준 임시 사본에서 기능 변경과 기존 검사 대조 |
| `./scripts/harness docs` | FAIL | 기존 로컬 동영상 삭제로 생성 문서의 정적 자원 수 불일치 |
| 실제 운영 시험 주문 | SKIPPED | 승인된 최종 후보의 공개 원점과 시험 주문 확보 후 검증 |

## 위험과 롤백

운영 기록에서 후보 버전과 원점이 대상에 맞는지 확인한다. 자료만 대조하는 작업은 이전 명령 형식을 사용한다.

## 미해결 항목

`main` 반영과 실제 운영 후보의 공개 경로 및 시험 주문 인수가 남아 있다.

## 완료 조건

기존 호출, 공개 경로의 정상·불일치·장애, 통합 판정과 비식별 출력을 확인했다.
