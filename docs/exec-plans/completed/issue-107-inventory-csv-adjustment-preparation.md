# 이슈 #107 · 운영자 실재고 CSV 선택 조정 준비

상태: 완료 · 구현 준비

## 목표

CSV 실재고 대조에서 선택한 행을 기존 재고 저장 경계로 조정하는 기능의 구현 범위를 정하고 착수 브랜치를 준비한다.

## 하지 않는 일

기능 구현과 기능 인수 검증은 후속 작업에서 수행한다. 실제 실사 수량 등록은 배포 대상 인수에서 진행한다.

## 현재 증거

원격 `main` `56bd096` · [이슈 #107](https://github.com/JooonWooKim/nanacocoa-service/issues/107) · [구현 PRD](../../product-specs/inventory-csv-adjustment-prd.md) · [선행 PR #106](https://github.com/JooonWooKim/nanacocoa-service/pull/106) · [재고 조정 절차](../../runbooks/inventory.md).

## 결정

출시 PRD에서 추적하는 P0 실재고 등록을 지원한다. 차이 행만 선택할 수 있고 기존 재고 저장 검증과 조정 이력을 재사용한다. P1 문의 사진 첨부는 [PR #88](https://github.com/JooonWooKim/nanacocoa-service/pull/88)에 구현돼 있다.

## 작업 분해

- [x] 원격 main, 출시 PRD와 GitHub 이슈·PR 대조
- [x] 이슈와 원격 브랜치 생성 및 로컬 추적 전환
- [x] 구현 PRD 작성과 제품 명세 인덱스 연결
- [x] 작업 트리와 저장소 품질 계약 검증

## 진행 상황

- 2026-12-05: 이슈 #107을 생성했다. 원격 `main`에서 `origin/feature/107`을 만들고 로컬 `feature/107`로 전환했다. 이전 병합 상태가 기록된 출시 PRD와 실재고 CSV 대조 PRD의 파일 해시가 전환 전후 일치했다.
- 2026-12-05: 준비 문서를 작성한 작업 트리에서 전체 저장소 검사를 마쳤다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote origin refs/heads/main` | PASS | 원격 main과 이슈·PR의 상태를 GitHub에서 대조 |
| `git status --short --branch` | PASS | 추적 브랜치와 기준 커밋 확인, 기존 PRD 두 건의 편집 보존 |
| `./scripts/harness check` | BASELINED | 종료 코드 0. 기존 아키텍처 예외 3건과 보안 예외 1건을 유지했다. 문서·이행·회귀 테스트·평가·Compose smoke 통과 |

## 위험과 롤백

브랜치는 강제 전환 없이 생성·전환했다. 새 준비 문서는 로컬 변경이며 원격 브랜치는 기준 커밋을 가리킨다. 구현 시 버전 충돌과 통신 결과 미확인을 별도로 처리한다.

## 미해결 항목

기능 구현, 동시성·부분 실패 검증, 배포 대상에서 실제 등록과 판매 활성화 인수.

## 완료 조건

- [x] PRD, GitHub 이슈, 로컬·원격 추적 브랜치 준비
- [x] 저장소 검사와 기존 문서 편집 보존 확인
