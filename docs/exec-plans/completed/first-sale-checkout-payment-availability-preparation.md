# 첫 판매 주문서 결제 불가 안내 준비

상태: 완료

## 목표

구매자가 결제하기 전에 주문서에서 결제 불가 상태를 알 수 있게 하는 기능의 범위와 인수 기준을 정한다. [구현 PRD](../../product-specs/first-sale-checkout-payment-availability-prd.md)

## 하지 않는 일

코드 구현, 브라우저 검증, 운영 설정 적용은 후속 작업에서 진행한다.

## 현재 증거

원격 `main` `86a5c09`에서 주문 접수 중지 안내와 공개 결제 상태 API를 사용할 수 있다. 기존 주문서는 결제 시도에만 인증된 설정을 확인한다. [공개 결제 상태](../../product-specs/first-sale-payment-configuration-check-prd.md)

## 결정

새 주문서에서 공개 상태를 미리 확인하고 기존 주문서 안내 패턴을 재사용한다. 일시 오류와 명시적 비활성은 별도로 처리한다. 기존 결제 시점 확인과 기존 주문 복귀를 유지한다.

## 작업 분해

- [x] 최신 원격 main과 선행 변경 확인
- [x] 구현 PRD 작성과 이슈 생성
- [x] 원격 브랜치 생성과 로컬 전환 및 기존 작업 보존 확인

## 진행 상황

- 2026-12-09: [이슈 #139](https://github.com/JooonWooKim/nanacocoa-service/issues/139)을 생성하고 `feature/139`를 원격 main 기준으로 준비했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote --heads origin refs/heads/main` | PASS | 기준 SHA `86a5c09` 확인 |
| `gh issue list` 및 `gh pr view` | PASS | 결제 상태와 주문 접수 안내 선행 PR 병합, 같은 범위 이슈 부재 확인 |
| `git switch --track -c feature/139 origin/feature/139` | PASS | 문서 수정, 정적 파일 삭제, 추적되지 않은 자료가 전환 전후에 유지됨 |
| `./scripts/harness docs` | PASS | 원격 main의 추적 파일 임시 사본에 새 PRD와 준비 기록을 추가해 확인 |
| `./scripts/harness docs` | FAIL | 로컬에 기존 정적 동영상 삭제가 남아 생성 참조 문서의 자원 수와 불일치 |

## 위험과 롤백

새 주문서의 상태 응답이 오래됐거나 늦게 도착할 수 있다. 최신 응답만 반영하고 주문 생성 직전에 기존 인증된 결제 설정으로 다시 확인한다.

## 미해결 항목

UI 구현, 합성 응답과 격리 브라우저 검증, 운영 후보의 최종 구매 동선 검증이 남아 있다.

## 완료 조건

구현 PRD와 GitHub 이슈를 연결하고 최신 원격 main 기준의 원격 추적 브랜치를 체크아웃했다.
