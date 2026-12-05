# 이슈 #101 · 출고 CSV 결과 대조 준비

상태: 완료 · 구현 준비

## 목표

배송 운영자가 원본 송장 CSV와 DB의 최신 송장을 비교할 수 있도록 구현 범위를 확정하고 착수 브랜치를 준비한다.

## 하지 않는 일

애플리케이션 구현과 기능 인수 검증은 다음 구현 단계에서 수행한다.

## 현재 증거

원격 `main` `1c3d16a` · [이슈 #101](https://github.com/JooonWooKim/nanacocoa-service/issues/101) · [구현 PRD](../../product-specs/shipping-csv-reconcile-prd.md) · [선행 PR #100](https://github.com/JooonWooKim/nanacocoa-service/pull/100).

## 결정

기존 사전검사 형식을 재사용하고 파일의 택배사 코드와 송장 번호를 조회 시점의 DB 값과 비교한다. 주문별 상세를 통해 최신 판정 근거를 확인한다.

## 작업 분해

- [x] 최신 main과 출시 PRD, 기존 이슈·PR 대조
- [x] 준비 이슈·원격 브랜치 생성과 로컬 추적 전환
- [x] 구현 PRD 작성
- [x] 작업 트리와 저장소 품질 계약 검증

## 진행 상황

- 2026-12-05: `origin/main`에서 `origin/feature/101`을 만들고 로컬 `feature/101`로 전환했다. 기존 출시 PRD의 파일 해시가 전환 전후 일치했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | 추적 브랜치 및 기준 커밋 일치, 기존 출시 PRD 편집 보존 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처·보안 예외 유지. Java 회귀, 문서·이행·평가·Compose smoke 통과. 준비 기록의 증거 표 형식을 수정한 뒤 재검사 |

## 위험과 롤백

브랜치 전환은 일반 추적 전환으로 수행했다. 새 PRD는 로컬 편집이며 기존 출시 PRD 편집과 함께 보관한다.

## 미해결 항목

구현과 기능 인수, 실제 택배사 인계 확인은 후속이다.

## 완료 조건

- [x] 이슈와 로컬·원격 추적 브랜치, 구현 범위 저장
- [x] 저장소 검사 실행 및 증거 기록
