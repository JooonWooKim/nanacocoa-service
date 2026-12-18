# 첫 판매 통합 인수 사전점검 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 로컬 구현·검증 완료 · 원격 main 반영 대기 |
| 우선순위 | P0 · 첫 판매 인수 |
| 구현 기준 | 원격 `main` `c9124c295353f61bf94d24cd83e5c86a6f9a5e0b` · [PR #121](https://github.com/JooonWooKim/nanacocoa-service/pull/121) 병합 |
| 작업 | [이슈 #122](https://github.com/JooonWooKim/nanacocoa-service/issues/122) · `feature/122` → `origin/feature/122` |
| 대상 | 첫 판매 시험 주문의 증거를 정리하고 운영 공개를 검토하는 담당자 |

## 목표

출시 담당자는 같은 운영 후보와 대상에서 수행한 시험 주문 한 건의 결제·출고·전체 환불 기록과 운영 사전점검 자료를 한 번에 대조할 수 있다. 결제와 배송 검사를 각각 통과한 자료라도 두 시험 주문이 다르면 통합 판정은 실패다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md) · [커머스 출시 PRD](commerce-launch-prd.md)

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 출시 후보·대상 대조 | 지정한 후보 SHA·운영 대상 별칭을 운영 사전점검, 결제·전체 환불, 출고·배송 자료에서 함께 확인한다. | 자료가 모두 같은 후보와 대상이어야 한다. 알려진 불일치는 실패, 필수값 누락은 보류다. |
| 시험 주문 연결 | 결제·전체 환불과 출고·배송 안내 검사에 사용하는 비식별 `orderRef`를 비교한다. | 개별 검사를 통과했더라도 두 주문 참조가 다르면 실패한다. 주문 참조 미확인은 보류한다. |
| 최종 판정 | 기존 두 증거 검사와 운영 사전점검 여섯 항목의 판정을 재사용한다. | 두 검사 통과와 사전점검 검토 가능 조건을 모두 만족하면 `REVIEWABLE`이다. 명시적 실패가 우선하며 승인·증거 누락은 `BLOCKED`다. |
| 비식별 결과 | 읽기 전용 로컬 명령에서 점검별 상태와 고정 사유 코드를 JSON으로 출력한다. | 종료 코드 0·1·2와 JSON 판정이 일치한다. 원본 경로·비식별 주문 참조·운영 대상 등 입력값을 출력에서 제외한다. |

## 명령과 화면 동작

하네스 명령 `first-sale-preflight`를 추가한다. `--preflight`는 운영 사전점검 입력, `--payment`는 결제·전체 환불 입력, `--shipping`은 출고·배송 입력을 가리킨다. `--candidate`는 검토할 후보의 40자리 SHA, `--target`은 운영 대상 별칭이다. 기존 세 파일의 형식을 재사용하며 각각 최대 64 KiB UTF-8 일반 JSON 파일로 읽는다. 확인 담당자는 기존 구매자 주문 상세·알림함과 운영 화면에서 증거를 수집하고 로컬 명령의 결과를 출시 기록에서 확인한다. [사전점검 입력](production-release-preflight-prd.md) · [결제·전체 환불](first-sale-payment-acceptance-check-prd.md) · [출고·배송 안내](first-sale-shipping-acceptance-check-prd.md)

```sh
./scripts/harness first-sale-preflight --preflight "$PREFLIGHT_INPUT" \
  --payment "$PAYMENT_SUMMARY" --shipping "$SHIPPING_SUMMARY" \
  --candidate "$RELEASE_CANDIDATE_SHA" --target "$RELEASE_TARGET"
```

기존 세 검사에서 사용하는 형식과 판정 규칙을 공유한다. 기술 증거의 `ci`와 `isolated` 환경 규칙, `BASELINED` 승인 증거 요구 조건을 유지한다. 통합 검사는 두 증거 입력의 주문 참조를 직접 대조한다. 사전점검의 `PAYMENT` 기록과 시험 주문 원본의 연결은 담당자가 내부 기록에서 확인한다. 운영 증거 확인 시각·담당 역할·증거 ID와 최종 배포 승인 기록은 기존 절차에서 관리한다.

판매 공개용 실행에서는 `--public-origin`, `--public-product-id`, `--public-policy-revision`을 함께 지정한다. 공개 경로의 실패 또는 보류가 기존 증거 판정에 반영된다. [판매 공개용 실행 계약](first-sale-public-path-preflight-prd.md#실행-계약)

## 판정과 실패 처리

| 결과 | 종료 코드 | 조건 |
| --- | --- | --- |
| `REVIEWABLE` | 0 | 같은 후보·대상·주문으로 확인했고 결제 및 배송 검사가 모두 통과했으며 운영 사전점검의 여섯 항목이 충족됐다. |
| `FAIL` | 1 | 입력 형식 오류, 후보·대상·주문 불일치 또는 기존 검사에서 확인한 명시적 실패가 있다. 다른 입력이 누락됐어도 확인된 실패를 보고한다. |
| `BLOCKED` | 2 | 실패 없이 필수 자료·확인 결과·기준선 승인 등이 없거나 미확정이다. |

JSON은 `schemaVersion`, `result`, `exitCode`, `checks`를 제공한다. `RELEASE_IDENTITY`와 `ORDER_REFERENCE`는 공통 후보·대상과 주문 대조를 표시한다. `PREFLIGHT`는 운영 사전점검의 종합 결과이며 `PREFLIGHT_`, `PAYMENT_`, `SHIPPING_` 항목에서 세부 판정을 확인한다. 각 항목은 고정 ID·판정·사유 코드만 담는다. `REVIEWABLE` 결과를 확인한 담당자가 공개 여부를 결정한다. 명령은 로컬 자료를 읽고 배포·정책 승인·구매·환불·출고는 기존 운영 절차에서 진행한다.

## 검증

- 같은 후보·대상·주문의 여섯 항목 충족, 두 개별 검사를 통과한 다른 주문, 사전점검 후보·대상 불일치를 검증했다. 누락·미확정, 기준선 승인 유무, 입력값 비노출을 포함해 합성 테스트 10개가 통과했다.
- 기존 사전점검·증거 수집·결제·배송 회귀 39개가 통과했다. 전체 하네스는 기존 기준선을 유지한 `BASELINED`다. [구현 및 검증 기록](../exec-plans/completed/first-sale-integrated-preflight-implementation.md)

운영 인수는 판매자 승인 원문을 포함한 최종 출시 후보와 승인된 시험 주문의 자료를 확보한 뒤 진행한다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md)
