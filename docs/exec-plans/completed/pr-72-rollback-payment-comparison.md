# PR #72 롤백 리허설 결제 필드 비교

상태: 완료 · 로컬 수정과 검증

## 목표

후보 이행이 기존 결제 식별 또는 멱등성 정보를 바꾸면 롤백 리허설을 실패로 처리한다.

## 하지 않는 일

운영 배포와 PR 게시 작업은 별도 요청 범위다.

## 현재 증거

[PR #72 리뷰](https://github.com/JooonWooKim/nanacocoa-service/pull/72#discussion_r4729681199)에서 후보의 결제 필드 변경이 현재 비교를 통과한다고 지적했다.

## 결정

결제 키, 승인·보상 멱등성 키 및 요청 지문을 후보의 기존 컬럼 비교에 포함한다. 별도 DB에서 이전 앱의 복원도 이어서 검증한다.

## 작업 분해

- [x] 회귀 재현 및 수정
- [x] 격리 MySQL 두 시나리오와 하네스 검증

## 진행 상황

- 2026-11-29: 리뷰 대상 브랜치와 기존 변경 파일의 해시를 확인했다.
- 2026-11-29: 회귀 서브테스트 네 경우가 수정 전 잘못된 PASS를 보고했다. 조회 컬럼을 보강한 뒤 네 경우 모두 UPGRADE_DATA_MISMATCH로 판정됐다.
- 2026-11-29: 임시 Git 저장소의 V19 이행 두 가지를 격리 Docker MySQL 8.4에서 실행했다. 결제 키 변경을 감지해 후보를 실패 처리했고, 이전 앱 복원과 임시 자원 정리는 완료됐다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | feature/71에서 작업 시작 |
| `python3 -B src/test/python/test_release_rollback.py` | PASS | 10개, 변경된 결제 필드 4개를 각각 검사 |
| `python3 -B src/test/python/test_release_rehearsal.py` | PASS | 기존 9개 |
| `./scripts/harness release-rollback` · 컬럼 추가 | PASS | `f695336` · `ev-449871460c574d318e619d44fc0f2f85` |
| `./scripts/harness release-rollback` · 합성 결제 키 변경 | FAIL | 의도한 실패 `UPGRADE_DATA_MISMATCH` · `1931ad3` · `ev-3e7ec700553f498995403057bbe15c21` · 복원과 정리까지 확인 |
| `./scripts/harness check` | BASELINED | Java 268개, 평가 63개 통과. 기존 아키텍처·보안 예외 유지 |
| `./scripts/harness docs` | PASS | 문서 링크와 실행 기록 검사 |
| `git diff --check` | PASS | 공백 검사 |

## 위험과 롤백

명시적 비교 컬럼을 유지해 새 컬럼이 생기는 일반 이행을 허용한다. 결과에 원시 값은 기록하지 않는다.

## 미해결 항목

로컬 검증 후 리뷰 갱신과 원격 반영은 별도 작업이다.

## 완료 조건

결제 필드 네 가지의 회귀를 재현하고 정상 이행과 결제 키 변경 이행을 실제 격리 환경에서 대조한다.
