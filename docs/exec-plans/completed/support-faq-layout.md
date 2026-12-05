# 고객센터 FAQ 안내형 화면 개편

상태: 완료 · 로컬 구현·검증 완료, main 미반영

## 목표

사용자가 승인한 시안에 따라 고정 로고 헤더, 이전 페이지로 돌아가기,
질문 목차에서 같은 페이지의 안내 본문으로 이동하는 FAQ를 제공한다.

## 하지 않는 일

FAQ API·DB·정책 내용·인증 흐름을 변경하지 않는다. 브랜치 전환, 커밋,
push, PR 생성과 배포를 하지 않는다. 기존 사용자 변경을 보존한다.

## 현재 증거

- 기준: 2026-11-29 현재 `feature/73`, HEAD `fa35242`.
- `support.html`은 `data-support-faq`로 초기화하고 FAQ API 응답을 카드로 표시한다.
- 메인 헤더는 `.site-header`·`.brand`와 `IMG_1483.JPG`를 사용한다.
- FAQ는 공개 API의 네 개 항목이며 로딩·빈 목록·오류·수동 재시도 경로가 있다.
- 고객센터·출시 PRD를 포함한 기존 사용자 변경이 있어 필요한 부분만 추가한다.

## 결정

- 2026-11-29 사용자가 승인한 흰 배경·파란 질문 목차·안내 본문 시안을 구현한다.
- FAQ ID로 안내 주소를 생성한다. 목차 이동은 방문 기록을 추가하지 않는다.
- 뒤로가기는 브라우저 이전 페이지로 이동하며 기록이 없으면 메인으로 이동한다.
- 기존 로고·FAQ 응답·오류 처리를 재사용하고 스타일은 FAQ 페이지로 한정한다.
- 비밀번호 찾기·내 문의 바로가기는 기존 화면에 연결한다.

## 작업 분해

- [x] 조사 및 사용자 시안 승인
- [x] 화면과 이동 동작 구현
- [x] 관련 테스트·브라우저·하네스 검증
- [x] 회귀·보안 검토와 PRD 갱신

## 진행 상황

- 2026-11-29: 사용자 승인 시안과 구현 계획을 확인했다. 작업 전 상태를 확인하고 기존 변경을 보존한다.
- 2026-11-29: 목차와 안내 본문, 고정 헤더 및 기존 화면 바로가기를 구현했다. Chrome 새 탭의 빈 페이지 기록을 확인해 메인 복귀 예외를 보완했다.
- 2026-11-29: 전체 JS 100개 및 Java 268개 실패·skip 0개 확인. 브라우저 검증은 FAQ 파일과 같은 합성 API 응답을 사용했다. 실제 Toss Payments·S3 호출은 없다.
- 2026-11-29: Chrome 여섯 화면 너비에서 헤더 겹침·가로 넘침이 없고, 질문 선택·직접 링크·새로고침·키보드·조회 실패/재시도·빈 목록·이전 페이지 및 새 탭 메인 복귀가 PASS다.
- 2026-11-29: 전체 check는 기존 아키텍처 예외 3개·보안 예외 1개만 BASELINED다. API·인증·정책·DB를 유지하고 FAQ 문답은 텍스트로 표시하는지 검토했다. 기존 사용자 변경을 보존하며 고객센터·출시 PRD에 로컬 후속 상태와 남은 출시 작업을 반영했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short` | PASS | 현재 브랜치와 기존 변경 확인, 새 worktree·브랜치 생성 없음 |
| `node --test src/test/js/*.test.cjs` | PASS | 번들 Node로 전체 JS 100개 통과. FAQ 신규 6개·기존 문의 회귀 4개 포함. `build/harness/support-faq/javascript.log` |
| `node build/harness/support-faq/browser-check.cjs` | PASS | 번들 Node·Playwright와 Chrome sandbox 사용. 320/390/620/768/1024/1440px 및 이동·상태·키보드 검사. `build/harness/support-faq/browser-results.txt` |
| `./scripts/harness check` | BASELINED | Java 268개 실패·skip 0개, migrations·docs·harness-self-check·entropy·smoke·eval PASS. 기존 구조 3개·보안 1개 예외 유지. `build/harness/check-summary.txt` |
| `git diff --check` | PASS | 공백 오류 없음 |

최초 check는 활성 계획의 상태 표기 및 sandbox의 Gradle lock·모의 HTTP 바인딩 제한으로
FAIL이었다. 상태를 수정하고 필요한 명령 실행 권한으로 재검증해 해소했다.
doctor의 로컬 환경 내용 검사는 SKIPPED이며 운영 인수를 의미하지 않는다.
실제 화면은 `build/harness/support-faq/desktop.png`, `mobile-390.png`, `mobile-320.png`,
`error.png`에 보관했다. 브라우저 검증은 정적 파일과 FAQ fixture를 사용하며 smoke는
기존 Compose 스택의 상태 API만 확인한다.

## 위험과 롤백

고정 헤더의 제목 가림, 모바일 넘침, 목차 이동 후 뒤로가기 혼동 및 FAQ 실패 후
오래된 링크가 남는 위험을 검증한다. 공유 JS의 문의 분기는 보존한다.
문제가 있으면 이 작업의 화면·FAQ 분기·스타일 변경만 역패치하며 기존 사용자 변경은 보존한다.

## 미해결 항목

이번 UI의 main 반영·배포 대상 확인, 기존 운영 FAQ 문구 최종 검토·정책 승인과
운영 인수는 별도다. 최초 구현에서는 커밋·push·PR 생성·배포를 수행하지 않았다.
후속 사용자 승인에 따라 이슈 #75의 `feature/75` 커밋·push 및 PR 생성·Codex 리뷰 요청을 진행한다. 병합·배포는 승인 범위가 아니다.

## 완료 조건

승인 시안과 이동 동작, 오류·재시도 및 모바일 검증 증거를 남겼다. 관련 테스트와
check를 실행·분류했으며 고객센터·출시 PRD를 실제 로컬 상태로 갱신했다.
