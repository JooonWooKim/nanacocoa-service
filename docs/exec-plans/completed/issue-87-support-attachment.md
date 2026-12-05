# 이슈 #87 · 1:1 문의 사진 첨부

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

새 문의 한 건에 사진 한 장을 저장하고 작성자와 운영자가 확인한다.

## 하지 않는 일

추가 질문이나 운영자 답변의 첨부는 후속 범위다.

## 현재 증거

[이슈 #87](https://github.com/JooonWooKim/nanacocoa-service/issues/87), [구현 PRD](../../product-specs/support-attachment-prd.md), 원격 main `fafee8a`.

## 결정

별도 첨부 행을 문의와 같은 트랜잭션에 저장한다. 기존 JSON 접수와 회원별 요청 키를 재사용한다.

## 작업 분해

- [x] 기준, 이슈, 추적 브랜치 확인
- [x] 이미지 검증, 저장, API와 화면 구현
- [x] 기능 검증, 전체 하네스, 출시 PRD 갱신

## 진행 상황

- 2026-12-05: `feature/87`로 전환하며 PR #86 병합 상태를 기록한 출시 PRD 수정본을 보존했다.
- 2026-12-05: V21과 원본 이미지 검증·재인코딩, 멱등 접수와 비공개 조회를 연동했다. Chrome에서 사진을 닫을 때 빈 이미지 자리도 숨기도록 수정했다.
- 2026-12-05: 모바일과 데스크톱 실제 브라우저, 격리 MySQL, 전체 Java와 하네스에서 확인했다. 출시 PRD에 로컬 검증 범위와 남은 운영 인수를 기록했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | `origin/feature/87` 추적 및 기존 수정 보존 |
| `./gradlew test` | PASS | 전체 Java 281개, 실패·오류·skip 0개 |
| `./gradlew test` 격리 MySQL 실행 | PASS | MySQL 8.4.13에서 V21과 문의·첨부·이행 15개 |
| `node --test src/test/js/*.test.cjs` | PASS | JavaScript 회귀 13개 파일 |
| `python3 -B src/test/python/customer_support_e2e_http.py` | PASS | 기존 FAQ, 문의 접수·운영 처리, 주문 소유권 3개 |
| `Chrome` | PASS | 모바일 390px와 데스크톱 1280px에서 미리보기, 실제 multipart, 응답 유실 뒤 동일 키, 서버 크기 제한, 작성자·운영자 사진 확인과 로그아웃 보호 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. 문서·이행·평가·로컬 Compose 스모크 통과 |
| `doctor` | SKIPPED | `.env` 내용과 사용 중인 8080 포트의 소유자 확인. 로컬 Compose 상태는 스모크에서 확인 |

## 위험과 롤백

이미지 크기·디코딩과 메타데이터 제거를 검증한다. 문의 외부에서 사진에 접근할 수 없도록 확인하며, 앱 롤백 시 이미 적용된 첨부 테이블과 데이터를 보존한다.

## 미해결 항목

`main` 반영, 실제 첨부 보관 기준 확정과 배포 환경의 V21 적용이 남아 있다.

## 완료 조건

- [x] 이미지 검증, 소유권, 저장 롤백과 멱등성 확인
- [x] 전체 하네스와 출시 PRD 갱신
