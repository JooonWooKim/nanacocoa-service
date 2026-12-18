# 첫 판매 공개 경로와 통합 사전점검 연결 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 로컬 구현·검증 완료 · `main` 반영 대기 |
| 우선순위 | P0 · 판매 공개 전 구매 가능 여부 |
| 기준 | 원격 `main` `67cb555fecfd2f16867c7f1f6c01d186cd7112c5` |
| 작업 | [이슈 #141](https://github.com/JooonWooKim/nanacocoa-service/issues/141) · `feature/141` → `origin/feature/141` |
| 대상 | 실제 시험 주문과 판매 공개를 검토하는 운영 담당자 |

## 목표

승인된 대상에서 상품 판매·정책 게시·가입·주문 접수·결제 설정을 실시간으로 확인하고, 같은 실행에서 결제·배송·환불 증거와 배포 사전점검을 대조한다. 상품이 품절됐거나 주문 접수 또는 결제 설정이 꺼져 있으면 판매 공개용 통합 점검에서 발견한다. [통합 사전점검 #123](https://github.com/JooonWooKim/nanacocoa-service/pull/123) · [공개 경로 점검 #117](https://github.com/JooonWooKim/nanacocoa-service/pull/117) · [주문 접수 점검 #132](https://github.com/JooonWooKim/nanacocoa-service/pull/132) · [결제 설정 점검 #138](https://github.com/JooonWooKim/nanacocoa-service/pull/138)

## 작업표

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 판매 공개용 실행 | 기존 `first-sale-preflight`에 `--public-origin`, `--public-product-id`, `--public-policy-revision`을 추가한다. | 세 옵션을 함께 지정하면 승인 상품 ID와 양의 정책 리비전을 사용한다. 일부 입력만 주면 요청 없이 보류하고 잘못된 값은 거부한다. 세 옵션을 모두 생략하면 기존 파일 기반 실행 계약을 유지한다. |
| 공개 응답 대조 | 기존 `public-path-check` 조회와 검증을 재사용한다. 판매 중, 가입 가능, 신규 주문 접수 가능과 결제 설정 활성 상태를 기대한다. | 원점 한 곳의 기존 일곱 경로만 익명 GET으로 읽는다. 상품·정책 불일치나 꺼진 설정은 실패, 일시 장애는 보류로 보고한다. |
| 통합 판정과 운영 | 공개 점검 요약과 경로별 판정을 기존 통합 JSON에 추가한다. | 기존 자료 검사와 공개 점검을 모두 통과한 판매 공개용 실행만 `REVIEWABLE`이다. 오류가 있으면 FAIL을 우선한다. JSON에는 고정 ID·상태·사유 코드만 포함한다. |

## 실행 계약

```sh
./scripts/harness first-sale-preflight --preflight "$PREFLIGHT_INPUT" \
  --payment "$PAYMENT_SUMMARY" --shipping "$SHIPPING_SUMMARY" \
  --candidate "$RELEASE_CANDIDATE_SHA" --target "$RELEASE_TARGET" \
  --public-origin "$PUBLIC_TARGET_ORIGIN" --public-product-id "$APPROVED_PRODUCT_ID" \
  --public-policy-revision "$APPROVED_POLICY_REVISION"
```

출시 담당자는 대상 별칭과 원점의 매핑 및 응답을 제공하는 후보 버전을 운영 기록에서 확인한다. 공개 점검은 기존 HTTPS 원점 검증, 합성 루프백 예외, 요청 제한과 리다이렉트 미추적을 그대로 사용한다. 잘못된 옵션은 HTTP 요청 전에 검사한다. 경로별 판정에는 응답 본문, 주소, 상품 ID, 정책 리비전, 주문 참조 또는 키를 실어 보내지 않는다. 판매 공개용 실행 예시는 운영 문서에 반영하며 시험 주문 전의 단독 공개 점검도 유지한다. [공개 경로 실행 계약](first-sale-public-path-check-prd.md) · [통합 인수 실행 계약](first-sale-integrated-preflight-prd.md)

구매 화면과 서버 API는 현재 동작을 유지한다. 실제 주문·출고·결제·환불과 최종 판매 승인은 승인된 운영 절차에서 진행한다. [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md)

## 검증 결과

- 사전점검과 공개 경로 합성 테스트에서 옵션 생략 호환, 입력 누락·오류의 요청 차단, 일곱 건의 익명 GET, 공개 상태 불일치와 장애 분류, 비식별 출력을 확인했다.
- 승인된 합성 정책을 사용하는 격리 Spring에서 접수 가능 시 `REVIEWABLE`, 접수 중지 시 `FAIL`을 반환했다. [구현·검증 기록](../exec-plans/completed/first-sale-public-path-preflight-implementation.md)
- 실제 운영 대상과 승인된 시험 주문은 최종 출시 인수에서 검증한다.
