# 상품 카테고리·헤더 검색·가격 정렬

상태: 완료 · 로컬 구현·검증 완료, main 미반영

## 목표

승인한 계획에 따라 제품 제목과 둥근 카테고리 버튼, 헤더 아래 펼쳐지는 검색,
신상품·가격 낮은순·높은순 정렬을 제공한다.

## 하지 않는 일

카테고리 데이터와 상품 카드·상세·구매 흐름을 바꾸지 않는다. 마이그레이션,
새 의존성, 브랜치 전환·커밋·push·PR 생성·배포는 하지 않는다.

## 현재 증거

- 현재 `feature/73` 작업 트리에는 기존 사용자 변경과 FAQ 변경이 있다. 이를 보존한다.
- 상품 탐색은 공개 검색·카테고리 API와 URL의 q/category/page를 사용한다.
- 서버는 24개 단위로 최신순만 제공하며 기존 Service 3인자 호출이 있다.

## 결정

- 실제 공개 카테고리와 순서를 재사용하며 전체 버튼을 제공한다.
- 본문 검색 폼·버튼과 카테고리 select를 제거하고 헤더 검색 패널로 이동한다.
- 검색 패널은 Enter 또는 열린 상태의 돋보기로 제출하고 Escape·닫기로 취소한다.
- API와 URL의 선택 sort는 NEWEST/PRICE_ASC/PRICE_DESC이며 생략 시 최신순이다.
- 검색·카테고리·정렬 변경은 페이지를 초기화하고 다른 적용 조건은 보존한다.
- 동일 가격은 등록일·ID 내림차순으로 정렬한다. 기존 응답과 공통 오류를 재사용한다.

## 작업 분해

- [x] 현재 구현 조사와 계획 확정
- [x] UI·헤더 검색과 서버 정렬 구현
- [x] JS·Java·브라우저·하네스 검증
- [x] 회귀 검토와 PRD 갱신

## 진행 상황

- 2026-11-29: 사용자 구현 요청과 작업 전 상태를 확인했다. 현재 체크아웃에서 기존 변경을 보존한다.
- 2026-11-29: UI·헤더 검색·가격 정렬을 구현했다. JS 103개, 전체 Java 271개와 H2·격리 MySQL 상품 탐색 10개가 실패·skip 없이 통과했다. 신규 Java 테스트 3개만 기존 발견 목록과 대조 후 등록했다.
- 2026-11-29: Chrome 320/390/620/768/1024/1440px에서 가로 넘침·헤더/검색창/제품 제목 겹침 없음과 키보드·해시·뒤로가기·조건 조합·오류 복구를 확인했다. 합성 API와 상품을 사용하며 실제 Toss Payments·S3를 호출하지 않았다.
- 2026-11-29: 전체 check는 기존 아키텍처 3개·보안 1개 예외만 BASELINED다. 서버 정렬을 고정 쿼리로 선택하는지, 문답·카테고리 이름의 텍스트 렌더링, 검색 초안 분리, 공유 헬퍼·기존 사용자 변경 보존을 검토했다. 상품 탐색·출시 PRD의 후속 구현 상태와 남은 출시 작업을 갱신했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `git status --short` | PASS | 기존 변경과 현재 브랜치 확인 |
| `node --test src/test/js/*.test.cjs` | PASS | 번들 Node 사용, 전체 103개 통과. `build/harness/product-discovery-js.log` |
| `./gradlew test` | PASS | Java 271개 실패·skip 0개. `build/harness/product-discovery-full-java.log` |
| `python3 build/harness/product-discovery-mysql.py` | PASS | 일회용 tmpfs MySQL 8.4.10 탐색 10개 통과, 테스트 컨테이너만 종료. `build/harness/product-discovery/mysql-results.txt` |
| `node build/harness/product-discovery-browser.cjs` | PASS | 번들 Node·Playwright와 Chrome sandbox 사용. `build/harness/product-discovery/browser-results.txt` 및 화면 PNG |
| `./scripts/harness check` | BASELINED | Java 271개 실패·skip 0개, migrations·docs·harness-self-check·entropy·smoke·eval PASS. 기존 아키텍처 3개·보안 1개 예외 유지. `build/harness/product-discovery/check.log` |
| `git diff --check` | PASS | 공백 오류 없음 |

doctor의 로컬 환경 내용 확인은 SKIPPED다. 화면 캡처는
`build/harness/product-discovery/products-1440.png`, `products-390.png`,
`header-search-390.png`에 있다. 브라우저는 합성 상품·API로 UI를 검증했으며,
격리 MySQL과 전체 Java는 실제 Repository 조회로 정렬·필터·페이지 경계를 검증했다.

## 위험과 롤백

검색 패널의 초점·해시 복원, 지연 응답의 덮어쓰기, 필터 변경 시 검색 초안의 오적용,
가격 동률의 페이지 순서를 검증한다. 이 작업의 변경만 역패치하고 기존 변경을 보존한다.

## 미해결 항목

main 반영·배포 대상 확인 및 기존 운영 정책 승인·활성화는 별도다.
최초 구현은 현재 체크아웃과 기존 사용자 변경을 보존했고 커밋·push·PR 생성·배포를 수행하지 않았다.
2026-11-30 후속 사용자 승인에 따라 [이슈 #77](https://github.com/JooonWooKim/nanacocoa-service/issues/77)의 `feature/77` 커밋·push와 PR 생성·Codex 리뷰 요청을 진행한다. 병합·배포는 별도다.

## 완료 조건

승인한 화면·검색·정렬과 기존 예외 처리를 검증하고 하네스 결과를 분류했다.
상품 탐색·출시 PRD를 실제 로컬 구현 상태에 맞게 갱신했다.
