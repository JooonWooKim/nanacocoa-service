# 첫 판매 공개 경로의 신규 주문 접수 상태 점검 준비

상태: 완료

## 목표

첫 판매 공개 경로에서 운영자가 기대한 신규 주문 접수 상태를 확인하는 기능의 범위와 인수 기준을 확정한다. [구현 PRD](../../product-specs/first-sale-public-order-intake-check-prd.md)

## 하지 않는 일

코드 구현과 테스트는 별도 구현 작업에서 진행한다.

## 현재 증거

원격 `main`의 `6b05a57`에 공개 경로 점검과 주문 접수 상태 API가 있다. 현재 점검은 접수 상태를 읽지 않는다. [공개 경로 점검](../../product-specs/first-sale-public-path-check-prd.md) · [주문 접수 안내](../../product-specs/first-sale-order-intake-notice-prd.md)

## 결정

공개 구매와 중지 리허설에서 각각 기대하는 상태를 기존 CLI의 선택 옵션으로 받는다. 옵션을 지정한 실행에 기존 공개 API 조회를 한 건 추가한다.

## 작업 분해

- [x] 원격 main과 선행 PR 확인
- [x] 구현 PRD 및 GitHub 이슈 준비
- [x] 작업 브랜치 생성과 전환 후 기존 문서 변경 확인

## 진행 상황

- 2026-12-09: [이슈 #131](https://github.com/JooonWooKim/nanacocoa-service/issues/131)을 생성했다. 최신 원격 main을 기준으로 `feature/131`을 만들고 현재 작업 트리를 전환했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote --heads origin refs/heads/main` | PASS | 기준 SHA `6b05a57` 확인 |
| `git switch --track -c feature/131 origin/feature/131` | PASS | 추적 브랜치 설정. 전환 전후의 기존 문서 패치 일치 |
| `gh issue list` 및 `gh pr view` | PASS | 기존 공개 경로 점검·접수 상태 API의 병합과 같은 범위의 이슈 부재 확인 |

## 위험과 롤백

접수 상태를 확인하는 옵션이 없는 기존 호출을 유지한다. 운영 공개 단계에서는 기대값을 명시하는 명령 예시를 사용한다.

## 미해결 항목

CLI 구현, 격리 앱 검증, 실제 출시 후보의 구매 가능 여부 확인이 남아 있다.

## 완료 조건

구현 PRD와 이슈를 연결하고 원격 main에 맞춘 작업 브랜치를 체크아웃했다.
