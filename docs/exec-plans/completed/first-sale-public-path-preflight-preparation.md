# 첫 판매 공개 경로와 통합 사전점검 연결 준비

상태: 완료

## 목표

판매 공개용 통합 사전점검에서 공개 경로를 함께 확인하는 기능의 범위와 인수 기준을 정한다. [구현 PRD](../../product-specs/first-sale-public-path-preflight-prd.md)

## 하지 않는 일

코드 구현과 기능 검증은 별도 요청에서 진행한다. 실제 결제와 판매 공개는 운영 인수에서 확인한다.

## 현재 증거

원격 `main` `67cb555`에는 파일 기반 첫 판매 통합 사전점검과 별도 공개 경로 점검이 있다. 두 결과를 현재는 담당자가 각각 확인한다. [통합 인수 계약](../../product-specs/first-sale-integrated-preflight-prd.md) · [공개 경로 계약](../../product-specs/first-sale-public-path-check-prd.md)

## 결정

운영자가 승인 원점·상품 ID·정책 리비전을 함께 지정하면 기존 공개 경로 점검을 수행한다. 판매 공개용 통합 실행은 공개 경로와 기존 증거가 모두 충족됐을 때 검토 가능으로 표시한다.

## 작업 분해

- [x] 원격 main 및 선행 PR 확인
- [x] 구현 PRD 작성과 이슈 생성
- [x] 원격 작업 브랜치 생성과 로컬 전환, 기존 수정 보존 확인

## 진행 상황

- 2026-12-18: [이슈 #141](https://github.com/JooonWooKim/nanacocoa-service/issues/141)을 생성했다. 최신 원격 main에 맞춘 `feature/141`로 전환하고 기존 작업 트리를 대조했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git ls-remote --heads origin refs/heads/main` | PASS | 기준 SHA `67cb555` 확인 |
| `gh issue list` 및 `gh pr view` | PASS | 기존 사전점검·공개 경로 선행 작업 반영 및 같은 범위 이슈 부재 확인 |
| `git switch --track -c feature/141 origin/feature/141` | PASS | 전환 전후의 기존 문서 변경, 동영상 삭제, 추적되지 않은 경로 일치 |

## 위험과 롤백

운영 담당자가 승인한 대상의 원점과 후보 버전을 확인한다. 공개 점검의 기존 연결 제한과 비식별 결과를 유지한다. 자료만 검토하는 기존 실행은 선택 옵션을 생략한다.

## 미해결 항목

공개 경로 통합 구현, 합성 HTTP와 격리 앱 검증, 실제 후보 인수가 남아 있다.

## 완료 조건

구현 PRD·이슈를 연결하고 최신 원격 main 기준 작업 브랜치를 체크아웃했다.
