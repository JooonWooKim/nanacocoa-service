# 첫 판매 결제 설정 상태 점검 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 로컬 구현·검증 완료 · `main` 반영 대기 |
| 우선순위 | P0 · 첫 판매 결제 진입 |
| 기준 | 원격 `main` `ec97ffbab9634e180e1ded4d5e1748674a9ec033` |
| 작업 | [이슈 #137](https://github.com/JooonWooKim/nanacocoa-service/issues/137) · `feature/137` → `origin/feature/137` |
| 대상 | 제한 실구매와 판매 공개 전에 후보를 점검하는 운영 담당자 |

## 목표

상품 판매, 가입, 신규 주문 접수가 모두 열려 있어도 결제 연동이 꺼져 있으면 결제창을 열 수 없다. 현재 공개 경로 점검에서 이 상태를 확인할 수 없다. 앱이 결제 시작에 필요한 설정을 갖췄는지 거래 실행 전에 확인한다. 기존 결제 환경 분리와 선택 공개 점검 옵션을 재사용한다. [결제 환경 분리 #17](https://github.com/JooonWooKim/nanacocoa-service/pull/17) · [주문 접수 상태 점검 #132](https://github.com/JooonWooKim/nanacocoa-service/pull/132)

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 결제 설정 상태 API | `GET /api/payments/checkout-status`에서 기존 결제 설정 판단을 재사용한다. | 익명 GET은 `data.paymentConfigured` Boolean만 반환하고 캐시하지 않는다. 결제 어댑터가 비활성이거나 클라이언트 설정이 비어 있으면 `false`다. 기존 client-config는 회원 인증을 유지한다. |
| 공개 경로 점검 | 기존 `public-path-check`에 선택 옵션 `--expected-payment-configured true\|false`를 추가한다. | 판매 공개 전은 `true`, 결제 비활성 리허설은 `false`를 기대한다. 옵션 생략 시 기존 요청·출력 계약을 유지하고, 주문 접수 옵션과 함께 쓸 수 있다. |
| 운영 확인과 실패 처리 | 기존 CLI의 비식별 JSON과 종료 코드를 사용하고 결제 운영 절차에 실행 예시를 추가한다. | 일치하면 PASS, 상태 불일치와 잘못된 응답은 FAIL, 일시 장애는 기존 기준에 따라 BLOCKED다. 키, 응답 본문, 고객 정보를 출력하지 않는다. |

## API와 화면

API는 기존 `SuccessMessage`를 사용하며 `Cache-Control: no-store`를 적용한다. Spring Security의 익명 허용은 이 GET 한 경로에 한정한다. 설정 상태 확인은 기존 결제 시작 설정과 같은 서비스 판단을 사용한다. 결제 키, 운영 프로필, 결제사 주소와 오류 원문은 새 응답에 포함하지 않는다. 결제창·주문서 화면은 기존 인증된 클라이언트 설정과 오류 처리를 계속 사용한다.

이 점검은 서버의 유효 설정 여부를 확인한다. 결제사의 응답, 계정 계약과 키의 실제 유효성, 승인·환불 성공은 별도 시험 주문에서 검증한다. 점검 중 결제사 요청, 세션 발급, 주문 생성과 환불은 수행하지 않는다. [결제 환경 운영](../runbooks/payment-environment.md) · [실결제·전체 환불 인수](first-sale-payment-acceptance-check-prd.md)

## 검증 결과

- 합성 HTTP 테스트 19개가 통과했다. 주문 접수와 결제 옵션 동시 실행, 옵션 생략 호환, 불일치, 잘못된 Boolean, 연결 오류와 리다이렉트 차단을 확인했다.
- 모의 결제 어댑터를 쓰는 격리 Spring 앱에서 익명 조회는 `no-store`와 Boolean만 반환하고 세션을 생성하지 않았다. 기존 client-config 익명 조회는 401이었다. CLI에서 기대값이 일치하면 일곱 경로가 통과했고 반대 값을 지정하면 `PAYMENT_CONFIGURATION_MISMATCH`로 실패했다.
- Java 313개 테스트에서 설정 누락·비활성, 모의 활성, 익명 조회 및 기존 인증 경계를 포함해 회귀가 없었다. [구현·검증 기록](../exec-plans/completed/first-sale-payment-configuration-check-implementation.md)
- 운영 후보에서의 설정 확인과 승인된 실제 결제·환불은 첫 판매 인수 때 검증한다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md) · [출시 PRD](commerce-launch-prd.md)
