# 이슈 #109 · 운영자 판매 활성화 대상 점검 및 선택 적용 준비

상태: 완료 · 구현 준비

## 목표

판매 가능 수량이 등록된 판매 중지 상품을 확인하고 선택한 상품을 판매 중으로 전환하는 기능의 구현 범위와 브랜치를 준비한다.

## 하지 않는 일

기능 구현과 합성 상품 검증은 구현 단계에서 수행한다. 배포 대상의 실재고 대조와 판매 활성화는 운영 인수에서 진행한다.

## 현재 증거

원격 `main` `99251b6` · [이슈 #109](https://github.com/JooonWooKim/nanacocoa-service/issues/109) · [구현 PRD](../../product-specs/inventory-sale-activation-prd.md) · [선행 PR #108](https://github.com/JooonWooKim/nanacocoa-service/pull/108) · [재고·품절 운영 절차](../../runbooks/inventory.md).

## 결정

출시 PRD의 P0 실재고 등록·판매 활성화 중, 이미 구현된 CSV 등록 다음에 사용할 판매 활성화 범위를 정한다. 현재 수량과 판매 설정을 서버에서 확인하고 선택 확인 뒤에만 전환하며, 버전·잠금·조정 이력의 기존 경계를 재사용한다. P1 사진 첨부는 [기존 PR #88](https://github.com/JooonWooKim/nanacocoa-service/pull/88)에 구현돼 있다.

## 작업 분해

- [x] 원격 main과 출시 PRD, 이슈·PR 대조
- [x] GitHub 이슈 및 원격 브랜치 생성, 현재 작업 트리 추적 전환
- [x] 구현 PRD 작성과 제품 명세 인덱스 연결
- [x] 전체 저장소 검사와 작업 트리 확인

## 진행 상황

- 2026-12-05: 이슈 #109를 만들고 원격 `main`에서 `origin/feature/109`를 생성했다. 로컬 `feature/109`로 전환한 전후에 출시 PRD와 실재고 CSV 선택 조정 PRD의 파일 해시가 일치했다.
- 2026-12-05: 전체 저장소 검사는 기존 예외를 유지한 상태로 완료했다. 관리자 권한 확인과 상품 잠금 순서를 PRD에 명시했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote origin refs/heads/main` | PASS | 원격 main과 관련 이슈·PR을 GitHub에서 대조 |
| `git status --short --branch` | PASS | 작업 트리의 추적 브랜치와 기존 PRD 두 건의 편집 보존 확인 |
| `./scripts/harness check` | BASELINED | 종료 코드 0. 기존 아키텍처 3건·보안 1건 예외 유지. 문서·이행·회귀 테스트·평가·Compose smoke 통과 |

## 위험과 롤백

강제 전환 없이 브랜치를 준비했다. 구현에서 상품 버전과 가용 수량을 저장 시점에 다시 확인하며, 통신 결과가 불확실할 때 다음 상품 요청을 중단한다.

## 미해결 항목

기능 구현과 기술 검증, 운영 승인 범위와 배포 대상 인수.

## 완료 조건

- [x] PRD, 이슈, 로컬·원격 추적 브랜치 준비
- [x] 전체 저장소 검사와 기존 작업 파일 보존 확인
