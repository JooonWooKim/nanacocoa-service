# 자동 생성 저장소 지도

상태: 자동 생성
원본: Java 소스·테스트 경로, resource, script, root build·배포 파일
재생성: `./scripts/harness generate-docs`

이 파일을 직접 수정하지 않습니다. docs 검사가 현재 소스 입력과 비교합니다.

## 목록

| 영역 | Java 파일 | 주요 역할 |
| --- | ---: | --- |
| `cart` | 14 | 분류되지 않은 최상위 패키지, ARCHITECTURE.md에 기록 필요 |
| `common` | 15 | 공통 응답, 오류, 보안, 세션, 사용자 상세 |
| `member` | 29 | 식별, 회원가입, 로그인, 세션 |
| `notification` | 14 | 주문 상태 알림, 읽음, 운영자 재시도 |
| `order` | 41 | 주문, 배송, 서버 가격 계산 |
| `payment` | 37 | 승인, 취소, 락, 복구 |
| `policy` | 14 | 분류되지 않은 최상위 패키지, ARCHITECTURE.md에 기록 필요 |
| `products` | 36 | 상품 목록과 이미지 저장 |
| `recovery` | 13 | 분류되지 않은 최상위 패키지, ARCHITECTURE.md에 기록 필요 |
| `support` | 16 | 분류되지 않은 최상위 패키지, ARCHITECTURE.md에 기록 필요 |

- 주요 Java 파일: 230
- 테스트 Java 파일: 55
- Flyway 마이그레이션: 25
- 정적 자원·페이지: 65

## 주요 패키지 디렉터리

