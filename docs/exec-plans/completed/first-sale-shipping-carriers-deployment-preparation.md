# 첫 판매용 택배사 배포 설정 준비

상태: 완료

## 목표

공용 배포에서 승인된 택배사 설정을 전달하는 기능의 범위, 적용 방식과 인수 기준을 정한다. [구현 PRD](../../product-specs/first-sale-shipping-carriers-deployment-prd.md)

## 하지 않는 일

코드 구현과 검증은 별도 작업에서 진행한다. 실제 택배사와 운영 설정은 판매자와 운영 담당자가 승인한다.

## 현재 증거

원격 `main`의 `fd24bc6`에 배송 관리와 출고 후 구매자 배송 안내가 있다. 공용 배포 템플릿에는 `shipping.carriers` 설정 파일 연결이 없다. [배송 운영 절차](../../runbooks/shipping.md)

## 결정

운영자가 선택하는 배포 설정에서 승인 파일을 읽기 전용으로 연결하고 기존 택배사 설정 검증을 재사용한다.

## 작업 분해

- [x] 최신 원격 main과 배송 선행 PR 확인
- [x] 구현 PRD 작성과 GitHub 이슈 생성
- [x] 원격 및 로컬 브랜치 준비와 기존 변경 보존 확인

## 진행 상황

- 2026-12-09: [이슈 #133](https://github.com/JooonWooKim/nanacocoa-service/issues/133)을 생성했다. 원격 main을 기준으로 `feature/133`을 생성해 추적 브랜치를 체크아웃했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote --heads origin refs/heads/main` | PASS | 기준 SHA `fd24bc6` 확인 |
| `gh issue list` 및 `gh pr list` | PASS | 출고 구현·인수 대조 선행 PR 병합 및 같은 범위의 이슈 부재 확인 |
| `git switch --track -c feature/133 origin/feature/133` | PASS | 작업 브랜치 전환 후 기존 문서 패치 일치 |

## 위험과 롤백

가상 택배사 예시는 기본 앱 설정에 포함하지 않는다. 선택 설정을 사용할 때 승인 파일과 적용 대상 인스턴스를 확인한다.

## 미해결 항목

공용 배포 연결, 격리 앱의 출고와 구매자 확인, 운영 택배사 승인 및 최종 인수가 남아 있다.

## 완료 조건

구현 PRD와 GitHub 이슈를 연결하고 원격 main과 같은 기준점의 작업 브랜치를 체크아웃했다.
