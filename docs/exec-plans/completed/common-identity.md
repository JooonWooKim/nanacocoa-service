# NC-ARCH-001 세션 사용자 정보 의존 방향 정리

상태: 완료

## 목표
common의 도메인 import와 아키텍처 예외를 모두 제거한다.

## 하지 않는 일
인증 정책, 권한, 세대 검증, 보안 예외 및 DB 변경.

## 현재 증거
main 5b940d0에서 회원 엔티티와 저장소 import 3개가 기준선에 있다.

## 결정
세션에는 회원 ID, 이메일, 인증 세대를 저장한다. 회원 조회 구현은 member에서 제공한다.

## 작업 분해
- [x] 세션 생성과 세대 검증 경로 확인
- [x] 구현과 회귀 검증
- [x] 문서 검토

## 진행 상황
- 2026-12-18: 기존 architecture 결과와 생성자 호출을 대조했다.

## 명령과 증거
| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `./scripts/harness architecture` | BASELINED | 변경 전 3개 |
| `./scripts/harness architecture` | PASS | 회원 조회 이동 후 삭제 3건·추가 0건 확인, 기준선 0바이트 |
| `./gradlew test --tests …` | PASS | 사용자 상세, 회원 API·경합, 본인 확인, 복구, 고객센터 60개 |
| `./scripts/harness test-js` | PASS | 144개 |
| `./scripts/harness test-python` | PASS | 168개 |
| `./scripts/harness generate-docs --check` | PASS | 공통·회원 파일 수와 신규 테스트 경로 확인 |
| `./gradlew test` | PASS | 기존 324개와 새 3개 통과. SessionSecurityHttpTest에서 CSRF·세션 회전·로그아웃 확인 |

## 위험과 롤백
인증 장애 시 코드와 기준선을 함께 되돌린다. 세션 형식이 달라져 배포 전후 재로그인이 필요할 수 있다.

## 미해결 항목
병합과 배포 후 로그인 확인.

## 완료 조건
예외 파일 0바이트, architecture PASS 및 전체 테스트 회귀 없음.