```text
src/main/java/com/nanacocoa/server
src/main/java/com/nanacocoa/server/cart
src/main/java/com/nanacocoa/server/cart/controller
src/main/java/com/nanacocoa/server/cart/dto
src/main/java/com/nanacocoa/server/cart/dto/reqeust
src/main/java/com/nanacocoa/server/cart/dto/response
src/main/java/com/nanacocoa/server/cart/entity
src/main/java/com/nanacocoa/server/cart/repository
src/main/java/com/nanacocoa/server/cart/service
src/main/java/com/nanacocoa/server/common
src/main/java/com/nanacocoa/server/common/exception
src/main/java/com/nanacocoa/server/common/observability
src/main/java/com/nanacocoa/server/common/response
src/main/java/com/nanacocoa/server/common/security
src/main/java/com/nanacocoa/server/common/security/config
src/main/java/com/nanacocoa/server/common/session
src/main/java/com/nanacocoa/server/common/userdetails
src/main/java/com/nanacocoa/server/member
src/main/java/com/nanacocoa/server/member/config
src/main/java/com/nanacocoa/server/member/controller
src/main/java/com/nanacocoa/server/member/dto
src/main/java/com/nanacocoa/server/member/dto/reqeust
src/main/java/com/nanacocoa/server/member/dto/response
src/main/java/com/nanacocoa/server/member/entity
src/main/java/com/nanacocoa/server/member/repository
src/main/java/com/nanacocoa/server/member/service
src/main/java/com/nanacocoa/server/notification
src/main/java/com/nanacocoa/server/notification/controller
src/main/java/com/nanacocoa/server/notification/dto
src/main/java/com/nanacocoa/server/notification/dto/response
src/main/java/com/nanacocoa/server/notification/entity
src/main/java/com/nanacocoa/server/notification/repository
src/main/java/com/nanacocoa/server/notification/service
src/main/java/com/nanacocoa/server/order
src/main/java/com/nanacocoa/server/order/config
src/main/java/com/nanacocoa/server/order/controller
src/main/java/com/nanacocoa/server/order/dto
src/main/java/com/nanacocoa/server/order/dto/reqeust
src/main/java/com/nanacocoa/server/order/dto/response
src/main/java/com/nanacocoa/server/order/entity
src/main/java/com/nanacocoa/server/order/repository
src/main/java/com/nanacocoa/server/order/service
src/main/java/com/nanacocoa/server/payment
src/main/java/com/nanacocoa/server/payment/config
src/main/java/com/nanacocoa/server/payment/controller
src/main/java/com/nanacocoa/server/payment/dto
src/main/java/com/nanacocoa/server/payment/dto/reqeust
src/main/java/com/nanacocoa/server/payment/dto/response
src/main/java/com/nanacocoa/server/payment/entity
src/main/java/com/nanacocoa/server/payment/facade
src/main/java/com/nanacocoa/server/payment/lock
src/main/java/com/nanacocoa/server/payment/pg
src/main/java/com/nanacocoa/server/payment/repository
src/main/java/com/nanacocoa/server/payment/service
src/main/java/com/nanacocoa/server/policy
src/main/java/com/nanacocoa/server/policy/config
src/main/java/com/nanacocoa/server/policy/controller
src/main/java/com/nanacocoa/server/policy/dto
src/main/java/com/nanacocoa/server/policy/dto/reqeust
src/main/java/com/nanacocoa/server/policy/dto/response
src/main/java/com/nanacocoa/server/policy/entity
src/main/java/com/nanacocoa/server/policy/repository
src/main/java/com/nanacocoa/server/policy/service
src/main/java/com/nanacocoa/server/policy/tools
src/main/java/com/nanacocoa/server/products
src/main/java/com/nanacocoa/server/products/config
src/main/java/com/nanacocoa/server/products/controller
src/main/java/com/nanacocoa/server/products/dto
src/main/java/com/nanacocoa/server/products/dto/reqeust
src/main/java/com/nanacocoa/server/products/dto/response
src/main/java/com/nanacocoa/server/products/entity
src/main/java/com/nanacocoa/server/products/repository
src/main/java/com/nanacocoa/server/products/service
src/main/java/com/nanacocoa/server/products/storage
src/main/java/com/nanacocoa/server/recovery
src/main/java/com/nanacocoa/server/recovery/config
src/main/java/com/nanacocoa/server/recovery/controller
src/main/java/com/nanacocoa/server/recovery/dto
src/main/java/com/nanacocoa/server/recovery/dto/reqeust
src/main/java/com/nanacocoa/server/recovery/entity
src/main/java/com/nanacocoa/server/recovery/mail
src/main/java/com/nanacocoa/server/recovery/repository
src/main/java/com/nanacocoa/server/recovery/service
src/main/java/com/nanacocoa/server/support
src/main/java/com/nanacocoa/server/support/controller
src/main/java/com/nanacocoa/server/support/dto
src/main/java/com/nanacocoa/server/support/dto/reqeust
src/main/java/com/nanacocoa/server/support/dto/response
src/main/java/com/nanacocoa/server/support/entity
src/main/java/com/nanacocoa/server/support/repository
src/main/java/com/nanacocoa/server/support/service
```

## 테스트 클래스

