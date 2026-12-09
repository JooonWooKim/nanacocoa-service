# 첫 판매 주문 상태 알림 배포 설정 구현

상태: 완료

## 목표

공용 배포 설정으로 결제 완료·출고 완료·환불 완료 사이트 알림과 시작 시각을 제어한다. [구현 PRD](../../product-specs/first-sale-order-notifications-deployment-prd.md) · [이슈 #129](https://github.com/JooonWooKim/nanacocoa-service/issues/129)

## 하지 않는 일

실제 운영 설정 적용과 실결제는 출시 후보의 승인된 인수 절차에서 진행한다.

## 현재 증거

원격 `main` 기준 `d17c364`의 주문 알림 작업자 설정 두 개를 `feature/129`의 공용 배포 템플릿에 연결했다.

## 결정

Compose와 앱 설정에서 기존 작업자의 두 속성을 연결한다. 빈 시작 시각과 비활성을 기본값으로 두고 기존 검증을 사용한다.

## 작업 분해

- [x] 템플릿·알림 작업자·격리 검증 경로 확인
- [x] 템플릿 연결과 운영 문서 갱신
- [x] 설정 전달, 기동, 구매자 알림 및 전체 하네스 검증
- [x] 회귀 검토 및 출시 PRD 갱신

## 진행 상황

- 2026-12-09: `feature/129`에서 공용 설정을 구현하고 격리 환경에서 확인했다. 운영자가 사용할 설정과 중지·재개 절차를 [운영 문서](../../runbooks/order-notifications.md)에 기록했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short -b` | PASS | 기존 로컬 문서 변경과 작업 브랜치 확인 |
| 격리 `docker compose config --format json` | PASS | 합성 환경으로 기본 `false`·빈 값, 명시한 `true`·UTC 시각 전달 확인 |
| `./gradlew commerceE2e --args='--signup-fixture'` | PASS | `SPRING_CONFIG_ADDITIONAL_LOCATION`에 앱 템플릿을 지정해 기본 비활성 기동, 유효 시각으로 활성 기동, 활성 상태에서 누락·형식 오류 거부 확인 |
| `src/test/js/commerce-signup-browser.cjs` 기반 Chrome 1280px | PASS | 모의 PG·고정 배송비를 사용한 7개 시나리오와 결제·출고·전액 환불 알림 각 한 건을 확인했다. 격리 스크립트에서 링크를 각각 클릭해 같은 주문 상세를 열었다. |
| `./scripts/harness check` | BASELINED | Java 311개(주문 알림 통합 6개 포함)와 eval 통과. 문서·Flyway·smoke 통과. 기존 아키텍처·보안 예외 유지. |
| 운영 출시 후보의 시험 주문 | SKIPPED | 승인된 시작 시각으로 최종 후보를 적용한 뒤 검증한다. |

## 위험과 롤백

시작 시각 변경은 게시 범위를 바꿀 수 있다. 운영자는 전체 인스턴스에서 플래그와 시각이 같은지 확인한다. 중지할 때 플래그를 끄고 재개할 때 승인 시각을 유지한다. 시작 시각 경계·중복 게시·주문 소유권 회귀를 확인했다.

## 미해결 항목

실제 첫 판매 후보에 적용할 승인 시각과 운영 인수 기록이 남아 있다.

## 완료 조건

기본·활성 설정 전달, 시작 시각 기동 검증, 모의 거래의 주문 알림, 전체 하네스 결과를 확인했다. [커머스 출시 PRD](../../product-specs/commerce-launch-prd.md)
