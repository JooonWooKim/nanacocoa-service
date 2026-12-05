# 이슈 #105 · 운영자 실재고 CSV 대조 준비

상태: 완료 · 구현 준비

## 목표

재고 관리 화면에서 실사 후 확정한 판매 가능 수량과 시스템 수량을 비교하는 기능의 범위를 정하고 착수 브랜치를 준비한다.

## 하지 않는 일

기능 구현과 기능 인수 검증은 구현 단계에서 수행한다.

## 현재 증거

원격 `main` `a301a8e` · [이슈 #105](https://github.com/JooonWooKim/nanacocoa-service/issues/105) · [구현 PRD](../../product-specs/inventory-csv-reconcile-prd.md) · [선행 PR #94](https://github.com/JooonWooKim/nanacocoa-service/pull/94) · [선행 PR #104](https://github.com/JooonWooKim/nanacocoa-service/pull/104).

## 결정

출시 PRD에서 계속 추적하는 실재고 대조를 지원한다. 입력과 시스템값은 판매 가능 수량으로 맞추고 현재 권한과 재고 값을 읽어 비교한다. 실제 재고 조정은 기존 개별 저장 절차를 사용한다.

## 작업 분해

- [x] 원격 main, 출시 PRD 및 이슈·PR 대조
- [x] 이슈·원격 브랜치 생성과 로컬 추적 전환
- [x] 구현 PRD 작성 및 인덱스 연결
- [x] 작업 트리와 저장소 품질 계약 검증

## 진행 상황

- 2026-12-05: 이슈 #105를 생성했다. `origin/main`에서 `origin/feature/105`를 만들고 로컬 `feature/105`로 전환했다. 기존 출시 PRD의 파일 해시가 전환 전후 일치했다.
- 2026-12-05: 첫 검사에서 지적한 활성 계획의 상태와 날짜 형식을 수정했다. 기능 계획은 GitHub와 Git 조회로 수행했다.
- 2026-12-05: 형식 수정 후 전체 검사가 종료 코드 0으로 완료됐다. PRD, 이슈, 브랜치와 기준 커밋을 확인했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote origin refs/heads/main` | PASS | 확인한 원격 main과 이슈·PR을 출시 PRD와 직접 대조 |
| `git status --short --branch` | PASS | 로컬·원격 추적 브랜치 및 기준 커밋 일치, 기존 출시 PRD 편집 보존 |
| `./scripts/harness docs` | FAIL | 첫 전체 검사에서 활성 계획 형식과 명령 표기 오류를 확인 |
| `./scripts/harness check` | BASELINED | 수정 후 종료 코드 0. 기존 아키텍처 3건과 보안 1건 예외 유지. 문서·마이그레이션·회귀 테스트·평가·Compose smoke 통과 |

## 위험과 롤백

기존 수정이 있는 출시 PRD는 전환 전후 해시를 비교했다. 새 문서와 인덱스 편집은 로컬 작업 트리에 있으며 원격 브랜치는 기준 커밋을 가리킨다.

## 미해결 항목

구현·기술 검증과 배포 대상의 실재고 대조, 등록 및 판매 활성화를 추적한다.

## 완료 조건

- [x] 구현 PRD와 이슈를 연결하고 추적 브랜치 생성 확인
- [x] 저장소 검사 결과와 기존 작업 트리 보존 확인
