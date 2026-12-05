# 이슈 #103 · 운영자 재고 조정 이력 준비

상태: 완료 · 구현 준비

## 목표

실재고 대조에 필요한 상품별 관리자 조정 이력의 범위를 확정하고 구현 작업을 준비한다.

## 하지 않는 일

앱 구현과 기능 인수 검증은 구현 단계에서 수행한다.

## 현재 증거

원격 `main` `1499116` · [이슈 #103](https://github.com/JooonWooKim/nanacocoa-service/issues/103) · [구현 PRD](../../product-specs/inventory-adjustment-history-prd.md) · [선행 PR #94](https://github.com/JooonWooKim/nanacocoa-service/pull/94).

## 결정

관리자가 실제로 변경한 수량과 판매 상태를 기존 상품 트랜잭션 안에서 기록한다. 출시 PRD의 실재고 확인 단계에서 조정 경위를 조회할 수 있도록 상품 카드에 연결한다.

## 작업 분해

- [x] 최신 main과 출시 PRD, 기존 이슈·PR 대조
- [x] 준비 이슈·원격 브랜치 생성과 로컬 추적 전환
- [x] 구현 PRD 보관
- [x] 저장소 검사 실행 및 작업 트리 확인

## 진행 상황

- 2026-12-05: `origin/main`에서 `origin/feature/103`을 만들고 로컬 `feature/103`으로 전환했다. 기존 출시 PRD의 파일 해시가 전환 전후 일치했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 기준 커밋과 추적 브랜치 일치, 기존 출시 PRD 편집 보존 확인 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java 회귀, 문서·이행·평가·Compose smoke 통과 |

## 위험과 롤백

일반 추적 전환으로 작업 트리를 이동했다. 준비 문서는 기존 출시 PRD 편집과 함께 로컬에 보관한다.

## 미해결 항목

기능 구현과 격리 환경 이행 검증, 배포 대상 실재고 대조가 남아 있다.

## 완료 조건

- [x] 이슈와 로컬·원격 추적 브랜치, 구현 범위 저장
- [x] 준비 문서와 저장소 품질 검사 확인
