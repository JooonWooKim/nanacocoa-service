# Nanacocoa 아키텍처

상태: 2026-09-14 작업 트리 기준 검증됨
갱신 조건: 도메인, 계층 경계, 외부 연동, 영속성 모델, 인증·결제 흐름 변경

## 시스템 구성

Nanacocoa는 하나의 Spring Boot 애플리케이션에서 정적 쇼핑 페이지와 JSON
API를 제공합니다. MySQL은 영구 데이터의 기준 저장소이고, Redis는 분산
결제 락을 지원하며, Toss Payments는 결제 제공자입니다. 상품 이미지는
설정에 따라 mock, local 또는 S3를 사용합니다.

```text
브라우저
  -> Spring Security / MVC
     -> Controller
        -> Service 또는 PaymentFacade
           -> Repository -> JPA -> MySQL
           -> ProductImageStorage -> mock, local 또는 S3
           -> OrderPaymentLock -> 로컬/Redis 락
           -> TossPaymentsClient -> Toss Payments
  -> Actuator 상태 확인
```

## 도메인 지도

| 영역 | 책임 | 진입 경계 | 영속성 |
| --- | --- | --- | --- |
| `member` | 회원가입, 로그인, 세션 식별, 마이페이지 프로필·비밀번호 관리 | `AuthController` / `MemberController` | `MemberRepository` |
| `recovery` | 이메일 비밀번호 복구, DB 요청 제한, 일회용 토큰·SMTP 어댑터 | `RecoveryController` / `RecoveryService` | 복구 토큰·제한 Repository |
| `products` | 상품 목록·공개 탐색, 이미지 등록, 운영자 카테고리·재고 관리 | `ProductsController` / `ProductsService`, `ProductDiscoveryController` / `ProductDiscoveryService` | 상품·카테고리 Repository |
| `order` | 서버 가격 기반 주문과 배송 정보 | `OrderController` / `OrderService` | `OrderRepository` |
| `payment` | 승인, 취소, 멱등성, 락, 복구 | `PaymentController` / `PaymentFacade` | 결제 Repository |
| `policy` | 승인 정책 게시·원문 보존·가입 동의 | `PolicyController` / `PolicyService` | 파일 스냅샷·동의 Repository |
| `support` | 공개 FAQ, 운영자 FAQ 초안, 회원 문의·비공개 사진·선택 주문, 운영자 답변과 추가 대화 | `SupportController` / `SupportOperationsController` → `SupportService`, `FaqDraftController` → `FaqDraftService` | 검토형 FAQ 파일·`InquiryRepository`·`InquiryAttachmentRepository`·`FaqDraftRepository` |
| `notification` | 결제·출고·환불·문의 답변·재입고 알림, 회원 읽음, 운영자 재시도 | `NotificationController` → `NotificationService`, `NotificationWorker` → `NotificationPublisher` | `OrderNotificationRepository` |
| `common` | 응답, 예외, 보안, 세션, 사용자 상세, 요청 추적 | 공통 프레임워크 어댑터 | 비즈니스 도메인 import 없음 |

생성된 패키지 목록은
[docs/generated/repository-map.md](docs/generated/repository-map.md)에 있습니다.

