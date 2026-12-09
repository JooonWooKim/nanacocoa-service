# 첫 판매 공개 경로의 신규 주문 접수 상태 점검 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 로컬 구현·검증 완료 · `main` 반영 대기 |
| 우선순위 | P0 · 첫 판매 구매 가능 여부 |
| 기준 | 원격 `main` `6b05a57f6c06afbfb5acc6b38476be887b5ac28f` |
| 작업 | [이슈 #131](https://github.com/JooonWooKim/nanacocoa-service/issues/131) · `feature/131` → `origin/feature/131` |
| 대상 | 제한 실구매와 공개 전 구매 경로를 확인하는 운영 담당자 |

## 목표

상품이 판매 중이고 가입이 가능해도 신규 주문 접수가 중지되어 있으면 공개 구매 점검에서 발견한다. 반대로 접수 중지 리허설에서는 고객에게 중지 상태가 보이는지 확인한다. 기존 공개 경로 점검, 접수 제어와 공개 상태 API가 선행 조건이며 원격 main에 반영됐다. [공개 경로 점검 #117](https://github.com/JooonWooKim/nanacocoa-service/pull/117) · [주문 접수 제어 #126](https://github.com/JooonWooKim/nanacocoa-service/pull/126) · [공개 상태 API #128](https://github.com/JooonWooKim/nanacocoa-service/pull/128)

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 기대값 입력 | 기존 `public-path-check`에 `--expected-order-intake true\|false` 옵션을 추가한다. | `true`는 공개 구매, `false`는 접수 중지 확인에 사용한다. 옵션이 없으면 기존 5개 요청과 결과 계약을 유지한다. 허용 값 이외 입력은 HTTP 요청 전에 거부한다. |
| 공개 접수 상태 대조 | 옵션 지정 시 `GET /api/orders/intake-status`의 `data.acceptingNewOrders` Boolean을 기대값과 비교한다. | 일치하면 PASS, 불일치와 JSON 구조·자료형 오류는 FAIL이다. 타임아웃과 일시 HTTP 장애는 다른 공개 경로와 같은 기준으로 BLOCKED 처리한다. |
| 운영 절차와 검증 | 공개 전 실행은 `true`, 접수 중지 리허설은 `false`를 사용하도록 기존 명령 예시를 갱신한다. | 합성 HTTP에서 기존 호출 호환, 두 상태 일치, 상태 불일치, 오류, 비식별 출력을 확인한다. 격리 앱의 열림과 중지 상태로 명령을 각각 검증한다. |

## 실행 계약

기존 `public-path-check`의 주소 검증, 시간·응답 크기 상한, GET 전용, 리다이렉트 미추적과 비인증 연결을 재사용한다. 접수 상태 검사는 옵션을 지정한 경우에만 기존 JSON의 별도 점검 항목으로 보고한다. 해당 항목에는 고정 ID, 판정과 사유 코드를 쓰고 응답 본문이나 자격 정보는 출력하지 않는다. 다른 필수 경로에서 FAIL이 발생하면 일시 장애에 따른 BLOCKED보다 우선한다. 기존 종료 코드 `0/1/2`를 따른다. [공개 점검 실행 계약](first-sale-public-path-check-prd.md)

상품 상세와 장바구니는 기존 접수 상태 API와 안내를 계속 사용한다. 이 작업은 운영 점검 명령과 절차에 적용된다. 실제 주문 생성이나 결제, 접수 플래그 설정 변경은 운영 담당자의 기존 절차에 따른다. 최종 후보에서 실제 인수에 사용할 값과 승인된 운영 대상은 담당자가 확정한다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md) · [출시 PRD](commerce-launch-prd.md)

## 검증 결과

- 합성 HTTP 테스트 17개가 통과했다. 옵션 생략 시 기존 다섯 요청을 유지하며 잘못된 옵션 값은 요청 전에 거부했다. 상태 일치·불일치, 잘못된 Boolean, 일시 장애·타임아웃, 리다이렉트 차단과 비식별 출력을 확인했다.
- 격리 Spring 앱에서 접수 가능·중지를 각각 적용했다. 기대값이 같으면 여섯 경로가 통과했고, 반대 값을 입력한 경우 다른 다섯 경로가 정상이어도 접수 상태 불일치로 실패했다. [구현·검증 기록](../exec-plans/completed/first-sale-public-order-intake-check-implementation.md)
- 승인된 운영 후보의 공개 전 확인과 중지 리허설 결과는 실제 인수 때 기록한다.
