# 첫 판매 공개 경로 점검 PRD

상태는 로컬 구현·검증 완료, 원격 main 반영 대기다. [이슈 #116](https://github.com/JooonWooKim/nanacocoa-service/issues/116) · `feature/116` → `origin/feature/116`

## 목표

정책·배송비 사전검사를 거친 후보에서 운영 담당자가 구매자에게 보이는 공개 경로를 확인한다. P0 첫 판매 인수 작업이며 기준은 원격 main `ad22943342429bf00f220479ba7e2ee284d59868`이다.

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 공개 경로 | 상태 확인, 상품 카테고리·목록·상세, 정책 목록을 읽기 전용으로 확인 | 구매자 상품 화면이 함께 읽는 카테고리를 포함해 필수 경로의 상태 및 응답 형식 오류를 구분 |
| 기대 상태 대조 | 운영자가 지정한 상품 ID의 공개 판매 상태와 정책 리비전·가입 가능 여부를 비교 | 품절·판매 중지와 가입 비활성을 기대값과 구분하고 불일치를 보고 |
| 검증 결과 | 지정한 대상만 대상으로 하는 하네스 명령과 비식별 결과 | 리다이렉트를 따라가지 않고 응답 본문·고객·자격 정보를 출력하지 않음 |

## 실행 계약

```sh
./scripts/harness public-path-check --base-url "$PUBLIC_TARGET_ORIGIN" \
  --product-id "$APPROVED_PRODUCT_ID" --expected-availability ON_SALE \
  --expected-policy-revision "$APPROVED_POLICY_REVISION" --expected-signup-ready true \
  --expected-order-intake true --expected-payment-configured true
```

출시 담당자는 승인된 상품 ID와 대상의 기대 상태를 입력한다. 판매 상태는 `ON_SALE`, `SOLD_OUT`, `STOPPED`, 가입·주문 접수·결제 설정 여부는 각각 `true` 또는 `false`를 받는다. 판매 공개 전에는 주문 접수와 결제 설정에 `true`를 사용한다. 접수 중지 또는 결제 비활성 리허설에서는 해당 옵션에 `false`를 사용한다. 비공개 리허설에서는 정책 리비전 `0`과 가입 `false`를 대조할 수 있다. 주소는 HTTPS 원점만 받으며 합성 환경은 숫자 루프백의 HTTP를 허용한다.

상태 확인, 카테고리, 상품 검색 첫 페이지, 지정 상품 상세, 정책 목록을 GET 한다. 지정 상품이 첫 페이지에 있으면 목록과 상세의 판매 상태를 각각 비교한다. 판매 중을 기대할 때 빈 상품 목록은 실패다. 제품 식별자나 정책 원문 대신 고정 사유 코드와 확인한 판매 상태·리비전·가입 가능 여부만 JSON에 담는다. 요청은 5초 제한, 응답은 최대 2 MiB이며 리다이렉트·프록시·쿠키·인증 헤더를 사용하지 않는다.

`--expected-order-intake`를 지정하면 `GET /api/orders/intake-status`의 `data.acceptingNewOrders`의 대조 결과를 `ORDER_INTAKE`로 보고한다. `--expected-payment-configured`를 지정하면 `GET /api/payments/checkout-status`의 `data.paymentConfigured`의 대조 결과를 `PAYMENT_CONFIGURATION`으로 보고한다. 각 항목은 기대한 Boolean과 일치해야 통과하며 고정 판정과 사유 코드만 출력한다. 두 옵션은 함께 사용할 수 있다. 둘 다 생략하면 기존 다섯 경로만 점검한다. [주문 접수 상태 점검](first-sale-public-order-intake-check-prd.md) · [결제 설정 상태 점검](first-sale-payment-configuration-check-prd.md)

| 결과 | 종료 코드 | 판정 기준 |
| --- | --- | --- |
| PASS | 0 | 모든 경로가 응답하고 기대 상태와 일치 |
| FAIL | 1 | 불일치, 경로 누락, 인증 요구, 리다이렉트, 잘못된 응답 또는 입력 |
| BLOCKED | 2 | 실패 항목 없이 입력 누락, 일시 HTTP 장애, 연결 실패 또는 요청 시간 초과 |

## 검증

임시 루프백 서버로 정상, 일시 장애, 누락, 판매 상태·정책 리비전 불일치, 리다이렉트 차단 및 비식별 출력을 검증한다. 결과는 운영 대상 인수 참고 자료로 보관한다. 실제 승인·환불 검증과 운영 배포 승인은 기존 절차를 따른다.

2026-12-07에 합성 HTTP 테스트 12개를 통과했다. 격리 Spring 앱에서 공개 경로 5개가 통과했고, 정책 리비전 불일치와 상품 누락을 각각 실패로 확인했다. 전체 하네스는 기존 구조·보안 예외로 `BASELINED`다. [구현 및 검증 기록](../exec-plans/completed/first-sale-public-path-check-implementation.md)

[출시 PRD](commerce-launch-prd.md) · [운영 사전점검](production-release-preflight-prd.md)
