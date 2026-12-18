# 로그인 실패 제한과 계정 비노출

상태: 완료

## 목표
세션과 서버를 바꿔도 첫 실패부터 5분 동안 같은 이메일의 실패 5회를 공유한다.

## 하지 않는 일
가입·복구·마이페이지의 제한 정책이나 가입 오류 코드를 변경하지 않는다.

## 현재 증거
main 5b4e11c에서 로그인 실패에 MEMBER_01과 MEMBER_02를 구분했다.

## 결정
회원 잠금 후 정규화 이메일 SHA-256 행을 잠근다. 미등록 주소에도 더미 검증을 수행한다.

## 작업 분해
- [x] 정책과 기존 코드 검토
- [x] 구현
- [x] 회귀 검사와 문서화

## 진행 상황
- 2026-12-18: 기존 회원 잠금, V23, 복구 제한, 세션과 CSRF 계약 검토.
- 2026-12-18: V25 숫자 기본키와 해시 고유 제약을 적용했다. H2·MySQL에서 등록 및 미등록 주소 각각 8개 병렬 요청에 401 다섯 건, 429 세 건을 확인했다.

## 명령과 증거
| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git rev-parse origin/main` | PASS | 5b4e11c |
| `./gradlew test` | PASS | Java 332개, 실패·건너뜀 0개 |
| `loginMysqlTest` (임시 Gradle 작업) | PASS | 격리 MySQL 8.4.10, LoginFailureIntegrationTest 3개 |
| `./scripts/harness test-js` | PASS | 147개 |
| `./scripts/harness test-python` | PASS | 168개 |
| `python3 -B src/test/python/recovery_e2e_http.py` | PASS | 로컬 복구 HTTP 시나리오 4개 |
| `./scripts/harness migrations` | PASS | V1~V24 보존, V25 등록 |

## 위험과 롤백
이전 앱은 제한과 통합 응답을 적용하지 않는다. V25를 유지하고 모든 인스턴스를 함께 전환한다.

## 미해결 항목
배포 후 실패율과 만료 행 정리 확인.

## 완료 조건
동일 응답, 병렬 차단, 만료와 성공 초기화, 세션 회귀 및 전체 품질 검사.
