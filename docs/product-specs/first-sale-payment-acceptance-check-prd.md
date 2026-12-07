# 첫 판매 실결제·전체 환불 증거 대조 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 로컬 구현·검증 완료 · 원격 main 반영 대기 |
| 우선순위 | P0 · 첫 판매 인수 |
| 구현 기준 | 원격 `main` `96158976b431644578257d9a69f8d8fc8f39d378` · PR #117 |
| 작업 | [이슈 #118](https://github.com/JooonWooKim/nanacocoa-service/issues/118) · `feature/118` → `origin/feature/118` |
| 대상 | 제한 실구매를 승인하고 앱 주문 화면과 PG 거래 기록을 대조하는 결제 운영 담당자 |

## 목표

정책·배송비 검사와 공개 경로 점검 이후, 승인된 운영 상품의 시험 주문 한 건에서 실제 승인·전체 환불 결과를 대조할 수 있게 한다. 합성 자료로 대조 규칙을 먼저 검증하고, 운영 담당자는 제한 실구매를 별도 승인 후 실행한다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md) · [운영 사전점검](production-release-preflight-prd.md)

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 거래 연결 | 출시 후보 SHA·운영 대상 별칭과 비식별 시험 주문 참조를 앱·결제사·구매자 확인 자료에서 대조한다. | 후보, 대상 또는 주문이 다르면 실패로 표시한다. 필수 자료 누락은 보류한다. |
| 승인·전체 환불 | 승인한 테스트 금액, 앱 주문 총액, PG 승인액과 앱·PG 전체 환불액을 원 단위로 비교한다. | 원래 결제액과 전체 환불액이 같고 양쪽 상태가 모두 확정이면 통과한다. 미확정은 보류, 명시적인 거절·부분 환불·금액 불일치는 실패다. |
| 구매자 결과 | 주문 상세의 결제·환불 표시와 결제 완료·환불 완료 사이트 알림의 주문 연결을 입력받아 확인한다. | 같은 주문과 연결된 확인 기록이 모두 있어야 통과한다. 확인 자료 누락은 보류, 잘못된 연결 또는 표시가 확인되면 실패다. |
| 결과·운영 절차 | 로컬 하네스 명령 `payment-acceptance-check`를 등록하고 비식별 점검 결과를 출력한다. | 통과·실패·보류 종료 코드는 0·1·2다. 기존 운영 사전점검의 `PAYMENT` 증거 검토에 사용할 수 있다. |

## 실행 계약

```sh
./scripts/harness payment-acceptance-check --input "$PAYMENT_SUMMARY" \
  --candidate "$RELEASE_CANDIDATE_SHA" --target "$RELEASE_TARGET"
```

입력은 최대 64 KiB의 UTF-8 일반 JSON 파일이다. 상위의 `schemaVersion`은 정수 `1`이다. 상위와 각 `app`, `provider`, `buyer`에 `candidateCommit`(전체 SHA), `targetEnvironment`(운영 별칭), `orderRef`(비식별 시험 주문 참조)를 함께 기록한다. `orderRef`는 기존 사전점검과 같은 `ev-` 뒤 소문자 16진수 16~64자리 형식이다. PG 원장에 없는 후보 정보는 담당자가 해당 거래와 운영 대상의 연결을 확인해 기록한다.

| 위치 | 필드 및 값 |
| --- | --- |
| 상위 | `approvedTotalWon`은 제한 실구매로 승인한 양수 원 단위 총액이다. 배송비가 있으면 포함한다. |
| `app` | `orderTotalWon`은 앱이 저장한 주문 총액이다. `approval`, `refund`는 앱의 거래 확인 기록이다. |
| `provider` | `approval`, `refund`는 결제사 거래 기록에서 확인한 결과다. |
| `approval`, `refund` | 확인한 원 단위 금액은 `amountWon`으로 담는다. `approval.status`는 `CONFIRMED`, `PENDING`, `FAILED`를 쓴다. `refund.status`는 `FULL`, `PARTIAL`, `PENDING`, `FAILED`를 쓴다. 두 출처의 상태는 승인·환불을 각각 확인한 시점에서 정규화한다. |
| `buyer` | 주문 상세의 결제·환불 완료 확인은 `orderPaymentCompleted`, `orderRefundCompleted`에, 사이트 알림이 해당 주문으로 연결되는지 확인한 결과는 `paymentNoticeLinked`, `refundNoticeLinked`에 기록한다. 확인한 항목은 참 또는 거짓을 사용한다. |

확인하지 못한 필드는 생략한다. 같은 주문으로 확인될 때 확정 금액과 구매자 화면을 대조한다. 결제 또는 환불이 미확정이면 확인될 때까지 보류한다. 명시적인 거절·부분 환불·확정 금액 불일치는 실패다.

JSON 출력은 `schemaVersion`, `result`, `exitCode`, `checks`이며, 각 점검은 고정된 ID·판정·사유 코드만 담는다. 실패 항목이 있으면 FAIL, 실패 없이 증거 누락·미확정이 있으면 BLOCKED다. 승인된 장소에서 담당자가 원본과 대조하고 같은 후보의 운영 `PAYMENT` 증거를 기존 절차로 제출한다. PG 연결, 구매·환불 실행, 운영 승인 처리는 기존 절차에 둔다. [결제 운영 절차](../runbooks/payment-environment.md)

## 검증

- 배송비 포함 전체 환불, 부분·미확정 환불, 후보·대상·주문·금액 불일치, 잘못된 화면·알림 연결, 증거 누락을 포함한 합성 사례 11개가 통과했다.
- 알 수 없는 필드와 중복 JSON 키를 거부하고 원본 경로, 입력값, 주문 식별 정보가 결과와 오류에 나타나지 않음을 확인했다.
- 기존 운영 사전점검 테스트 8개가 통과했다. 전체 하네스는 `BASELINED`로 기존에 기록된 부채 대비 새 회귀가 없었다. [구현 및 검증 기록](../exec-plans/completed/first-sale-payment-acceptance-check-implementation.md)
