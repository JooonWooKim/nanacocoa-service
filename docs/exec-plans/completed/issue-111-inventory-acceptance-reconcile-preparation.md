# 이슈 #111 · 재고·판매 상태 출시 인수 대조 준비

상태: 완료 · 구현 준비

## 목표

검토 목록의 기대 재고 수량 및 공개 판매 상태와 현재 시스템 값을 비교하는 기능의 범위와 브랜치를 준비한다.

## 하지 않는 일

새 기능 구현과 합성·운영 인수 검증은 후속 작업에서 진행한다. 실제 판매 승인과 배포 증거는 기존 운영 인수 절차를 따른다.

## 현재 증거

원격 `main` `85bd9c3` · [이슈 #111](https://github.com/JooonWooKim/nanacocoa-service/issues/111) · [구현 PRD](../../product-specs/inventory-acceptance-reconcile-prd.md) · [선행 PR #110](https://github.com/JooonWooKim/nanacocoa-service/pull/110) · [운영 배포 사전점검](../../product-specs/production-release-preflight-prd.md).

## 결정

출시 PRD의 P0 실재고·판매 인수에 필요한 행별 확인과 보관을 지원한다. 기존 CSV 형식 처리, 관리자 권한, 상품 조회와 공개 판매 상태를 재사용한다. 다운로드 결과를 운영 인수 확인에 활용하며, 승인 범위는 운영 절차에서 확인한다.

## 작업 분해

- [x] 원격 main, 출시 PRD, 이슈·PR 대조
- [x] 이슈 및 원격 추적 브랜치 생성, 작업 트리 전환
- [x] 구현 PRD 작성과 제품 명세 인덱스 연결
- [x] 전체 저장소 검사와 작업 트리 확인

## 진행 상황

- 2026-12-05: 이슈 #111을 만들고 원격 `main`에서 `origin/feature/111`을 생성했다. 로컬 `feature/111` 전환 전후 출시 PRD와 판매 활성화 PRD의 파일 해시가 일치했다.
- 2026-12-05: 준비 문서가 있는 상태에서 전체 저장소 검사를 실행했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote origin refs/heads/main` | PASS | 원격 main과 열린 이슈·최근 병합 PR을 조회해 출시 PRD와 대조 |
| `git status --short --branch` | PASS | 로컬·원격 추적 브랜치 및 기존 PRD 편집 보존 확인 |
| `./scripts/harness check` | BASELINED | 종료 코드 0. 기존 아키텍처 예외 3건·보안 예외 1건 유지. 문서·이행·회귀 테스트·평가·Compose smoke 통과 |

## 위험과 롤백

작업 트리의 브랜치는 강제 전환 없이 준비했다. 인수 대조는 조회 시점과 입력 상품 범위에 한정해 표시한다.

## 미해결 항목

기능 구현·기술 검증과 실제 배포 대상 인수.

## 완료 조건

- [x] PRD·이슈·추적 브랜치 준비
- [x] 전체 저장소 검사와 기존 파일 보존 확인