Slack 장애 접수의 모의 구현은 루프백 HTTP 수신기와 별도 작업자로 실행합니다.
수신기는 검증된 작업을 로컬 SQLite에 저장하고, 작업자는 `incident-evidence`의
비식별 결과를 모의 스레드 회신으로 기록합니다. [Slack 검증 절차](docs/runbooks/incident-debugging.md#모의-slack-접수와-회신)

## 계층 의존 방향

정상 요청 방향은 다음과 같습니다.

```text
controller -> service/facade -> repository -> entity/database
                         \----> 제공자/저장소/락 어댑터
```

- Controller는 요청·응답 DTO, 공통 웹·보안 타입, 하나의 Service·Facade
  경계에만 의존할 수 있습니다.
- Service와 Facade는 비즈니스 동작과 트랜잭션을 조정합니다.
- Repository는 Entity와 Spring Data에만 의존합니다.
- Entity는 상태 불변식을 구현하며 웹 계층에 의존하지 않습니다.
- 응답 DTO는 Entity에서 매핑할 수 있지만 Controller가 Entity를 직접
  반환하지 않습니다.

`common.session.SessionLoginService`는 Spring Security의 `UserDetailsService`를 주입받습니다.
`member.service.UserDetailsServiceImpl`이 회원을 조회해 로그인 시점의 회원 ID, 이메일,
인증 세대만 담은 `common.userdetails.UserDetailsImpl`을 생성합니다. 관리자 권한은
필요한 서비스에서 현재 회원을 조회해 확인합니다.
NC-ARCH-001 해소 후 `harness/baselines/architecture-exceptions.txt`는 비어 있으며
새 도메인 import가 생기면 아키텍처 검사가 실패합니다.

복구의 세션 무효화는 common의 `SessionGenerationVerifier` 포트를 member Service가
구현한다. common에 새 도메인 import를 추가하지 않는다. 로그인은 회원 잠금에서
credential 검증·세대 스냅샷을 생성하고, SecurityContext 복원 뒤 필터가 매 요청마다
DB 세대를 검증한다. 복구 트랜잭션이 비밀번호·토큰 소비·세대를 함께 갱신하며 메일
전송은 토큰 발급 커밋 후 제한된 별도 스레드에서 수행한다. DB 조회 실패는 인증을
허용하지 않으며 공개 복구 API와 재설정 화면은 no-store를 적용한다.

### 기계적 강제 범위

`./scripts/harness architecture`는 고정된 파일명 목록이 아니라 모든
`@RestController`와 `JpaRepository` 선언을 찾습니다. 현재 Controller 위치,
정확히 하나의 Service·Facade import 경계, Controller의 Repository·Entity
참조와 트랜잭션 금지, Repository 패키지·인터페이스 형태, Repository의
상위 계층 import·default method 금지, 비웹 계층의 Controller import 금지,
요청 패키지 철자 일관성, 정확한 `common -> domain` 예외 집합을 강제합니다.

이는 소스 수준의 구조 검사이며 완전한 Java 의미 분석기가 아닙니다. 런타임
호출 그래프나 비즈니스 정확성을 증명하지 않으며, 해당 영역은 집중 테스트,
리뷰, 평가 카탈로그가 담당합니다.

## 트랜잭션과 데이터

- 회원·상품·주문 변경은 Service 계층 트랜잭션을 사용합니다.
- 회원 이메일은 수정 불가능한 로그인 아이디이며 이름·주소·전화번호·이메일
  수신여부 변경은 유효한 본인 확인 세션을 요구합니다. 비밀번호 변경은 현재
  비밀번호를 다시 확인합니다.
- 회원 프로필·비밀번호 변경은 동일 회원 행의 비관적 쓰기 락을 획득한 뒤 최신
  credential로 본인 확인을 검증합니다. 잠금 획득 실패는 `MEMBER_06` / HTTP 409로
  반환하며 자동 재시도 없이 DB 잠금 대기 설정을 따릅니다.
- 결제 처리는 외부 제공자 호출과 `PaymentTransactionalService`의
  `REQUIRES_NEW` 영속성 상태 전이를 분리합니다.
- `PaymentFacade`는 인증, 락, 제공자 호출, 보상, 응답 매핑을 조정합니다.
- 낙관적 버전과 멱등성 컬럼이 주문·결제 상태를 보호합니다.
- 결제·출고·환불·최초 문의 답변·추가 답변은 각 확정 트랜잭션에 UTC 시각을 남깁니다.
  알림 작업은 각 활성화 조건에 따라 커밋된 기록을 읽고 별도 트랜잭션에서
  게시합니다. 주문별 또는 문의별 이벤트 유형의 유일 제약 및 알림 행 잠금으로 중복
  게시를 막습니다.
- 재입고 신청과 게시 작업은 상품 → 신청 → 알림 순서로 잠급니다. 확정
  이벤트와 상품의 현재 판매 가능 구간을 비교하며, 예약 해제는 새 구간을
  열 수 있어도 확정 이벤트를 기록하지 않습니다.
- `PaymentRecoveryService`는 대기·불확실 상태의 제공자 결과를 조정합니다.
- `src/main/resources/db/migration`의 Flyway 파일이 운영 스키마 이력입니다.
  MySQL 프로필에서 Hibernate는 `ddl-auto=validate`를 사용합니다.
- H2 테스트 프로필은 일반 애플리케이션 테스트에서 Flyway를 비활성화하며,
  전용 마이그레이션·스키마 테스트가 운영 호환 DDL을 별도로 검증합니다.

생성된 스키마 입력은 [docs/generated/db-schema.md](docs/generated/db-schema.md)에
기록합니다. 마이그레이션 불변성은
`harness/baselines/migration-checksums.sha256`을 기준으로 검사합니다.

## 인증과 인가

Spring Security는 `SecurityConfig`에 따라 정적 자원, 인증·상품 API, 주문 생성,
Actuator health·info를 허용하며 나머지 요청은 인증된 세션이 필요합니다.
`SessionLoginService`는 Spring Security context를 HTTP 세션에 저장합니다.
상품·주문·결제 Service는 현재 DB 인가 상태가 중요한 경우 회원을 다시
조회합니다.

`/api/members/me` 조회·변경 API는 인증된 세션만 접근할 수 있습니다. 회원
프로필 Service는 세션 이메일로 회원을 다시 조회하며 비밀번호 hash는 어떤
응답에도 포함하지 않습니다. 마이페이지 진입은 `mypage-verify.html`에서 현재
비밀번호를 JSON POST `/api/members/me/verification`으로 확인한 후 허용합니다.
확인 API는 `X-Mypage-Verification: 1`을 요구하며 CORS를 허용하지 않습니다.
`ProfileVerificationSession`은 확인을 현재 세션·이메일·현재 credential hash에
10분간 결합합니다. V23부터 회원 행에 실패 횟수와 첫 실패 후 5분인 만료 시각을 저장합니다.
회원 쓰기 잠금 아래 비밀번호를 검사하고 실패 응답에도 횟수를 커밋합니다. 5회 실패하면
남은 구간 동안 해당 회원의 모든 세션에서 재시도를 차단하며 성공하면 집계를 초기화합니다.
평문 비밀번호는 세션에 저장하지 않습니다.
`MemberPageConfig`는 미확인 페이지 요청을 확인 페이지로 보내고, `MemberService`는
조회·수정·비밀번호 API의 직접 접근도 거부합니다. 로그인은 기존 확인을 지우며
로그아웃은 세션을 폐기합니다. 비밀번호 변경 후 모든 기존 확인은 무효화되지만
기존 로그인 세션은 유지합니다. 회원정보 저장은 유효한 본인 확인 세션을 사용하며
현재 비밀번호를 다시 입력하지 않습니다. 비밀번호 변경 요청의 현재 비밀번호
검증은 유지합니다.

공식 상태 확인은 기존 Actuator `GET /actuator/health`다. 익명 요청에 정상은
HTTP 200/UP, DOWN·OUT_OF_SERVICE는 HTTP 503으로 응답한다. 기본 정보 비공개
설정을 유지하며 components/details·내부 오류를 노출하지 않는다. 별도 /api/health
API와 익명 허용 항목은 없다. 기존 health 테스트 이름을 유지해 이 계약을 검증한다.
NC-TEST-001은 feature/30에서 해소했으며 main 미반영이다. 실패 기준선은 비어 있고
전체 엄격 테스트 191개·skip 0개를 확인했다. 다른 구조·보안 부채는 별도 유지한다.

마이페이지의 주문 내역은 `orders.html`과 인증된 `GET /api/orders`,
`GET /api/orders/{orderId}`를 사용합니다. 주문 조회는 세션 회원의 주문만
읽으며 상세에서는 주문 당시 구매·배송 정보와 저장된 결제 결과를 제공합니다.
세션 만료 후 로그인하면 허용된 주문 화면으로 돌아갑니다.
[주문 목록·상세 PRD](docs/product-specs/order-history-prd.md).

## 결제 흐름

### 브라우저 결제 요청

1. 인증된 checkout이 `/api/payments/client-config`에서 브라우저 공개용 Toss
   클라이언트 키를 조회합니다. 시크릿 키는 이 응답에 포함하지 않습니다.
2. 사용자가 토스페이 필수 약관에 동의하고 결제 버튼을 누르면 checkout은
   회원·상품별 제출 키를 탭에 보관하고 서버 가격으로 주문을 생성합니다.
   응답을 잃으면 본인의 제출 결과를 먼저 조회합니다. 저장된 주문을 찾으면
   현재 예약 상태를 확인한 뒤 구매자가 결제를 계속할 수 있습니다.
3. 브라우저가 서버의 `orderId`와 `totalAmount`로 Toss Payments V2의 토스페이
   직접 결제를 요청합니다. 다른 표시 결제수단은 준비 중이며 요청을 만들지
   않습니다.
4. 성공 redirect의 `paymentKey`, `orderId`, `amount`가 저장된 요청 문맥과
   일치할 때만 기존 승인 API를 호출합니다. 대기 응답은 자동 polling하지 않고
   사용자가 결제 조회를 한 번씩 실행합니다.
5. 동일한 성공 callback의 승인 재호출은 기존 멱등성 키를 유지하고, 실패가
   확정된 뒤 새 Toss 인증을 시작할 때는 새 멱등성 키로 요청 문맥을 갱신합니다.

### 승인

1. `PaymentController`가 요청과 principal을 검증합니다.
2. `PaymentFacade`가 주문 범위 락을 획득합니다.
3. `PaymentTransactionalService`가 소유권, 금액, 상태, fingerprint, 멱등성
   키를 검증한 뒤 대기 중 시도를 저장합니다.
4. 초기 트랜잭션 밖에서 `TossPaymentsClient`를 호출합니다.
5. 새 트랜잭션이 승인, 확정 실패, 불확실 상태 또는 보상을 기록합니다.

### 취소와 복구

취소는 별도의 취소 Entity와 멱등성 키를 사용합니다. 불확실한 결과는 재시도
메타데이터를 유지합니다. `PaymentRecoveryService`는 동일한 주문 락 아래에서
권위 있는 제공자 조회·재시도를 수행하고 Entity 상태 전이 메서드로만 상태를
변경합니다.

평가 카탈로그는 이러한 위험을 기존 테스트에 연결합니다.
[docs/product-specs/evaluation-catalog.md](docs/product-specs/evaluation-catalog.md).

## 미확정 거래 운영

`PaymentOperationsController → PaymentOperationsService`는 관리자 미확정 승인·보상·취소
목록과 상세, 개별 복구를 제공한다. 현재 DB 관리자 권한을 매 요청 확인하며
`PaymentOperationsQueryService`는 기존 Repository의 UNION ALL 조회로 페이지를 읽는다.
운영 현황은 전체 미확정 거래 집계와 조회 조건에 맞는 페이지를 한 읽기 스냅샷에서
반환한다. 복구 시각 분류와 지연 계산에는 같은 시각을 적용한다.
DTO는 키·개인정보·외부 오류 원문을 제외한다. 조회는 PG를 호출하지 않는다.

수동 복구는 결제 활성화가 필요하지만 자동 복구 플래그와 독립적이다.
기존 주문 락 안에서 최신 상태와 재시도 시각을 확인하며 자동 복구도 같은 검증을
사용한다. 확정된 대상은 외부 호출 없이 반환하고 미래·누락 재시도 시각은 수동
요청을 409로 보류한다. PG 호출 중 DB 트랜잭션을 유지하지 않는다. 승인·취소·보상
완료는 결제 키·주문 번호·금액 검증 후 기존 트랜잭션과 재고 흐름을 따른다.
[미확정 결제·환불 운영 PRD](docs/product-specs/payment-operations-prd.md).
복구 시도는 주문 락과 재시도 시각 검사를 통과한 뒤 Micrometer 타이머로 기록한다.
지표는 작업 종류·실행 경로·결과로 구분하며, 운영자는 명시적으로 활성화한 로컬 JMX에서 조회한다.
[복구 결과 지표 PRD](docs/product-specs/payment-recovery-metrics-prd.md).

## 재고·품절 및 주문 만료

공개 상품 응답은 판매 상태만 제공하고 수량·버전은 관리자 전용 재고 API로만 조회합니다. 상품의 판매 가능 수량과 예약 수량을 분리하며 `Products`의 `stockVersion`과 DB 비관적 쓰기 잠금으로 보호합니다. 주문 생성은 상품 ID 순서로 잠금을 획득하여 재고를 확보합니다. 결제 완료·확정 실패·보상은 `OrderInventoryService`를 통해 예약을 판매 확정하거나 해제하며 주문·결제·재고를 같은 트랜잭션에 반영합니다.

주문 생성은 회원 행을 먼저 잠그고 V7의 회원별 고유 제출 키로 기존 주문을
조회합니다. 같은 제출은 최초 주문과 당시 금액을 반환합니다. 새 주문만 상품
잠금 단계에 진입하며 키·주문·품목·최초 예약을 같은 트랜잭션에 저장합니다.
[주문 제출 멱등성 PRD](docs/product-specs/order-submission-idempotency-prd.md)

주문 행 잠금이 승인 시작·미결제 취소·15분 만료를 직렬화합니다. 결제 결과가 불확실한 `PAYMENT_PENDING`은 만료로 재고를 해제하지 않습니다. 판매 후 취소는 운영자 검수 재입고를 요구합니다. 잠금 쿼리는 관련 없는 회원 행까지 잠그지 않으며, 결제/취소 완료도 주문 잠금을 명시적으로 획득합니다. 상품 잠금은 항상 ID 순서입니다.

관리자 수동 조정은 상품 행 락 안에서 이전값과 변경값을 확인하고 V21의 이력 테이블에 함께 저장합니다.
관리자 이력 조회에서 담당자 내부 ID와 조정 시각을 반환합니다.

V5의 기존 상품은 0개·판매 중지, 기존 주문은 `LEGACY`로 이행하며 신규 승인과 자동 재입고를 제한합니다. 관리자 권한과 재고 버전을 검증하는 API·UI 및 상세 정책은 [재고 운영 절차](docs/runbooks/inventory.md)에 있습니다.

## 배송 관리

`ShippingController → ShippingService`는 관리자 배송 목록·상세와 상태 변경을 제공합니다.
구매자는 기존 주문 상세의 `shipping`에서 최신 배송 정보만 확인합니다. V6는 주문별 배송
레코드·변경 이력을 추가하고 기존 주문을 배송 확인 대상으로 표시합니다.

배송 상태 변경과 결제 취소 시작은 같은 주문 행 잠금을 사용하고, 잠금을 얻은 후
확정된 배송·결제 상태를 기준으로 처리합니다. 취소 준비는 결제 행, 주문 행 순서로 잠급니다.
배송 변경은 주문 행만 잠그며 결제 상태는 커밋된 데이터를 읽습니다. 배송 상태와 요청 키를
포함한 변경 이력은 같은 트랜잭션에 저장합니다. 모든 브라우저 상태 변경 요청에 세션 CSRF 보호를 적용합니다.
로그인 성공 시 세션 ID와 토큰을 갱신하며, POST 로그아웃으로 세션을 폐기합니다.
토큰 전달과 화면 복구 계약은 [세션 보안 PRD](docs/product-specs/session-security-prd.md)를 참고합니다.
[배송 운영 절차](docs/runbooks/shipping.md)

## 취소·반품·환불 신청

`ReturnRequestController / ReturnOperationsController -> ReturnRequestFacade -> ReturnRequestService`는
본인 신청과 관리자 승인·회수·검수·환불·재입고를 제공한다. V8의 신청·작업 이력과
활성 주문별 unique 제약, 주문 행 잠금과 명시적 revision이 중복·동시 수정을 제어한다.
신청 상태와 연결된 결제 취소·재입고 상태를 분리하며 운영 메모는 구매자에게 제공하지 않는다.

출고 전 취소 접수와 출고는 같은 주문 잠금에서 직렬화하고 진행 신청은 출고를 보류한다.
환불은 기존 주문 결제 락 아래 결제 행 -> 주문 행 순서로 준비한다. 승인된 신청의 작업 이력과
기존 취소 거래를 같은 트랜잭션에서 연결한 뒤 기존 PaymentFacade의 PG 실행·실패·복구를 사용한다.
PG 호출 동안 DB 트랜잭션을 유지하지 않으며 기존 복구 결과를 연결된 거래에서 조회한다.
새 직접 결제 취소는 신청을 요구하고 이미 접수한 취소의 재전송·복구는 유지한다.

`returns.policy`는 기본 비활성이며 승인 정보·버전·고객 안내·기간·처리 조건이 모두 있어야
신규 신청·운영 처리를 허용한다. 조회·기존 미확정 결제 복구는 이 설정과 독립적이다.
전체 취소 확정과 적합 검수 뒤 기존 재입고를 사용하며 직접 API도 같은 조건을 검증한다.
[취소·반품 PRD](docs/product-specs/cancellation-return-prd.md),
[운영 절차](docs/runbooks/returns.md).

## 서비스 정책과 가입 동의

`PolicyController -> PolicyService`는 시작 시 적재한 파일 스냅샷으로 현재 목록과 과거
원문을 공개한다. `PolicyCatalogLoader -> PolicyFileStore`가 classpath 카탈로그의
현재/과거 버전을 검증하고 메모리에 고정하며 문서·게시 DB 조회나 잠금을 사용하지 않는다.
실행 중 재적재는 없고 파일 변경은 재시작으로 반영한다. 버전 불변성과 revision 증가,
과거 원문 포함은 배포 전 파일 대조 도구로 검사하고 서로 다른 버전의 혼합 배포를 금지한다.

가입은 `AuthController -> AuthService -> PolicyService -> MemberPolicyConsentRepository`에서
고정된 파일 버전과 필수·선택 동의를 검증하고 회원·코드·버전·해시·결과·시각을 한
트랜잭션으로 저장한다. V10은 기존 동의의 식별자·해시를 이행하고 기존 문서 FK와
V9 테이블을 보존한다. 신규 이력은 문서 FK를 만들지 않는다.
가입 동의는 회원 수신 설정 변경과 독립된 기록이다. 기존 회원의 과거 동의를 생성하지 않는다.

신규 가입은 기본 비활성이며 승인 자료와 `POLICY_SIGNUP_ENABLED=true`가 있어야 한다.
조회·기존 회원 로그인과 실 PG·RETURN 설정은 독립적이다. 정책 화면은 원문을 일반
텍스트로 표시하고 공개 DTO에서 내부 승인 정보와 회원 이력을 제외한다.
[구현 PRD](docs/product-specs/service-policy-prd.md), [운영 절차](docs/runbooks/service-policy.md).

## 회원 배송지 주소록

`ShippingAddressController -> ShippingAddressService -> ShippingAddress*Repository`는 로그인한
본인의 구조화된 주소록을 제공한다. 프로필 본인 확인과 저장 주소는 독립적이며 기존
Member.address를 자동 이행/동기화하지 않는다. 변경은 회원 쓰기 잠금 아래 주소록 revision과
항목 version을 검사한다. 기본값은 회원별 단일 포인터이며 V12의 복합 FK가 타인 주소 지정을 막는다.
등록 요청 키와 정규화 입력 hash는 재전송을 한 번만 반영하고 삭제 후 재전송도 재등록하지 않는다.

checkout은 기존 주문 제출 결과 조회를 우선하며 신규 미편집 배송 정보에만 기본값을 한 번
입력한다. 사용자 편집·지연 응답·접수된 주문은 덮어쓰지 않는다. 주문 API는 최종 배송 값을
기존 주문 스냅샷에 저장하므로 주소록 수정·삭제가 과거 주문을 바꾸지 않는다.
[배송지 PRD](docs/product-specs/shipping-address-prd.md), [운영 절차](docs/runbooks/shipping-addresses.md).

## 회원 장바구니와 선택 주문

`CartController -> CartService -> CartItemRepository/CartAdditionRepository`는 본인 저장·수정·삭제를
제공한다. 회원 행 잠금이 담기 요청 키와 동일 상품 생성을 직렬화하고 항목 버전이 동시 수정을
거부한다. 담기는 재고를 예약하지 않는다. 주문 생성은 기존 회원·상품 잠금 뒤
`CartCheckoutService`에서 선택 항목·버전·수량·확인 가격을 검증하고 주문 연결을 저장한다.
기존 제출 키 조회가 장바구니 재검증보다 먼저 수행되어 정리 후에도 최초 주문을 재조회한다.

승인 완료 트랜잭션은 `CartCheckout`을 READY로 표시한다. `CartCleanupWorker`는 커밋 후
별도 트랜잭션의 `CartCleanupService`로 정리하고 실패를 결제 보상 경로에 전파하지 않는다.
30초/100개 DB 전용 재처리는 PG 복구 활성화와 독립적이며 외부 호출이 없다.
정리는 주문→연결→항목 ID 순 잠금이며 회원·상품을 잠그지 않는다. 항목 ID·버전이 다른
후속 변경은 보존하고 각 결과와 DONE을 원자적으로 저장한다. V11은 기존 데이터와 스키마를
수정하지 않고 장바구니·요청 기록·주문 연결/정리 테이블을 추가한다.
[장바구니 PRD](docs/product-specs/cart-prd.md), [운영 절차](docs/runbooks/cart.md).

## 외부 경계

- `TossPaymentsClient`는 결제 제공자 경계입니다. 기본 어댑터는 네트워크를 사용하지
  않으며, checkout 설정과 새 승인·취소 요청은 503으로 끝납니다. 활성 운영 프로필,
  명시적 활성화 플래그와 라이브 키 유형 검증 후 공식 HTTPS API에 연결하는 어댑터를
  구성합니다. 자동 복구에는 별도 활성화 플래그도 필요합니다.
  테스트는 모의 어댑터 또는 네트워크 없는 HTTP 모의 PG를 사용합니다.
  [결제 환경 운영 절차](docs/runbooks/payment-environment.md)
- 브라우저는 Toss Payments 공식 V2 SDK를 사용합니다. 인증된
  `PaymentClientConfigController -> PaymentClientConfigService` 경계는 공개용
  클라이언트 키만 반환하며 시크릿 키는 반환하지 않습니다.
- `ProductImageStorage`는 설정에 따라 mock, local 또는 S3 동작을 선택합니다. local은 전용 호스트 경로에 쓰고 Caddy의 읽기 전용 마운트로 공개합니다.
- `OrderPaymentLock`은 로컬·Redis 락 동작을 추상화합니다.
- 비밀값은 환경 변수로만 주입하며 소스, 증거, 로그, 생성 문서에 나타나면
  안 됩니다.

## 변경 절차

경계가 변경되면 다음을 수행합니다.

1. 이 지도와 관련 runbook·품질 문서를 갱신합니다.
2. 구조·동작 테스트를 추가하거나 갱신합니다.
3. `./scripts/harness generate-docs`로 문서를 재생성합니다.
4. `./scripts/harness check`와 관련 엄격 테스트를 실행합니다.
5. 활성 실행 계획과 품질·부채 상태를 갱신합니다.
