# 이슈 #85 · 운영자 FAQ 초안 편집

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 검토할 FAQ 초안을 만들고 내보낼 수 있다. 공개 FAQ는 배포 파일에서 읽는다.

## 하지 않는 일

공개 게시와 정책 승인은 기존 저장소 검토 및 배포 절차를 따른다.

## 현재 증거

[이슈 #85](https://github.com/JooonWooKim/nanacocoa-service/issues/85), [구현 PRD](../../product-specs/faq-editor-prd.md), 기준 main `5dbbccd`.

## 결정

공용 초안의 저장 충돌은 행 잠금과 버전으로 감지한다. 저장 및 내보내기에는 파일 기반 FAQ의 기존 검증 계약을 재사용한다.

## 작업 분해

- [x] 기준, 이슈, 추적 브랜치 확인
- [x] DB, 운영자 API, 화면 구현
- [x] 검증과 출시 PRD 갱신

## 진행 상황

- 2026-12-05: `feature/85`로 전환하며 PR #84 병합 상태를 담은 기존 출시 PRD 수정본을 보존했다.
- 2026-12-05: V20과 초안 API, 운영자 편집·미리보기·내보내기를 구현했다. 운영자 권한, 기존 링크 보호, 저장 경쟁과 공개 응답 분리를 검증했다.
- 2026-12-05: 전체 Java·격리 MySQL, Chrome·HTTP, 하네스 검증 결과를 반영해 출시 PRD를 갱신했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short --branch` | PASS | `origin/feature/85` 추적 및 출시 PRD 수정 보존 확인 |
| `./gradlew test` | PASS | Java 전체 278개, 실패·오류·skip 0개 |
| `./gradlew test` 격리 MySQL 실행 | PASS | MySQL 8.4.13에서 V20 포함 Flyway 이행과 FAQ·문의 집중 12개 |
| `node --test src/test/js/*.test.cjs` | PASS | 기존 JavaScript 테스트 13개 파일 |
| `Chrome` | PASS | 390px·1280px에서 문답 추가·재정렬, 중복 ID, 텍스트 미리보기, 저장 충돌 시 초안 보존, 파일 내려받기, 공개 FAQ 미변경, 권한과 재로그인 |
| `python3 -B src/test/python/customer_support_e2e_http.py` | PASS | 공개 FAQ, 문의 조회·운영자 답변과 주문 소유권 회귀 3개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개와 보안 예외 1개. 문서·이행·평가·로컬 Compose 스모크 통과 |
| `doctor` | SKIPPED | `.env` 내용과 이미 사용 중인 8080 포트의 소유자 확인. 기존 로컬 서비스 상태는 스모크에서 통과 |

## 위험과 롤백

공개 카탈로그의 안정적인 ID와 정책 링크를 확인하고, 초안 엔드포인트는 운영자만 이용한다. 앱 롤백에서는 기존 카탈로그로 공개 응답을 유지하며 추가된 DB 이력은 보존한다.

## 미해결 항목

`main` 병합과 운영 환경의 V20 이행이 남아 있다. 운영자가 검토한 파일의 공개 반영은 배포 인수에서 진행한다.

## 완료 조건

- [x] 초안 저장·동시성·권한·공개본 분리와 내보내기 검증
- [x] 전체 하네스 및 출시 PRD 갱신