```text
src/test/java/com/nanacocoa/server/CsrfRequests.java
src/test/java/com/nanacocoa/server/HealthContractHttpTest.java
src/test/java/com/nanacocoa/server/NanacocoaServerApplicationTests.java
src/test/java/com/nanacocoa/server/SessionSecurityHttpTest.java
src/test/java/com/nanacocoa/server/cart/CartIntegrationTest.java
src/test/java/com/nanacocoa/server/common/observability/IncidentTraceTest.java
src/test/java/com/nanacocoa/server/common/session/ProfileVerificationSessionTest.java
src/test/java/com/nanacocoa/server/e2e/CommerceE2eServer.java
src/test/java/com/nanacocoa/server/e2e/RecoveryE2eServer.java
src/test/java/com/nanacocoa/server/member/LoginFailureIntegrationTest.java
src/test/java/com/nanacocoa/server/member/LoginFailureTest.java
src/test/java/com/nanacocoa/server/member/MemberApiIntegrationTest.java
src/test/java/com/nanacocoa/server/member/MemberConcurrencyIntegrationTest.java
src/test/java/com/nanacocoa/server/member/ShippingAddressIntegrationTest.java
src/test/java/com/nanacocoa/server/member/service/MemberServiceTest.java
src/test/java/com/nanacocoa/server/member/service/UserDetailsServiceImplTest.java
src/test/java/com/nanacocoa/server/migration/CustomerSupportMigrationTest.java
src/test/java/com/nanacocoa/server/migration/FilePolicyConsentMigrationTest.java
src/test/java/com/nanacocoa/server/migration/FlywayMigrationTest.java
src/test/java/com/nanacocoa/server/migration/JpaSchemaValidationTest.java
src/test/java/com/nanacocoa/server/migration/OrderNotificationMigrationTest.java
src/test/java/com/nanacocoa/server/migration/ProductDiscoveryMigrationTest.java
src/test/java/com/nanacocoa/server/migration/RecoveryMigrationTest.java
src/test/java/com/nanacocoa/server/migration/RestockNotificationMigrationTest.java
src/test/java/com/nanacocoa/server/migration/SupportFollowUpMigrationTest.java
src/test/java/com/nanacocoa/server/migration/SupportReplyNotificationMigrationTest.java
src/test/java/com/nanacocoa/server/notification/OrderNotificationIntegrationTest.java
src/test/java/com/nanacocoa/server/notification/RestockNotificationIntegrationTest.java
src/test/java/com/nanacocoa/server/order/config/CheckoutShippingPropertiesTest.java
src/test/java/com/nanacocoa/server/order/entity/OrderReservationTest.java
src/test/java/com/nanacocoa/server/order/inventory/InventoryIntegrationTest.java
src/test/java/com/nanacocoa/server/order/inventory/PaymentOperationsIntegrationTest.java
src/test/java/com/nanacocoa/server/order/inventory/ReturnRequestIntegrationTest.java
src/test/java/com/nanacocoa/server/order/service/OrderServiceTest.java
src/test/java/com/nanacocoa/server/payment/config/PaymentLockConfigTest.java
src/test/java/com/nanacocoa/server/payment/config/TossPaymentsConfigTest.java
src/test/java/com/nanacocoa/server/payment/controller/PaymentClientConfigControllerTest.java
src/test/java/com/nanacocoa/server/payment/controller/PaymentControllerTest.java
src/test/java/com/nanacocoa/server/payment/facade/PaymentFacadeTest.java
src/test/java/com/nanacocoa/server/payment/lock/PaymentLockManagerTest.java
src/test/java/com/nanacocoa/server/payment/pg/TossPaymentsRestClientTest.java
src/test/java/com/nanacocoa/server/payment/service/PaymentClientConfigServiceTest.java
src/test/java/com/nanacocoa/server/payment/service/PaymentRecoveryServiceTest.java
src/test/java/com/nanacocoa/server/payment/service/PaymentStateTest.java
src/test/java/com/nanacocoa/server/payment/service/PaymentTransactionalServiceTest.java
src/test/java/com/nanacocoa/server/policy/PolicyIntegrationTest.java
src/test/java/com/nanacocoa/server/policy/PolicyTestFixtures.java
src/test/java/com/nanacocoa/server/policy/tools/PolicyReleaseCheckTest.java
src/test/java/com/nanacocoa/server/products/ProductDiscoveryIntegrationTest.java
src/test/java/com/nanacocoa/server/products/service/ProductsServiceTest.java
src/test/java/com/nanacocoa/server/products/storage/LocalProductImageStorageTest.java
src/test/java/com/nanacocoa/server/products/storage/S3ProductImageStorageTest.java
src/test/java/com/nanacocoa/server/recovery/RecoveryIntegrationTest.java
src/test/java/com/nanacocoa/server/recovery/config/RecoveryMailTest.java
src/test/java/com/nanacocoa/server/support/CustomerSupportIntegrationTest.java
```

## 운영 진입점

- 빌드: `./gradlew`, `build.gradle`
- 하네스: `./scripts/harness`
- 로컬 스택: `deploy/templates/compose.template.yml`, `deploy/templates/Dockerfile.template`
- 공통 설정 초기화: `scripts/setup-release-config.sh`
- 환경 초기화: `scripts/init-env.sh`
- 실행 환경 설정 템플릿: `deploy/templates/application.template.yml`
- 지식 root: `AGENTS.md`, `ARCHITECTURE.md`, `docs/`
