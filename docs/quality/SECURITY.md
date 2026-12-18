# 보안

상태: 활성

## 경계

- 세션 인증은 HTTP 세션에 저장된 Spring Security context로 설정합니다.
- 로그인 principal은 회원 ID·이메일·인증 세대만 보존합니다. 회원 엔티티와 암호 해시,
  관리자 권한을 principal에 저장하지 않습니다. `SessionGenerationFilter`는 기존처럼
  `AuthenticationGenerationService`를 통해 현재 DB 세대를 대조합니다. 회원 ID나 세대가
  없거나 일치하지 않으면 세션을 폐기하고, 조회 장애 시 요청을 거부합니다.
- Service·Facade는 principal이 없으면 거부하고, 인가가 바뀔 수 있는 곳에서는
  현재 회원 상태를 다시 조회합니다.
- 정적·인증·상품 route, GET 정책 조회와 Actuator health·info는 명시적으로 허용하며 나머지
  route는 `SecurityConfig`에 따라 인증이 필요합니다.
- Toss 시크릿 키와 S3 자격 증명은 환경 설정으로만 주입합니다. 브라우저에
  필요한 Toss 클라이언트 키는 인증된 설정 API가 해당 값만 반환합니다.
- 자동화 테스트에서는 실제 외부 제공자를 호출할 수 없습니다.

## 저장소 보호 장치

`./scripts/harness security`는 저장소 소유 텍스트와 자동화에서 다음을
검사합니다.

- 일반적인 AWS·실제 제공자·개인 키 자격 증명 패턴
- `.env.example`의 placeholder가 아닌 민감값
- 파괴적인 Docker 볼륨·광범위 파일 시스템·hard reset 명령
- 자격 증명·결제 식별자의 의심스러운 로그 출력
- `harness/baselines/security-exceptions.txt`에 있는 정확한 검토 완료
  보안·데이터·제공자 기본값 위험

이 검사는 의도적으로 `.env`를 읽지 않습니다. 경량 검사는 심층 방어 수단이며
성숙한 hosted secret scanner를 대체하지 않습니다.

세션 기반 상태 변경 요청에 CSRF를 검사합니다. 로그인 시 세션 ID를 회전하고
POST 로그아웃에서 세션을 폐기합니다. [세션 보안 PRD](../product-specs/session-security-prd.md)

## 검토된 미해결 위험

다음 위험이 남아 있는 동안 보안 게이트는 PASS만이 아니라 BASELINED를
보고합니다.

- NC-DATA-001: Flyway가 비어 있지 않은 스키마를 버전 1로 기준화할 수 있습니다.

기본 Compose MySQL 호스트 포트는 제거했고, 로컬 디버그 오버레이는 루프백만 사용합니다.
하네스 smoke에서 두 구성을 검사합니다. [MySQL 포트 격리](../product-specs/mysql-port-isolation-prd.md)

애플리케이션, Compose, `.env.example`의 기본 설정은 실제 Toss 연동과 자동
복구를 비활성화합니다. 활성화 조건과 검증은
[결제 환경 운영 절차](../runbooks/payment-environment.md)를 참고합니다.
Redis 시작 과정은 비밀번호를 권한 600의 tmpfs 설정 파일에 쓰고 해당 파일
경로만으로 Redis를 실행하므로 비밀값이 컨테이너 프로세스 인자에 직접
들어가지 않습니다.

## 필수 동작

- 비밀번호, token, 세션·cookie 값, 결제 키, 멱등성 키, 제공자 payload, 고객
  상세 정보를 로그에 남기지 않습니다.
- 결제 설정 응답과 정적 JavaScript에 Toss 시크릿 키를 포함하지 않습니다.
- 민감 입력을 되풀이하지 않으면서도 오류를 유용하게 유지합니다.
- HTTP 경계에서 요청 데이터를, Service·Entity에서 비즈니스 불변식을
  검증합니다.
- 테스트 통과만을 위해 CSRF·인증 규칙을 약화하거나 route를 허용하지 않습니다.
- 자동 검증 중 실제 제공자 기본값으로 결제 가능한 스택을 시작하지 않습니다.
- 상태 확인 계약은 /actuator/health로 통일했습니다. 실제 HTTP의 정상/장애 공개 응답은 상태만 포함하고, 미사용 /api/health·보호 API는 익명 접근을 거부합니다. NC-TEST-001은 feature/30에서 해소했으며 main 미반영입니다.

정책 원문은 승인된 버전만 DB에 보존하며 공개 응답에서 승인자·회원 동의 기록을
제외합니다. 정책 본문은 텍스트로 렌더링합니다. 가입은 현재 게시 집합의 잠금 아래
문서 버전·필수 동의·이메일 선택 일치를 검증하고 기본 비활성입니다.
[정책 운영 절차](../runbooks/service-policy.md).

## 비공개 문의 사진

[문의 사진 계약](../product-specs/customer-support-prd.md)에 따라 서버가 MIME과 서명·화소 수를 검사하고 재인코딩한 바이트만 저장한다. 원본 해시는 제출 비교에만 사용한다. 파일명·사진·해시는 로그나 알림에 넣지 않는다. 공개 상품 이미지 경로와 분리하고 조회마다 회원 소유권 또는 현재 DB 운영 권한을 확인한다. 백업에도 사진이 포함되므로 개인정보 보관·접근·파기 기준을 함께 적용한다.
