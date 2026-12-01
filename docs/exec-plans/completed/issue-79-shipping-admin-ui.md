# 이슈 #79 · 배송 운영 화면 Tabler 적용

상태: 완료 · 로컬 구현과 배송 검증 · `feature/79`

## 목표

배송 운영자가 표에서 주문을 찾고 상세 패널에서 기존 출고 작업을 수행합니다.

## 하지 않는 일

[배송 운영 UI PRD](../../product-specs/shipping-admin-ui-prd.md)와 [이슈 #79](https://github.com/JooonWooKim/nanacocoa-service/issues/79)의 범위로 진행합니다. 재고 화면과 배송 서버 계약은 기존 범위를 따릅니다.

## 현재 증거

- 최신 원격 main `5e929fc`에서 별도 worktree를 준비했습니다.

## 결정

- Tabler v1.7.5 배포 자산과 MIT 라이선스를 저장하고 배송 운영 화면에서 로드합니다.
- 상세 패널은 기본 HTML dialog로 열어 포커스와 키보드 모달 동작을 브라우저에서 처리합니다.

## 작업 분해

- [x] 이슈 및 격리 브랜치 준비
- [x] 가상 주문으로 기존 화면과 Tabler 시안 구성
- [x] 배송 API 연결과 화면 검증
- [x] 집중 테스트와 하네스 실행, 출시 PRD 갱신

## 진행 상황

- 2026-11-30: 작업 브랜치 준비, Tabler 적용, 브라우저 시안과 배송 집중 테스트를 확인했습니다.

- 2026-11-30: 합성 주문으로 저장 충돌 후 재조회, 출고, 송장 정정, 배송 완료 및 권한 거부를 확인했습니다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `./gradlew test --tests '*InventoryIntegrationTest.shipping*' --tests '*InventoryIntegrationTest.oldOrdersRequireVerifiedShippingEvidence'` | PASS | 배송 수명주기·권한, 경합, 과거 주문의 출고 근거 검증 통과 |

| `Chrome 합성 주문 검증` | PASS | 데스크톱 1360px·모바일 390px, 전후 캡처 및 저장·접근 제어·키보드 동작 확인 |

## 위험과 롤백

권한 확인이 실패하면 상세 개인정보와 목록을 화면에서 지웁니다. 변경 이력은 기존 서버 API로 기록합니다. 롤백은 운영 화면과 Tabler 자산 변경을 되돌리는 방식으로 처리합니다.


## 미해결 항목

- 코드 리뷰와 원격 main 반영, 운영 환경 인수는 별도입니다.

## 완료 조건

배송 집중 테스트와 합성 데이터 브라우저 검증 결과를 기록하고, 출시 PRD에 반영했습니다.
