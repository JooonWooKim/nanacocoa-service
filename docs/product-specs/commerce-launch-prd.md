# 나나코코아 커머스 출시 PRD

| 항목 | 내용 |
| --- | --- |
| 상태 | 기술 개발·검증 우선 · 판매자 운영 기준 협의는 후순위 대기(실제 출시 전 필수) |
| 배송비 표준안 | [기본 3,000원·상품 합계 100,000원 이상 무료](../runbooks/shipping.md#주문당-배송비)를 작업 브랜치에서 구현했다. 기준을 비우면 모든 주문에 기본 요금을 적용한다. 승인 배송·반품 원문 대조와 운영 반영은 남아 있다. |
| 단일 서버 준비 | [Lightsail 4GB 운영 구성](../runbooks/lightsail-4gb-deployment.md)과 로컬 상품 저장소를 PR #150으로 반영했다. Compose 병합·MySQL 기동·Caddy 이미지 경로는 격리 검증했다. 실서버 용량·복구·도메인·정책·실결제 인수는 남아 있다. |
| 마이페이지 점검 | [마이페이지](../design-docs/PRD.md)와 [복구](account-recovery-prd.md)의 회원별 실패 제한 및 PBKDF2 통일은 PR #144로 반영했다. 실제 MySQL 이행과 브라우저 복원은 배포 전에 확인한다. |
| 기준일 | 2026-12-27 원격 main `cdd8072` · [PR #151](https://github.com/JooonWooKim/nanacocoa-service/pull/151) 병합 · [PR #150](https://github.com/JooonWooKim/nanacocoa-service/pull/150) 병합 후 메인 영상 반영 · 2026-12-19 main 기록 `eef37b4d9890bdedb4db1336c334fb37769f23f5` · [PR #149](https://github.com/JooonWooKim/nanacocoa-service/pull/149) 병합 |
| 대상 | 구매 회원, 배송·환불 운영자, 출시 승인 담당자 |
| 배송 운영 UI 기준 | [이슈 #79](https://github.com/JooonWooKim/nanacocoa-service/issues/79) · [PR #81](https://github.com/JooonWooKim/nanacocoa-service/pull/81)로 `main` 반영 (`e377995`) |
| FAQ UI 기준 | [이슈 #75](https://github.com/JooonWooKim/nanacocoa-service/issues/75) · [PR #76](https://github.com/JooonWooKim/nanacocoa-service/pull/76)로 `main` 반영 (`bcf77f1`) |

## 목표

구매 회원은 바로 구매 후 주문·결제 결과를 다시 확인하고 배송 조회와 취소·반품 신청을 할 수 있다. 운영자는 결제가 확정된 주문을 출고하고, 출고 여부와 반품 검수 결과에 따라 환불·재입고를 처리할 수 있다. 첫 공개 출시는 아래 P0 인수 기준 충족을 목표로 한다.

## 우선순위와 구현 순서

| ID | 우선순위 | 기능 | main 반영 상태 | 남은 출시 작업 |
| --- | --- | --- | --- | --- |
| OPS-DEPLOY | P0 운영 준비 | [HTTPS 배포·DB 복구](../runbooks/production-deployment.md) | PR #145로 main 반영. Compose 병합·Caddy 설정·격리 MySQL 복원·스크립트 검증 완료 | 서버·DNS·키·정책 승인, 후보별 리허설과 [운영 인수](production-release-preflight-prd.md) |
| P0-E2E | 구현된 기술 시나리오 검증 완료 | [구매·환불·재입고 종단 검증](p0-commerce-e2e-prd.md) | [이슈 #32](https://github.com/JooonWooKim/nanacocoa-service/issues/32), main `afc8cc2` 기준 `feature/32` 구현을 [PR #33](https://github.com/JooonWooKim/nanacocoa-service/pull/33)로 main 반영 완료 (`3ed0c59`). PRD 12개 시나리오에 Java/JS·HTTP·Safari 증거 연결. 확인창 취소/수락·전체 배송/반품·환불 복구 PASS | 운영 정책 승인·실데이터·배포 대상 인수는 별도 |
| OPS-HEALTH | main 반영 완료 / 운영 확인 잔여 | [상태 확인 계약 정비](health-check-prd.md) | [이슈 #30](https://github.com/JooonWooKim/nanacocoa-service/issues/30), main `de5c595` 기준 `feature/30` 로컬 구현. Actuator 정합화·실제 HTTP 4개·전체 엄격 191개 PASS 후 health 실패 기준선 제거. PR #31로 main 반영 완료 | 환경 smoke와 다른 기술부채는 별도 |
| OPS-RELEASE-READINESS | P0 · main 반영 완료 | [배포 검증 재현성과 PR 품질 검사](release-readiness-prd.md) | [이슈 #50](https://github.com/JooonWooKim/nanacocoa-service/issues/50) · 공용 설정과 격리 Compose 검증 완료. [PR #51](https://github.com/JooonWooKim/nanacocoa-service/pull/51) 병합 후 [main 품질 검사](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/45515506630) 통과 | 실제 운영 배포 대상 인수 |
| OPS-RELEASE-PREFLIGHT | P0 · main 반영 완료 | [운영 배포 사전점검](production-release-preflight-prd.md) | [이슈 #52](https://github.com/JooonWooKim/nanacocoa-service/issues/52), `feature/52` · 후보·환경이 일치하는 6가지 운영 배포 증거를 읽기 전용으로 대조. [PR #53](https://github.com/JooonWooKim/nanacocoa-service/pull/53) 병합 | 실제 운영 대상 증거 확보와 운영 담당자 인수 |
| OPS-RELEASE-REHEARSAL | P0 · main 반영 및 격리 검증 완료 | [배포 후보 격리 리허설](release-rehearsal-prd.md) | [이슈 #67](https://github.com/JooonWooKim/nanacocoa-service/issues/67) · 후보 `a818ec7`의 기동·재시작·합성 DB 복원과 사전점검 증거 호환성 PASS · [PR #68](https://github.com/JooonWooKim/nanacocoa-service/pull/68) 병합 | 출시할 후보 SHA로 리허설 재실행, 운영 증거 확보 |
| OPS-RELEASE-EVIDENCE | P0 · main 반영 완료 | [배포 사전점검 증거 자동 수집](release-evidence-prd.md) | [이슈 #69](https://github.com/JooonWooKim/nanacocoa-service/issues/69) · [PR #70](https://github.com/JooonWooKim/nanacocoa-service/pull/70) 병합. main의 Quality 아티팩트 게시·다운로드와 BASELINED 보존 확인 | 기준선 승인과 운영 인수 증거 확인 |
| OPS-RELEASE-ROLLBACK | P0 · main 반영 및 격리 검증 완료 | [배포 후보 롤백 리허설](release-rollback-prd.md) | [이슈 #71](https://github.com/JooonWooKim/nanacocoa-service/issues/71) · 실제 커밋과 합성 스키마 후보에서 이전 앱 복원 및 주문 조회 PASS · [PR #72](https://github.com/JooonWooKim/nanacocoa-service/pull/72) 병합 | 실제 출시 후보·이전 버전 확정과 운영 승인 |
| OPS-MYSQL-ISOLATION | P0 · main 반영 및 격리 검증 완료 | [기본 Compose MySQL 포트 격리](mysql-port-isolation-prd.md) | [이슈 #73](https://github.com/JooonWooKim/nanacocoa-service/issues/73) · 기본·디버그 전환 및 합성 데이터 보존 PASS · [PR #74](https://github.com/JooonWooKim/nanacocoa-service/pull/74) 병합 | 배포 대상 구성 적용 |
| OPS-MYSQL-QUALITY | P0 · main 반영 완료 | [격리 MySQL 8.4 품질 검사](mysql-quality-gate-prd.md) | [이슈 #54](https://github.com/JooonWooKim/nanacocoa-service/issues/54), `feature/54` · [PR #55](https://github.com/JooonWooKim/nanacocoa-service/pull/55)로 준비 문서 main 반영. MySQL 8.4.10에서 이행·JPA·주문·재고·결제 67개 검증 | [PR #56](https://github.com/JooonWooKim/nanacocoa-service/pull/56) 병합. H2·MySQL GitHub PR 검사 통과 |
| OPS-ORDER-PAYMENT-OBS | P0 · main 반영 완료 | [주문·결제 장애 추적](order-payment-observability-prd.md) | [이슈 #57](https://github.com/JooonWooKim/nanacocoa-service/issues/57), `feature/57` · 요청 번호, 오류 화면과 로그 연결, 자동 복구 식별, 비식별 해결 자료와 권장 테스트 | [PR #58](https://github.com/JooonWooKim/nanacocoa-service/pull/58) 병합 `c1def14` · H2·MySQL PR 검사 통과. 배포 대상 인수 대기. Slack 접수·회신은 아래 후속 작업에서 추적 |
| OPS-PAYMENT-SUMMARY | P0 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [미확정 결제·환불 현황 요약](payment-operations-summary-prd.md) | [이슈 #89](https://github.com/JooonWooKim/nanacocoa-service/issues/89) · [PR #90](https://github.com/JooonWooKim/nanacocoa-service/pull/90) 병합 · 복구 시각별 전체 건수와 지연, 해당 거래 목록 연결. Java 279개·격리 MySQL 14개·HTTP·Chrome PASS | 배포 대상의 현황 표시와 조회 성능 확인 |
| OPS-PAYMENT-RECOVERY-METRICS | P0 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [미확정 결제·환불 복구 결과 지표](payment-recovery-metrics-prd.md) | [이슈 #91](https://github.com/JooonWooKim/nanacocoa-service/issues/91) · [PR #92](https://github.com/JooonWooKim/nanacocoa-service/pull/92) 병합 · 유형·실행 경로·결과별 복구 횟수와 소요 시간. Java 281개·격리 MySQL 70개 PASS | 배포 대상의 내부 수집 인수 |
| OPS-SLACK-INCIDENT | P1 · 모의 구현 · main 반영 완료 | [Slack 장애 접수와 해결 자료 회신](slack-incident-intake-prd.md) | [이슈 #59](https://github.com/JooonWooKim/nanacocoa-service/issues/59) · `feature/59` · 서명·권한 확인, 중복 없는 접수, 기존 해결 자료를 원래 스레드로 회신 | HTTP·작업자 12개 검증. [PR #60](https://github.com/JooonWooKim/nanacocoa-service/pull/60) 병합 · H2·MySQL PR 검사 통과. 실제 Slack 연결·운영 인수 대기 |
| OPS-SLACK-REPLY-PILOT | P1 · main 반영 완료 / 실제 인수 BLOCKED | [장애 자료 실제 Slack 회신 파일럿](slack-incident-reply-pilot-prd.md) | [이슈 #65](https://github.com/JooonWooKim/nanacocoa-service/issues/65) · 고정 합성 승인 미확정 사례와 모의 HTTP 10개 통과 · [PR #66](https://github.com/JooonWooKim/nanacocoa-service/pull/66) 병합 | 승인된 테스트 설정 확보와 실제 테스트 회신 |
| OPS-INCIDENT-ANALYSIS | P1 · 모의 구현 · main 반영 완료 | [주문·결제 AI 장애 분석](incident-analysis-prd.md) | [이슈 #61](https://github.com/JooonWooKim/nanacocoa-service/issues/61) · `feature/61` · 모의 모델로 근거가 연결된 원인 후보·다음 확인 절차 출력 | 세 장애 유형과 계약·한도 집중 검사 9개 통과. [PR #62](https://github.com/JooonWooKim/nanacocoa-service/pull/62) 병합 · H2·MySQL PR 검사 통과. 실제 모델·운영 인수 대기 |
| OPS-INCIDENT-LIVE-PILOT | P1 · main 반영 완료 / 실제 인수 BLOCKED | [장애 분석 실제 모델 파일럿](incident-analysis-live-pilot-prd.md) | [이슈 #63](https://github.com/JooonWooKim/nanacocoa-service/issues/63) · `feature/63` · 명시적 로컬 실행, 합성 장애 3종, 후보·근거 검증과 호출 한도 | 모의 HTTP 11개 통과. 전용 키 미설정으로 실제 호출 0회. [PR #64](https://github.com/JooonWooKim/nanacocoa-service/pull/64) 병합 · H2·MySQL PR 검사 통과. 실제 인수 대기 |
| SEC | P0 | [세션 보안](session-security-prd.md) | PR #15 병합. 세션 쓰기 전반의 CSRF 보호, POST 로그아웃, 로그인 세션 ID 회전 구현. PR #149에서 로그인 실패 제한과 오류 통일 반영 | 이슈 #32 기술 회귀 완료. 배포 대상 최종 검증은 별도 |
| PAY | P0 | [결제 환경 분리와 모의 PG 검증](payment-environment-prd.md) | 결제 승인·취소·조회·복구 구현. PR #17의 환경 분리·모의 PG와 PR #21의 주문 제출 멱등성 병합. [PR #23](https://github.com/JooonWooKim/nanacocoa-service/pull/23)으로 [미확정 거래 운영 조회·개별 복구](payment-operations-prd.md) 구현·검증 및 main 반영 완료 | 미확정 거래 점검 담당자·문의 대응 절차 승인, 모의 PG·RETURN 기술 종단 검증은 이슈 #32에서 완료. 운영 설정·배포 대상 인수 별도 |
| 첫 판매 구매 동선·배송비 | P0 · main 반영 | [첫 판매 인수 계획](../exec-plans/active/mvp-first-sale-release.md) | 상품 선택 후 가입·로그인해 주문서로 복귀. 서버가 주문별 적용 배송비를 저장하고 최초 결제 총액을 승인·전체 환불에 사용. V22로 기존 주문 총액 보존 | [판매자 정책·배송비 승인](mvp-seller-policy-draft.md), 최종 후보 품질·사전점검 및 제한 실구매 |
| 첫 판매 정책·배송비 사전검사 | P0 · main 반영 | [구현 PRD](first-sale-policy-shipping-check-prd.md) | [PR #115](https://github.com/JooonWooKim/nanacocoa-service/pull/115) 병합 (`ad22943`) · 서버 기동 없이 정책·배송비 대조. 합성 CLI와 Java 308개 PASS, 전체 하네스 BASELINED | 판매자 승인본으로 최종 후보 검사, 운영 사전점검 및 제한 실구매 |
| 첫 판매 공개 경로 점검 | P0 · main 반영 | [구현 PRD](first-sale-public-path-check-prd.md) | [PR #117](https://github.com/JooonWooKim/nanacocoa-service/pull/117) 병합 (`9615897`) · 공개 GET 5개로 구매자 상품·가입 상태 대조. 합성 HTTP 12개와 격리 앱 검증 PASS, 전체 하네스 BASELINED | 승인된 운영 대상·상품·정책 값으로 점검하고 실제 결제·환불 검증 |
| 첫 판매 공개 경로의 신규 주문 접수 상태 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-public-order-intake-check-prd.md) | [이슈 #131](https://github.com/JooonWooKim/nanacocoa-service/issues/131) · 선택 옵션으로 기존 공개 조회에 주문 접수 상태 대조 추가 · 합성 HTTP 17개 및 격리 Spring 접수 가능·중지 검증 통과 | 최종 후보에서 공개 전 접수 가능과 중지 리허설의 접수 중지 확인 |
| 첫 판매 결제 설정 상태 점검 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-payment-configuration-check-prd.md) | [이슈 #137](https://github.com/JooonWooKim/nanacocoa-service/issues/137) · 결제 설정 상태만 공개하고 선택 옵션으로 기대값을 대조 · 합성 HTTP 19개, Java 313개 및 격리 Spring 통과 | 최종 후보의 결제 설정 확인과 승인된 주문의 실제 결제·환불 인수 |
| 첫 판매 주문서 결제 불가 안내 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-checkout-payment-availability-prd.md) | [이슈 #139](https://github.com/JooonWooKim/nanacocoa-service/issues/139) · 새 주문서에서 결제 비활성 안내·재확인 및 기존 주문 복귀 유지 · JavaScript 19개 파일, 격리 Chrome 390px·1280px 각 9개 시나리오 통과 | 최종 후보의 실제 결제·환불과 주문서 안내 인수 |
| 첫 판매 실결제·전체 환불 증거 대조 | P0 · 구현·검증 완료 · main 반영 | [구현 PRD](first-sale-payment-acceptance-check-prd.md) | [PR #119](https://github.com/JooonWooKim/nanacocoa-service/pull/119) 병합 (`b7084f5`) · 같은 후보·대상·시험 주문의 승인액·전체 환불액·구매자 확인 기록 비교 · 합성 11개와 사전점검 8개 통과 · 전체 하네스 `BASELINED` | 승인된 운영 시험 주문에서 실제 자료 확보, `PAYMENT` 인수 및 배포 승인 |
| 첫 판매 취소·반품·환불 정책 배포 설정 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-return-policy-deployment-prd.md) | [이슈 #135](https://github.com/JooonWooKim/nanacocoa-service/issues/135) · 승인 파일의 읽기 전용 전달과 택배사 파일 동시 적용 · 격리 시험 주문에서 외부 정책으로 배송비 포함 85,000원 모의 전액 환불 확인 | 판매자 승인 원문과 정책 파일을 대조해 최종 후보에 적용하고 실제 시험 주문의 환불 확인 |
| 첫 판매 출고·배송 안내 증거 대조 | P0 · 구현·검증 완료 · main 반영 | [구현 PRD](first-sale-shipping-acceptance-check-prd.md) | [PR #121](https://github.com/JooonWooKim/nanacocoa-service/pull/121) 병합 (`c9124c2`) · 같은 시험 주문의 출고, 배송 정보 및 구매자 알림 연결 대조 · 합성 10개와 기존 회귀 19개 통과 · 전체 하네스 `BASELINED` | 승인된 운영 시험 주문의 실제 출고·배송 안내 자료 확보 및 인수 |
| 첫 판매용 택배사 배포 설정 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-shipping-carriers-deployment-prd.md) | [이슈 #133](https://github.com/JooonWooKim/nanacocoa-service/issues/133) · 승인 파일을 읽기 전용으로 전달하는 선택 Compose 설정 · Docker 마운트, Spring 기동·오류, Chrome 모의 출고·배송 안내 통과 | 승인 파일을 최종 후보의 모든 앱에 적용하고 시험 주문의 출고·배송 안내 확인 |
| 첫 판매 통합 인수 사전점검 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-integrated-preflight-prd.md) | [이슈 #122](https://github.com/JooonWooKim/nanacocoa-service/issues/122) · 같은 후보·대상의 시험 주문에 결제·배송 확인과 운영 사전점검 여섯 항목을 종합 · 합성 10개와 기존 회귀 39개 통과 · 전체 하네스 `BASELINED` | 승인된 정책 원문을 포함한 최종 후보와 시험 주문 자료로 사전점검 및 출시 승인 |
| 첫 판매 공개 경로와 통합 사전점검 연결 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-public-path-preflight-prd.md) | [이슈 #141](https://github.com/JooonWooKim/nanacocoa-service/issues/141) · 판매 공개용 통합 실행에 익명 공개 조회 일곱 건을 포함 · 합성 HTTP와 격리 Spring 접수 가능·중지 검증 통과 | 승인 대상의 공개 경로와 실제 시험 주문 자료를 같은 실행에서 검증 |
| 메인 사이드 메뉴 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [디자인 기준](../../DESIGN.md) | [이슈 #152](https://github.com/JooonWooKim/nanacocoa-service/issues/152) · 햄버거 버튼과 왼쪽 메뉴 복원 · 모바일과 기본 화면에서 열기·닫기, 상품 이동 및 영상 재생 확인 · [검증 기록](../exec-plans/completed/home-menu.md) | 배포 후보에서 상품 진입 확인 |
| 메인 영상 | P0 · 구현·검증 완료 · main 반영 | [디자인 기준](../../DESIGN.md) | 로고와 IMG_2893.MOV 기반 무음 반복 영상으로 홈 구성 · Chrome 390px·1280px 및 영상 HTTP 206 확인 · 상품 목록 직접 진입 · [검증 기록](../exec-plans/completed/home-video.md) | 배포 후보에서 재생 및 상품 진입 경로 확인 |
| 첫 판매 고객 화면 디자인 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [나나코코아 디자인 기준](../../DESIGN.md) | 홈·상품·계정·장바구니·주문서·결제 결과·주문·알림에 고객 화면 전용 테마 적용 · Chrome 390px·1280px 각 7개 구매 종단 및 9개 화면 검사 통과 · 전체 하네스 `BASELINED` · [검증 기록](../exec-plans/completed/storefront-mvp-design.md) | 승인 정책과 실제 상품을 포함한 최종 배포 후보로 구매 동선 화면 인수 |
| 첫 판매 신규 주문 접수 일시 중지 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-order-intake-pause-prd.md) | [이슈 #125](https://github.com/JooonWooKim/nanacocoa-service/issues/125) · 새 주문과 재고 예약을 차단하고 기존 주문 재시도·결제·출고·환불 경로 유지 · Java 310개·격리 MySQL 90개·Chrome 2개 화면 크기 통과 · 전체 하네스 `BASELINED` | 운영 후보의 전체 인스턴스에 중지·재개 반영 및 ROLLOUT 인수 |
| 첫 판매 상품 상세·장바구니 주문 중지 안내 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-order-intake-notice-prd.md) | [이슈 #127](https://github.com/JooonWooKim/nanacocoa-service/issues/127) · 공개 접수 상태 조회와 주문서 진입 전 안내·재확인 · Java 311개·JS 파일 18개·Chrome 2개 화면 크기 통과 · 전체 하네스 `BASELINED` | 최종 운영 후보에서 접수 중지 화면 확인 |
| 첫 판매 주문 상태 알림 배포 설정 | P0 · 로컬 구현·검증 완료 · main 반영 대기 | [구현 PRD](first-sale-order-notifications-deployment-prd.md) | [이슈 #129](https://github.com/JooonWooKim/nanacocoa-service/issues/129) · 기본 비활성, 시작 시각 전달과 기동 검증 · Chrome 가입·구매 등 7개 및 결제·출고·환불 알림 링크 통과 · Java 311개 PASS, 전체 하네스 `BASELINED` | 승인 시작 시각을 최종 후보의 전체 인스턴스에 적용하고 시험 주문의 알림 인수 |
| POLICY | 구현 완료 · 판매자 승인 대기 | [서비스 안내·약관·가입 동의](service-policy-prd.md) | [이슈 #28](https://github.com/JooonWooKim/nanacocoa-service/issues/28)의 정책 조회·원문 보존·가입 동의 검증/원자적 저장·화면을 구현. 파일 조회 전환과 V10 이력 이행은 [PR #29](https://github.com/JooonWooKim/nanacocoa-service/pull/29)로 main 반영. 첫 출시 승인표와 원문 초안을 작성 | 원문·필수 항목·배송비·반품 조건 승인 및 운영 설정 대조 후 가입 활성화 |
| RETURN | P0 출시 검증 | [취소·반품·환불](cancellation-return-prd.md) | [이슈 #26](https://github.com/JooonWooKim/nanacocoa-service/issues/26)의 신청·운영 승인·회수·검수·환불·복구·재입고 및 재신청 키 수정이 [PR #27](https://github.com/JooonWooKim/nanacocoa-service/pull/27)으로 main 반영 완료. Codex 재리뷰 지적 없음 | 브라우저 확인창·환불·재입고 및 기술 종단은 이슈 #32에서 완료. 정책 승인·설정·운영 활성화 별도 |
| RETURN-WORK-QUEUE | P0 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 취소·반품 대기 작업함](return-work-queue-prd.md) | [이슈 #95](https://github.com/JooonWooKim/nanacocoa-service/issues/95) · [PR #96](https://github.com/JooonWooKim/nanacocoa-service/pull/96) 병합 · 단계별 대기 집계와 접수 순서 조회. Java 283개·격리 MySQL 72개·Chrome PASS | 배포 대상 정책·업무 인수 |
| STOCK | P0 출시 검증 | 재고·품절 관리 | PR #9 병합. 재고 예약·판매 확정·해제·검수 재입고 구현 | RETURN·PAY 기술 회귀는 이슈 #32에서 완료. 배포 대상 실재고 대조·등록과 판매 활성화는 대기 |
| STOCK-REVIEW | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 재고 점검 목록](inventory-review-prd.md) | [이슈 #93](https://github.com/JooonWooKim/nanacocoa-service/issues/93) · [PR #94](https://github.com/JooonWooKim/nanacocoa-service/pull/94) 병합 · 이름·판매 상태 검색 및 페이지 조회. Java 282개·격리 MySQL 71개·Chrome PASS | 배포 대상 실재고 대조 |
| STOCK-ADJUSTMENT-HISTORY | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 재고 조정 이력](inventory-adjustment-history-prd.md) | [이슈 #103](https://github.com/JooonWooKim/nanacocoa-service/issues/103) · [PR #104](https://github.com/JooonWooKim/nanacocoa-service/pull/104) 병합 · 수동 재고 조정 전후 값과 관리자 조회. Java 289개·격리 MySQL 78개·Chrome PASS | 배포 대상 V21 적용·실재고 대조 |
| STOCK-CSV-RECONCILE | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 실재고 CSV 대조](inventory-csv-reconcile-prd.md) | [이슈 #105](https://github.com/JooonWooKim/nanacocoa-service/issues/105) · [PR #106](https://github.com/JooonWooKim/nanacocoa-service/pull/106) 병합 · 파일과 현재 판매 가능 수량을 읽기 전용으로 대조. Java 292개·격리 MySQL 81개·Chrome 및 GitHub 품질 검사 통과 | 배포 대상의 실재고 대조·등록과 판매 활성화 |
| STOCK-CSV-ADJUSTMENT | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 실재고 CSV 선택 조정](inventory-csv-adjustment-prd.md) | [이슈 #107](https://github.com/JooonWooKim/nanacocoa-service/issues/107) · [PR #108](https://github.com/JooonWooKim/nanacocoa-service/pull/108) 병합 · 차이 행 선택과 확인, 기존 버전 검사와 조정 이력. Java 293개·격리 MySQL 82개·Chrome 및 GitHub 품질 검사 통과 | 배포 대상의 실재고 대조·등록과 판매 활성화 |
| STOCK-SALE-ACTIVATION | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [운영자 판매 활성화 대상 점검 및 선택 적용](inventory-sale-activation-prd.md) | [이슈 #109](https://github.com/JooonWooKim/nanacocoa-service/issues/109) · [PR #110](https://github.com/JooonWooKim/nanacocoa-service/pull/110) 병합 · 판매 중지·양수 재고 상품 후보 조회와 선택 전환, 버전 검사 및 조정 이력. Java 296개·격리 MySQL 85개·Chrome 및 GitHub 품질 검사 통과 | 배포 대상 V21 적용·실재고 대조와 등록·판매 승인 및 활성화 |
| STOCK-ACCEPTANCE-RECONCILE | P0 출시 검증 후속 · 구현 및 기술 검증 완료 · main 반영 | [재고·판매 상태 출시 인수 대조](inventory-acceptance-reconcile-prd.md) | [이슈 #111](https://github.com/JooonWooKim/nanacocoa-service/issues/111) · [PR #112](https://github.com/JooonWooKim/nanacocoa-service/pull/112) 병합 · 기대 수량과 공개 판매 상태 대조, 결과 JSON 저장. Java 299개·격리 MySQL 88개·Chrome 및 GitHub 품질 검사 통과 | 배포 대상의 실제 재고·판매·구매 인수 |
| ORDER | P0 출시 검증 | 내 주문 목록·상세 조회 | PR #11 병합. [본인 주문 목록·상세](order-history-prd.md) 구현 및 배송 조회 연결 | RETURN 상태·소유권·재로그인·기존 주문 기술 회귀 완료. 배포 대상 인수 별도 |
| SHIP | P0 출시 검증 | 배송 관리 | 배송 구현 커밋 `125e46e`와 [Tabler 운영 UI](shipping-admin-ui-prd.md) [PR #81](https://github.com/JooonWooKim/nanacocoa-service/pull/81)가 main에 병합 | 기존 V6·SEC·RETURN 회귀와 UI 브라우저·배송 집중 테스트 PASS. 운영 택배사 설정·실데이터 대조·배포 인수 |
| SHIP-CSV-CHECK | P0 배송 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [출고 송장 CSV 사전검사](shipping-csv-check-prd.md) | [이슈 #97](https://github.com/JooonWooKim/nanacocoa-service/issues/97) · [PR #98](https://github.com/JooonWooKim/nanacocoa-service/pull/98) 병합 · 기존 출고 기준에 따른 행별 검증과 상세 연결. Java 284개·격리 MySQL 73개·Chrome PASS | 배포 대상 택배사 설정·실제 송장 파일 확인 |
| SHIP-CSV-DISPATCH | P0 배송 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [선택한 CSV 송장 일괄 출고 등록](shipping-csv-dispatch-prd.md) | [이슈 #99](https://github.com/JooonWooKim/nanacocoa-service/issues/99) · [PR #100](https://github.com/JooonWooKim/nanacocoa-service/pull/100) 병합 · 선택 확인 및 기존 출고 API 기반 행별 결과·재시도. Java 285개·격리 MySQL 74개·Chrome PASS | 배포 대상 파일·인계 인수 |
| SHIP-CSV-RECONCILE | P0 배송 운영 후속 · 구현 및 기술 검증 완료 · main 반영 | [출고 CSV 결과 대조](shipping-csv-reconcile-prd.md) | [이슈 #101](https://github.com/JooonWooKim/nanacocoa-service/issues/101) · [PR #102](https://github.com/JooonWooKim/nanacocoa-service/pull/102) 병합 · 원본 CSV와 최신 저장 송장 비교 및 주문 상세 연결. Java 286개·격리 MySQL 75개·Chrome PASS | 배포 대상 송장·인계 대조 |
| CART | P1 · main 반영 완료 | [회원 장바구니·복수 상품 주문](cart-prd.md) | [이슈 #34](https://github.com/JooonWooKim/nanacocoa-service/issues/34), main `3ed0c59` 기준 `feature/34` 로컬 구현. 서버 저장·선택 checkout·승인 후 정리 및 복구/경합 검증 | PR #35 병합 완료 · 배포 대상 인수·운영 승인 별도 |
| ACCOUNT-ADDRESS | P1 · main 반영 완료 | [회원 배송지·checkout 선택](shipping-address-prd.md) | [이슈 #36](https://github.com/JooonWooKim/nanacocoa-service/issues/36), main `8ae5def` 기준 `feature/36` 구현. 주소록·기본 포인터·버전/재전송 방어·checkout 기본 자동 입력·주문 스냅샷 유지 | PR #37 병합 완료 · 배포 대상 인수·운영 승인 별도 |
| ACCOUNT-RECOVERY | P1 · main 반영 완료 | [이메일 비밀번호 복구](account-recovery-prd.md) | [이슈 #38](https://github.com/JooonWooKim/nanacocoa-service/issues/38) · 익명 요청·DB 제한·SMTP/모의 발송·일회용 토큰·모든 세션 만료·화면 구현. RECOVERY-01~10 PASS · [PR #39](https://github.com/JooonWooKim/nanacocoa-service/pull/39) 병합 | 실제 발송 공급자 선정·배포 대상 인수·운영 활성화 |
| DISCOVERY-SEARCH | P1 · main 반영 완료 | [상품 검색·카테고리 관리](product-discovery-prd.md) | [이슈 #40](https://github.com/JooonWooKim/nanacocoa-service/issues/40) · 공개 검색·페이지, 운영자 카테고리 관리, DISCOVERY-01~06 PASS · [PR #41](https://github.com/JooonWooKim/nanacocoa-service/pull/41) 병합. 카테고리 버튼·헤더 검색·가격 정렬은 [PR #78](https://github.com/JooonWooKim/nanacocoa-service/pull/78)로 병합 | 배포 대상 검증 |
| DISCOVERY-SUPPORT | P1 · main 반영 완료 | [고객센터 FAQ·1:1 문의](customer-support-prd.md) | [이슈 #42](https://github.com/JooonWooKim/nanacocoa-service/issues/42) · 공개 FAQ, 회원 문의·본인 주문 연결 및 운영자 답변, SUPPORT-01~06 PASS · [PR #43](https://github.com/JooonWooKim/nanacocoa-service/pull/43) 병합. 후속 FAQ 화면은 [PR #76](https://github.com/JooonWooKim/nanacocoa-service/pull/76)로 병합 | 배포 대상 검증·운영 문구 검토·정책 승인 |
| DISCOVERY-NOTIFY | P1 · main 반영 완료 | [사이트 내 주문 상태 알림](order-notification-prd.md) | [이슈 #44](https://github.com/JooonWooKim/nanacocoa-service/issues/44) · 거래 확정 알림, 회원 알림함, 운영자 재시도 · [PR #45](https://github.com/JooonWooKim/nanacocoa-service/pull/45) 병합 | 배포 대상 인수·시작 시각 확정 및 활성화 |
| DISCOVERY-SUPPORT-PHOTO | P1 · main 반영 완료 | [최초 문의 사진 첨부](customer-support-prd.md) | [이슈 #87](https://github.com/JooonWooKim/nanacocoa-service/issues/87) · V24, 회원·운영자 비공개 조회, 제출 키와 미리보기. Java·JS·격리 MySQL과 실제 HTTP 합성 검증 통과. [PR #146](https://github.com/JooonWooKim/nanacocoa-service/pull/146)의 JPEG 방향 보정은 Java 통합 테스트로 검증 | 보관·파기 정책, DB 백업 용량과 배포 대상 인수 |
| DISCOVERY-SUPPORT-NOTIFY | P1 · main 반영 완료 | [1:1 문의 최초 답변 알림](support-reply-notification-prd.md) | [이슈 #46](https://github.com/JooonWooKim/nanacocoa-service/issues/46) · 확정 답변 알림·문의 상세 연결·운영자 재처리 · [PR #47](https://github.com/JooonWooKim/nanacocoa-service/pull/47) 병합 | 배포 대상 인수·시작 시각 확정 및 활성화 |
| DISCOVERY-RESTOCK-NOTIFY | P1 · main 반영 완료 | [품절 상품 재입고 알림](restock-notification-prd.md) | [이슈 #48](https://github.com/JooonWooKim/nanacocoa-service/issues/48) · 회원 신청·확정 재입고·사이트 알림 · [PR #49](https://github.com/JooonWooKim/nanacocoa-service/pull/49) 병합 | 배포 대상 인수·시작 시각 확정 및 활성화 |
| DISCOVERY-SUPPORT-FOLLOW-UP | P1 · main 반영 및 기술 검증 완료 | [1:1 문의 추가 질문과 답변](support-follow-up-prd.md) | [이슈 #83](https://github.com/JooonWooKim/nanacocoa-service/issues/83) · `feature/83` · 추가 질문과 답변 각 1회, 추가 답변 대기 조회, 사이트 알림. H2 전체 275개·격리 MySQL 22개·HTTP·Chrome PASS · [PR #84](https://github.com/JooonWooKim/nanacocoa-service/pull/84) 병합 | 배포 대상 V19 적용·알림 시작 시각 확인 |
| DISCOVERY-FAQ-EDITOR | P1 · main 반영 및 기술 검증 완료 | [운영자 FAQ 초안 편집과 미리보기](faq-editor-prd.md) | [이슈 #85](https://github.com/JooonWooKim/nanacocoa-service/issues/85) · `feature/85` · 공용 초안, 순서·미리보기, 동시 저장 보호, 검토용 JSON. Java 278개·격리 MySQL 12개·HTTP·Chrome PASS · [PR #86](https://github.com/JooonWooKim/nanacocoa-service/pull/86) 병합 | 배포 대상 V20 적용, FAQ 운영 문구 검토 및 배포 |

1. SEC·PAY·RETURN·POLICY와 상태 확인 정비, 이슈 #32의 모의 PG와 구매·환불 12개 기술 시나리오가 main에 반영됐다. P1의 장바구니, 배송지 주소록, 이메일 비밀번호 복구, 상품 탐색, FAQ·1:1 문의와 기존 사이트 알림이 main에 반영됐다. [이슈 #83](https://github.com/JooonWooKim/nanacocoa-service/issues/83)의 추가 대화와 알림은 [PR #84](https://github.com/JooonWooKim/nanacocoa-service/pull/84)로 main에 반영됐다. 운영 인수·정책 승인은 남아 있다.
2. 판매자 정보·배송비·취소/반품 조건 협의와 운영 약관 작성·승인은 후순위로 미룬다. 이를 다음 기능 구현의 선행 작업으로 선택하지 않는다. 판매자 협의 대기 중에도 기술 검증과 운영 기준에 의존하지 않는 P1 기능 준비·구현을 진행할 수 있다. P1의 기존 우선순위는 유지한다.
3. [운영 배포 사전점검](production-release-preflight-prd.md)은 [PR #53](https://github.com/JooonWooKim/nanacocoa-service/pull/53)으로 main에 반영됐다. 실제 후보에 대한 운영 검토는 대기 중이다.
4. [격리 MySQL 8.4 품질 검사](mysql-quality-gate-prd.md)는 [PR #56](https://github.com/JooonWooKim/nanacocoa-service/pull/56)으로 main에 반영됐다. H2·MySQL GitHub 검사도 통과했다.
5. [주문·결제 장애 추적](order-payment-observability-prd.md)은 [PR #58](https://github.com/JooonWooKim/nanacocoa-service/pull/58)로 main에 반영됐다. 요청 번호로 해당 기록을 찾고, 관련 코드·절차와 권장 검사를 해결 자료로 묶는다. 운영 담당자 인수를 이어서 추적한다. [Slack 장애 접수와 해결 자료 회신](slack-incident-intake-prd.md)은 [PR #60](https://github.com/JooonWooKim/nanacocoa-service/pull/60)로 main에 반영됐다. [주문·결제 AI 장애 분석](incident-analysis-prd.md)은 [PR #62](https://github.com/JooonWooKim/nanacocoa-service/pull/62)로 모의 구현이 main에 반영됐다. [장애 분석 실제 모델 파일럿](incident-analysis-live-pilot-prd.md)은 [PR #64](https://github.com/JooonWooKim/nanacocoa-service/pull/64)로 main에 반영됐다. 전용 프로젝트에서 합성 실제 호출을 인수한다. [장애 자료 실제 Slack 회신 파일럿](slack-incident-reply-pilot-prd.md)은 `feature/65`에 구현했다. 실제 테스트 스레드 인수와 Slack 이벤트 수신은 후속으로 추적한다.
6. [배포 후보 격리 리허설](release-rehearsal-prd.md)은 [PR #68](https://github.com/JooonWooKim/nanacocoa-service/pull/68)로 main에 반영됐다. 출시 후보가 확정되면 해당 SHA의 `REHEARSAL` 행을 발급해 운영 배포 사전점검에 넣는다.
   [증거 수집 명령](release-evidence-prd.md)은 같은 후보의 GitHub `QUALITY` 행을 대조해 이 입력을 생성한다. [병합 후 Quality 실행](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/45945499074)의 아티팩트를 내려받아 BASELINED 보존을 확인했다.
   [CI 계약](../runbooks/ci.md)의 JavaScript·Python 잡은 PR #147로 main에 반영됐다. 같은 main 실행 시도에서 네 잡의 성공과 증거 수집을 확인한다.
   [롤백 리허설](release-rollback-prd.md)은 후보 이행 전후의 결제 키·멱등성 정보 보존을 확인하고, 이전 버전 앱으로 복원된 주문을 읽어 배포 승인 검토에 필요한 기술 증거를 남긴다.
7. [첫 판매 정책 초안과 승인표](mvp-seller-policy-draft.md)의 판매자 정보, 가입 동의, 배송비·출고·취소·반품·환불 조건을 우선 확인한다. [정책·배송비 사전검사](first-sale-policy-shipping-check-prd.md)를 승인 원문과 실효 설정으로 실행하고, [공개 경로 점검](first-sale-public-path-check-prd.md)으로 배포 대상의 판매·가입 상태를 대조한다. 실재고와 결제 설정을 인수한 뒤 승인된 제한 실구매의 [결제·전체 환불 증거](first-sale-payment-acceptance-check-prd.md)와 [출고·배송 안내 증거](first-sale-shipping-acceptance-check-prd.md)를 확보한다. 같은 후보에서 [첫 판매 통합 인수 사전점검](first-sale-integrated-preflight-prd.md)을 실행한다.
8. [이슈 #85](https://github.com/JooonWooKim/nanacocoa-service/issues/85)의 FAQ 초안 편집과 미리보기는 [PR #86](https://github.com/JooonWooKim/nanacocoa-service/pull/86)로 main에 반영됐다. 검토용 파일을 내보낼 수 있고, 공개 FAQ는 검토 후 배포한 카탈로그를 계속 사용한다. 운영 인수는 남아 있다.
9. [이슈 #105](https://github.com/JooonWooKim/nanacocoa-service/issues/105)의 실재고 CSV 대조가 [PR #106](https://github.com/JooonWooKim/nanacocoa-service/pull/106)으로 `main`에 반영됐다. 재고 화면에서 조회 시점의 판매 가능 수량과 차이를 확인한 뒤 기존 상품별 등록을 진행한다. 배포 대상의 V21 적용·실재고 대조·등록·판매 활성화는 남아 있다.
10. [이슈 #107](https://github.com/JooonWooKim/nanacocoa-service/issues/107)의 실재고 CSV 선택 조정이 [PR #108](https://github.com/JooonWooKim/nanacocoa-service/pull/108)으로 `main`에 반영됐다. 대조 후 운영자가 고른 행을 기존 재고 저장과 조정 이력에 연결하며 충돌과 응답 유실을 행별로 확인할 수 있다. 배포 대상의 V21 적용·실재고 대조·등록·판매 활성화는 남아 있다.
11. [이슈 #109](https://github.com/JooonWooKim/nanacocoa-service/issues/109)의 판매 활성화 대상 조회와 선택 전환이 [PR #110](https://github.com/JooonWooKim/nanacocoa-service/pull/110)으로 `main`에 반영됐다. 운영자가 실재고를 등록하고 판매 승인을 확인한 상품을 골라 전환한다. 배포 대상의 실제 판매 활성화는 남아 있다.
12. [이슈 #111](https://github.com/JooonWooKim/nanacocoa-service/issues/111)의 재고·판매 상태 인수 대조가 [PR #112](https://github.com/JooonWooKim/nanacocoa-service/pull/112)로 `main`에 반영됐다. 운영자가 검토 목록의 기대 수량과 공개 판매 상태를 조회 시점의 값과 비교하고 JSON 결과를 보관할 수 있다. 실제 배포 대상 인수는 남아 있다.
13. 운영 공개와 롤백 준비 시 [신규 주문 접수 일시 중지](first-sale-order-intake-pause-prd.md)의 적용·재개와 기존 주문 후속 처리 가능 여부를 확인한다. [상품 상세·장바구니 주문 중지 안내](first-sale-order-intake-notice-prd.md)도 공개 구매 동선에서 대조한다.
14. 제한 실구매 전에 [주문 상태 알림 배포 설정](first-sale-order-notifications-deployment-prd.md)으로 승인된 시작 시각을 적용한다. 시험 주문을 진행하며 결제·출고·환불 안내가 같은 주문 상세로 연결되는지 확인한다.
15. 제한 실구매와 판매 공개 전에 [공개 경로 점검](first-sale-public-order-intake-check-prd.md)을 접수 가능 기대값으로 실행한다. 주문 중지 리허설에서는 접수 중지를 기대값으로 확인한다.
16. 첫 시험 주문 출고 전에 [택배사 배포 설정](first-sale-shipping-carriers-deployment-prd.md)을 적용하고 배송 관리에서 승인된 택배사 목록을 확인한다. 구매자 주문 상세에서 배송 상태와 송장 조회 또는 복사를 대조한다.
17. 시험 주문을 시작하기 전에 [취소·반품·환불 정책 배포 설정](first-sale-return-policy-deployment-prd.md)으로 승인된 원문과 처리 설정을 대조해 같은 정책 버전을 적용한다. 시험 주문의 신청과 최초 결제액 기준 전체 환불을 확인한다.
18. 판매 공개 전 [결제 설정 상태](first-sale-payment-configuration-check-prd.md)를 공개 경로 점검으로 확인한다. 승인된 제한 실구매에서 결제와 전체 환불 결과를 별도로 대조한다.
19. [주문서 결제 불가 안내](first-sale-checkout-payment-availability-prd.md)는 결제 비활성 리허설에서 확인한다. 승인된 최종 후보에서 새 주문 진입과 기존 주문 복귀를 대조한다.
20. 판매 공개 결정 전에 [공개 경로 포함 통합 사전점검](first-sale-public-path-preflight-prd.md)을 실행해 현재 구매 가능 상태와 기존 인수 증거를 함께 확인한다.

[이슈 #89](https://github.com/JooonWooKim/nanacocoa-service/issues/89)의 결제·환불 현황 요약을 `feature/89`에서 구현·검증했다. 기존 개별 복구 화면에서 전체 미확정 건수, 최장 지연과 대상 목록을 확인할 수 있다. [PR #90](https://github.com/JooonWooKim/nanacocoa-service/pull/90)으로 `main`에 반영했다. 배포 대상 환경에서 현황 표시와 조회 성능 확인이 남아 있다.

[이슈 #91](https://github.com/JooonWooKim/nanacocoa-service/issues/91)의 복구 결과 지표를 [PR #92](https://github.com/JooonWooKim/nanacocoa-service/pull/92)로 `main`에 반영했다. 결제 운영 화면의 현재 대기 현황과 함께 로컬 JMX에서 복구 처리량·결과·소요 시간을 확인한다. 배포 대상의 내부 수집 인수는 남아 있다.

[이슈 #93](https://github.com/JooonWooKim/nanacocoa-service/issues/93)의 운영자 재고 점검 목록이 [PR #94](https://github.com/JooonWooKim/nanacocoa-service/pull/94)로 `main`에 반영됐다. 상품명과 판매 상태로 점검 대상을 좁힐 수 있다. 실제 수량은 배포 대상에서 실사 결과와 대조한다.

[이슈 #95](https://github.com/JooonWooKim/nanacocoa-service/issues/95)의 대기 작업함이 [PR #96](https://github.com/JooonWooKim/nanacocoa-service/pull/96)으로 `main`에 반영됐다. 단계별 건수를 확인하고 접수 순서대로 기존 신청 상세를 확인할 수 있다. 배포 대상 정책 승인과 운영 인수는 남아 있다.

[이슈 #97](https://github.com/JooonWooKim/nanacocoa-service/issues/97)의 출고 송장 CSV 사전검사가 [PR #98](https://github.com/JooonWooKim/nanacocoa-service/pull/98)로 `main`에 반영됐다. 실제 택배사 설정 적용과 송장 파일 대조는 배포 대상 인수에서 진행한다.

[이슈 #99](https://github.com/JooonWooKim/nanacocoa-service/issues/99)의 선택 송장 일괄 출고가 [PR #100](https://github.com/JooonWooKim/nanacocoa-service/pull/100)으로 `main`에 반영됐다. 배송 현황과 실제 물품 인계는 배포 대상에서 대조한다.

[이슈 #101](https://github.com/JooonWooKim/nanacocoa-service/issues/101)의 출고 CSV 결과 대조가 [PR #102](https://github.com/JooonWooKim/nanacocoa-service/pull/102)로 `main`에 반영됐다. 파일의 송장과 현재 저장 값을 다시 비교할 수 있으며, 실제 택배사 인계 확인은 배포 대상에서 진행한다.

[이슈 #103](https://github.com/JooonWooKim/nanacocoa-service/issues/103)의 운영자 재고 조정 이력이 [PR #104](https://github.com/JooonWooKim/nanacocoa-service/pull/104)로 `main`에 반영됐다. 배포 대상 V21 적용과 실제 수량 대조는 남아 있다.

[기본 Compose MySQL 포트 격리](mysql-port-isolation-prd.md)는 배포 적용 시 기본 구성의 MySQL 호스트 게시를 제거한다. 배포 대상의 구성 적용과 접근 확인은 운영 인수에서 추적한다.

2026-11-26 주문·결제 장애 추적 검증에서 H2 Java 268개, 격리 MySQL 8.4.10 집중 68개, 실제 모의 PG HTTP 종단 6개가 통과했다. Chrome checkout의 승인 거절 요청 번호를 정형 로그와 확인했으며 같은 번호로 비식별 해결 자료를 생성했다. 전체 하네스는 기존 구조·보안 예외가 유지된 `BASELINED`다. 로컬 검증 근거와 남은 운영 인수 범위는 실행 기록에서 추적한다. [구현·검증 실행 기록](../exec-plans/completed/order-payment-observability-implementation.md)

2026-11-30 주문·결제 화면을 현재 `feature/73` 작업 트리의 `fa35242` 기준으로 개편했다.
데스크톱 2열·모바일 1열 주문서, 실제 상품별 금액과 필수 동의 팝업을 제공한다.
Chrome에서 바로 구매, 복수 상품 모의 결제, 결제창 실패 후 동일 주문 재시도,
동의 누락 차단과 로그아웃 시 개인정보 제거를 확인했다. 이번 UI의 main 반영과
실제 결제·운영 배포 대상 인수는 대기 중이다. [구현·검증 기록](../exec-plans/completed/checkout-layout.md)

2026-11-21 다음 P0 기술 작업을 [이슈 #32](https://github.com/JooonWooKim/nanacocoa-service/issues/32)의
[종단 검증 PRD](p0-commerce-e2e-prd.md)로 준비했다. `feature/32`의 문서는 로컬 미커밋이다.
준비 check는 기존 구조·보안 예외만 BASELINED이며 Java 191개 실패·skip 0개다.
실행 중인 Compose 앱이 없어 smoke는 SKIPPED다. 실제 브라우저·격리 MySQL 종단 검증과
기존 RETURN 후반 BLOCKED·운영 승인 잔여 항목은 유지한다.
[준비 기록](../exec-plans/completed/p0-commerce-e2e-preparation.md)에 범위와 증거를 남긴다.

2026-11-21 이슈 #32 잔여 검증을 Safari 네이티브 제어로 완료했다.
환불·재입고 확인창의 취소/수락, 실제 구매부터 출고·배송 완료·반품·회수·검수·환불·
재입고·구매자 재로그인까지 통과했다. 환불 지연 후 개별 복구, 확정 실패 후 같은 사유의
재시도, 검수 불합격 재입고 차단도 실제 화면으로 확인했다. DB·고객/관리자 응답·PG 호출
횟수를 대조했다. PRD의 12개 기술 시나리오는 브라우저·HTTP·Java/JS 증거로 PASS다.
반려 후 재신청/재전송 서버 회귀를 1개 추가해 발견 목록만 늘리고 실패 기준선은 유지했다.
[완료 실행 기록](../exec-plans/completed/issue-32-commerce-e2e.md)과
[시나리오별 결과](p0-commerce-e2e-prd.md)를 참고한다.
이 변경과 추가 검증 기록은 로컬 미커밋·main 미반영이다. 운영 정책·활성화·배포·
운영 Compose 스택 인수는 완료 처리하지 않는다. 테스트 서버의 runtime smoke와 구분한다.

이슈 #32 최종 검증은 Java 192개·MySQL 집중 67개·HTTP 6개·Safari 종단과 확인창·
JS/Python 검증이 PASS다. 최종 check는 기존 구조/보안 예외만 BASELINED다.
검증 서버 runtime smoke는 PASS이며 운영 Compose 스택 인수와 구분한다.
이 검증의 기능적 BLOCKED는 해소했고 운영 정책·배포·main 반영은 미완료로 유지한다.

2026-11-22 현재 head `9e393e4`의 Codex 코드 리뷰가 지적 없음으로 완료됐고
미해결 리뷰 스레드가 없음을 확인한 뒤 사용자 요청에 따라 [PR #33](https://github.com/JooonWooKim/nanacocoa-service/pull/33)를 main에 병합했다.
병합 커밋은 `3ed0c59bf49c47426e0d92805adfa2e8c3fac114`이며 GitHub API와 origin/main fetch로 확인했다.
이슈 #32의 검증 도구·회귀·문서가 main에 반영됐으며 기존 P1 구현 순서를 유지한다.
운영 정책 승인·실데이터·배포 대상 인수·실거래 활성화는 미완료로 유지한다.
아래와 이전 문단의 main 미반영/로컬 미커밋 표현은 당시 기록이다. 이번 상태 갱신은 로컬 미커밋이다.

### 후순위 운영 작업 · 판매자 협의 대기

2026-11-20 사용자 요청에 따라 실제 운영 기준 확정은 기술 개발·검증보다 뒤로 미룬다.
기능 미구현으로 취급하거나 임의의 정책으로 대체하지 않는다. 판매자와 협의 가능한 시점에 재개하며 실제 출시·해당 기능 운영 활성화 전에는 완료해야 한다.

| 작업 | 현재 상태 | 재개 조건·완료 기준 |
| --- | --- | --- |
| 판매자·문의처 및 개인정보 처리 기준 확정 | 후순위 · 판매자 협의 대기 | 판매자가 실제 정보·처리 방식·문의 경로를 확인 |
| 배송 범위·택배사·출고 기한·배송비 확정 | 후순위 · 판매자 협의 대기 | 실제 배송 조건을 합의하고 서버 계산·설정과 대조 |
| 취소·반품·환불 운영 기준 확정 | 후순위 · 판매자 협의 대기 | 기간·비용·부담 주체·회수·검수·재신청 조건 합의 |
| 운영 정책 원문 작성·검토·적용 | 위 기준 확정 후 진행 | 이용약관·개인정보·선택 수신·판매자·배송/반품 안내를 파일로 작성하고 승인·버전 대조 |
| 운영 설정·가입 및 거래 활성화 | 정책 승인·최종 출시 검증 후 진행 | 운영 DB 원문 이행, 설정 대조·실재고 등록·배포 확인 후 명시적 활성화 |

첫 출시 범위는 회원 바로 구매, 주문별 적용 배송비와 송장 1개, 주문 전체 취소·반품·환불, 결제·출고·환불 사이트 알림이다. 상품·가입·내 주문·정책·문의로 구매 경로를 구성하고 접수 당시 상품 대금과 배송비를 결제·전체 환불에 사용한다. 장바구니는 기존 경로로 제공한다. 부분 출고·부분 환불과 자동 배송 상태 수집은 후속 범위다. [정책 초안과 승인표](mvp-seller-policy-draft.md)

## OPS-HEALTH · 상태 확인 계약 정비

2026-11-20 main de5c595 기준 feature/30에서 기존 health 테스트를 /actuator/health의
200/UP으로 정합화하고 /api/health 익명 허용을 제거했다. 실제 HTTP에서 정상/두 장애
매핑·내부 정보 비공개·인증/CSRF 경계를 검증했다. show-details/show-components/HTTP
매핑을 테스트 설정으로 덮어쓰거나 고정 UP 응답을 추가하지 않았다.
집중 6개와 전체 엄격 191개 실패·skip 0개를 확인한 뒤 해결된 실패/fingerprint만 제거했다.
준비·기존 기능 기록의 health 실패는 당시의 결과이며 현재 상태와 구분한다.
test-baseline·eval 63개는 PASS이고 check는 기존 구조/보안 예외만 BASELINED다. 환경 smoke는 실행 중인 Compose 스택이 없어 SKIPPED이며 운영 확인 완료로 취급하지 않는다. 자세한 결과는 [구현 기록](../exec-plans/completed/health-check-implementation.md)에 남긴다.
구현은 2026-11-21 [PR #31](https://github.com/JooonWooKim/nanacocoa-service/pull/31)로 main에 반영됐다(afc8cc2). 운영 배포/활성화는 하지 않았다.
판매자 운영 기준 협의 후순위와 RETURN 브라우저 후반·종단 검증 등 잔여 작업은 유지한다.

## STOCK · 재고와 품절 출시 검증

- 상품의 판매 상태는 공개 화면에 표시하고, 수량·예약 수량·버전은 관리자만 조회한다. 주문을 만들 때 판매 가능 재고를 예약한다. 현재 미결제 예약 만료는 15분이며 승인 결과가 불확실한 동안에는 예약을 유지한다.
- 승인 성공은 예약을 판매로 확정한다. 미결제 취소·만료, 승인 확정 실패 및 승인 보상 완료 시 예약을 한 번 해제한다. 결제 완료 후 전체 취소된 상품은 운영자가 검수 후 한 번 재입고한다.
- 출시 검증은 마지막 수량 동시 주문, 복수 품목의 전체 롤백, 승인과 만료의 경합, 검수 재입고 중복 방지를 포함한다. V5가 기존 상품을 재고 0개·판매 중지로 이행하므로 상품별 실재고 등록과 판매 활성화를 확인한다. [재고 운영 절차](../runbooks/inventory.md)

## P0 · 출시 전 요구사항

### ORDER · 주문 목록과 상세

- 마이페이지에서 본인 주문을 최근순으로 페이지 단위 조회한다. 목록에 주문 번호·일시·대표 상품·합계·상태를 표시하고 주문 없음, 조회 실패, 세션 만료 시 후속 행동을 안내한다.
- 상세에서 주문 당시 상품명·단가·수량·합계, 주문 당시 배송 정보, 결제 결과와 배송·취소·반품 상태를 보여준다. 결제 확인 중이면 새 결제를 유도하기 전에 주문에서 결과를 다시 확인할 수 있게 한다. 서버가 허용하는 후속 행동을 화면에 표시한다.
- **인수 기준** — 새로고침·재로그인 시 DB에 저장된 주문과 최신 상태를 조회한다. 상품 정보와 회원 배송지를 수정해도 과거 주문 정보는 그대로 조회된다. 미인증과 타인 주문 접근을 서버에서 거부하며 타인에게 주문 존재 여부나 배송 정보가 드러나지 않는다. 이전 버전의 주문은 실제 저장된 정보로 조회한다.

### SHIP · 관리자 출고와 구매자 배송 조회

[배송관리 구현 PRD](shipping-management-prd.md)에 상태 전이, 화면·서버 계약,
취소와의 경합, 출시 검증 기준을 정의한다.

[배송 운영 UI PRD](shipping-admin-ui-prd.md)는 배송 주문 표와 상세 패널 개편을 다룬다. 합성 주문으로 데스크톱·모바일 및 기존 저장·권한 복구 흐름을 검증했다. [PR #81](https://github.com/JooonWooKim/nanacocoa-service/pull/81)의 저장 중 재조회 지적을 수정하고 충돌 후 닫기 동작을 브라우저에서 검증했다. 개편은 main 병합 대기 중이다.

- 관리자는 주문 번호·배송 상태로 배송 준비 주문을 찾아 출고와 배송 완료를 기록한다. 출고에 택배사와 송장 번호를 요구하고 등록·수정 이력에 담당자, 시각, 사유를 남긴다. 배송 준비, 배송 중, 배송 완료는 주문·결제 상태와 별도로 표시한다.
- 구매자는 본인 주문에서 배송 상태, 택배사, 송장 번호와 출고 이후 제공되는 조회 링크를 확인한다. 운영자가 상태를 갱신하는 방식으로 첫 출시를 제안한다.
- **인수 기준** — 결제 확정 주문만 출고할 수 있고 미결제·결제 확인 중·취소 처리 중 주문의 출고를 서버가 차단한다. 동시 출고·취소 요청으로 출고와 출고 전 취소가 모두 확정되는 경우가 없어야 한다. 일반 회원의 운영 API 호출은 거부되고, 송장 수정 내역은 구매자 조회 화면에 반영된다.

### RETURN · 취소, 반품, 환불

PR #27의 Codex P2 지적에 따라 반려 후 동일 유형·사유 재신청의 요청 키를 최신 반려
신청 ID별로 분리했다. 최초 신청·응답 유실 재시도의 키 유지와 서버의 재신청 허용 판단은
유지한다. 이 리뷰 수정은 PR #27으로 main에 반영됐으며 최신 커밋 703fe60의 Codex 재리뷰는 지적 없음으로 완료됐다.
신규 폼 회귀 3개를 포함한 화면 테스트 8개는 PASS, 전체 check는 기존 health 실패
1개를 유지한 BASELINED다. 기존 브라우저 후반 검증·정책 승인 잔여 항목은 그대로 남는다.

[구현 PRD](cancellation-return-prd.md)와 [이슈 #26](https://github.com/JooonWooKim/nanacocoa-service/issues/26)의 기능을 feature/26에서 구현했다. 구매자 신청·관리자 승인·회수·검수·기존 환불·복구·재입고를 연결했으며 정책 미설정 시 차단한다. 반품 기간·비용·부담 주체·회수·검수·운영 판단 정책 승인은 운영 활성화 선행 조건이며 미승인 상태다. 기능 코드·문서는 PR #27(병합 커밋 0cee3be)으로 main에 반영됐다.

H2·격리 MySQL 8.4의 신청·출고 경합·환불·복구·재입고 집중 18개와 화면 제출·복귀 로직 5개를 검증했다. 전체 170개 중 기존 health 실패 1개가 남아 엄격 테스트는 FAIL, 최종 check는 BASELINED이며 신규 회귀는 없다. 당시 브라우저는 구매자 신청·관리자 승인·검수까지 확인했으나 모의 환불 확인창에서 도구 연결이 끊겨 후반이 BLOCKED였다. 2026-11-21 이슈 #32의 Safari 실제 확인창·전체 배송/반품 흐름으로 후반 검증을 완료했다. [구현 실행 기록](../exec-plans/completed/issue-26-return-implementation.md)에 증거를 남긴다. [준비 기록](../exec-plans/completed/issue-26-return-preparation.md)은 별도로 보존한다.

- 미결제 주문은 기존 주문 취소 API로 처리한다. 결제 완료 후 출고 전에는 전체 취소를, 출고 후에는 운영 정책에 따른 전체 반품을 신청할 수 있다. 고객 화면은 신청 사유, 반려 사유, 회수·검수 진행, 환불 확인 중·완료·실패 상태와 다음 행동을 안내한다.
- 관리자는 신청 목록에서 출고 기록을 확인하고 승인·반려, 반품 접수·회수·검수 결과를 처리한다. 운영자 권한과 처리 가능 상태를 검증한 뒤 기존 결제 취소·복구 로직을 재사용한다. 고객의 직접 API 요청에도 같은 출고·취소 정책이 적용된다.
- 반품 환불과 재입고를 각각 기록한다. 환불은 제공자 취소가 확인되면 완료 처리한다. 판매 가능 상품은 전체 취소 확정과 운영자 검수를 거쳐 기존 재입고 흐름으로 반영한다.
- **인수 기준** — 출고 전 취소, 출고 후 반품 승인·반려, 환불 타임아웃 후 복구, 검수 불합격을 재현한다. 새로고침·중복 제출·복구 중에도 동일 요청은 환불과 재입고를 각각 최대 한 번만 발생시킨다. 환불 완료와 재입고 가능 여부를 고객·관리 화면에서 각자의 권한 범위로 확인할 수 있다.

### PAY · 구매부터 결제 결과 복구까지 검증

- 바로 구매 → 배송 정보 입력 → 서버 가격으로 주문 생성 → Toss 콜백 → 결제 승인 → 주문 상세까지 연결한다. 성공·실패·확인 중 화면은 서버에 저장된 주문·결제 상태를 기준으로 표시한다. 주문 제출을 재전송해도 동일 구매 시도가 주문·예약을 추가로 생성하지 않도록 한다.
- 자동화 테스트는 모의 결제 제공자로 실행한다. 운영 결제는 운영 프로필과 명시적 활성화 설정에서만 가능하게 하고 환경별 키·대상 설정을 검증한다. 오래 머무르는 결제·환불 확인 중 상태를 운영자가 찾고 복구 결과를 확인할 수 있어야 한다. [결제 환경 운영 절차](../runbooks/payment-environment.md)
- 구현 완료 범위: 관리자는 미확정 승인·승인 보상·기존 결제 취소를 조회하고 거래별 복구를 실행할 수 있다. 이 기능의 환불 복구는 이미 접수된 거래를 대상으로 하며, 고객의 신규 취소·반품 신청과 운영 승인·검수는 PR #27의 RETURN 범위로 main에 반영됐다. 운영 정책 승인과 전체 종단 검증은 남아 있다.
- 구현·검증 근거: [미확정 거래 운영 구현 기록](../exec-plans/completed/issue-22-payment-operations.md). 관리자 운영 경로 검증은 완료됐으며 RETURN 연동과 전체 종단 검증, 운영 대응 절차 승인은 남아 있다.
- **인수 기준** — 아래 시나리오마다 고객 화면과 서버의 주문·결제·재고 결과를 대조한다. 테스트에는 가상 회원·주문을 사용한다.

| 시나리오 | 기대 결과 |
| --- | --- |
| 정상 승인 | 주문 상세에 결제 완료와 서버 금액 표시, 예약은 한 번 판매 확정 |
| 명시적 거절·승인 만료 | 실패 안내, 예약 한 번 해제, 재시도 가능 여부는 주문·재고 상태로 판정 |
| 승인 타임아웃 | 결과 확인 중 표시, 예약 유지, 재조회·복구 후 확정 상태로 수렴 |
| 주문 제출·성공 콜백 반복 | 동일 시도에 주문·예약·최종 승인 중복 없음 |
| 잘못된 금액·주문 또는 다른 회원 주문 | 승인과 판매 확정 차단, 적절한 오류 안내 |
| 세션 만료·새로고침·앱 재시작 | 로그인 복귀와 주문 재조회로 진행 상태 확인, 대기 시도 복구 |
| 결제 완료 후 전액 취소 | 제공자 취소 확정과 주문 환불 상태 일치, 재입고는 검수 절차에 따름 |

### SEC · 세션 보안

- [로그인 실패 제한](../exec-plans/completed/login-failure-limit.md)은 등록 여부와 무관하게 동일한 401을 반환하고 첫 실패부터 5분간 이메일별 5회 실패 후 남은 시간 동안 429로 차단한다. H2 및 격리 MySQL 8.4.10에서 병렬 차단·만료·성공 초기화를 검증했다. 배포 시 V25 적용과 모든 인스턴스의 정책 일치를 확인한다.

토큰 API와 화면 오류 복구 계약은 [세션 보안 구현 PRD](session-security-prd.md)를 따른다.

- 세션을 사용하는 브라우저의 상태 변경 요청에 CSRF 보호를 적용한다. 로그인·로그아웃·회원정보 수정·주문·결제·운영 관리 화면을 포함해 정상 요청에서 토큰을 전달하고, 토큰 누락 또는 만료에 대한 복구 동선을 제공한다.
- 로그아웃은 POST로만 처리하고 기존 세션을 폐기한다. 로그인 성공 시 세션 ID를 회전하고 이전 세션의 마이페이지 본인 확인 권한을 초기화한다. 로그인으로 복귀한 결제 흐름은 주문 소유권과 결제 상태를 다시 검증한다.
- **인수 기준** — 유효 요청은 성공하고 CSRF 토큰 누락·오류 요청은 거부된다. GET 로그아웃 요청은 인증 상태를 바꾸지 않는다. 로그인 전 ID와 로그아웃한 세션으로 보호 자원에 접근할 수 없다. 기존 회원 본인 확인과 결제 복귀 흐름을 회귀 검증한다. [세션 보안 구현·검증 기록](../exec-plans/completed/session-security.md)

### POLICY · 서비스 안내, 약관, 가입 동의

[PR #29](https://github.com/JooonWooKim/nanacocoa-service/pull/29)는 2026-11-20 main에 병합됐다.
[제품 명세 인덱스](index.md)·[구현 PRD](service-policy-prd.md)·[준비 기록](../exec-plans/completed/issue-28-policy-preparation.md)은 feature/28에 포함돼 있으며 PR #29로 main 반영 완료이다.

[구현 PRD](service-policy-prd.md)와 [이슈 #28](https://github.com/JooonWooKim/nanacocoa-service/issues/28)의 기능을 feature/28의 `accc632`에서 구현했다. 기준 main은 2026-11-19 확인한 `0cee3be`이며 PR #29로 main 반영 완료이다. 이후 가입 UI 개선과 파일 기반 정책 전환은 feature/28에 반영하며 PR #29로 main 반영 완료이다. 최초 V9 구현은 DB 게시와 동의 이력이었으며, 2026-11-20 후속 변경은 약관 파일 스냅샷 조회와 DB 동의 이력으로 분리한다. V10은 기존 동의 식별자·해시를 이행하고 원본 테이블을 보존한다. 게시 잠금 대신 불변 파일과 배포 전 버전 대조를 사용한다.

신규 가입은 기본 비활성이다. 승인 카탈로그와 `POLICY_SIGNUP_ENABLED=true`가 모두 필요하며 미준비 시 503으로 보류한다. 승인 원문·필수 항목·판매자/문의처·배송/반품 조건·기존 회원 적용은 확정하지 않았다. 운영 정책과 실제 배송·RETURN 설정 대조는 [정책 운영 절차](../runbooks/service-policy.md)의 운영 인수 항목이며 자동 승인하지 않는다.

정책 집중 13개는 H2에서 통과했고 핵심 12개와 기존 데이터 이행은 tmpfs MySQL 8.4.10에서 통과했다. 화면 회귀 7개와 브라우저의 필수 동의·선택 수신 거절 가입 및 원문 텍스트 표시를 확인했다. 전체 183개 중 기존 health 실패 1개가 남아 엄격 테스트는 FAIL이며 전체 check는 BASELINED다. POLICY 위험 평가 6개는 PASS다. 최종 check와 검증 범위는 [구현 실행 기록](../exec-plans/completed/issue-28-policy-implementation.md)에 기록하며 [준비 기록](../exec-plans/completed/issue-28-policy-preparation.md)은 별도 보존한다.

2026-11-19 후속 가입 UI는 모바일 테두리 폼·비밀번호 확인/표시·전체 동의·필수/선택
원문 펼침과 카카오 우편번호 검색을 제공한다. 기존 가입 API·서버 필수 동의 검증과
주소 필수 계약을 유지한다. 집중 Java 15개, 정책/폼 JavaScript 16개 및 5개 화면
너비의 가로 넘침 없음, 합성 정책에서 선택 수신 거절 가입을 확인했다.
외부 팝업의 실제 주소 선택은 자동화 브라우저 접근 제약으로 BLOCKED이며,
콜백·검색 장애·수동 주소 입력은 검증했다. [가입 UI 검증 기록](../exec-plans/completed/signup-responsive-ui.md).
기술 종단 검증은 우선 진행한다. 운영 원문과 조건 승인·정책 대조·가입 활성화는 판매자 협의 후 진행하는 후순위 출시 준비다.
후속 UI의 전체 183개 테스트에는 기존 health 실패 1개만 남아 BASELINED이며,
현재 전체 check는 H2 테스트 서버를 유지하는 동안 중지된 Compose 앱의 smoke로 FAIL이다.
문서·아키텍처·보안·마이그레이션 검사는 별도 확인하고 환경 실패를 제품 테스트 통과로 취급하지 않는다.

2026-11-20 파일 전환은 feature/28 반영·PR #29로 main 반영 완료이며 기존 API·UI·필수 동의 검증을 유지한다.
H2 집중 Java 19개와 오프라인 내보내기 3개, 기존 JS 4개 파일이 통과했다.
MySQL 8.4.10 집중 18개도 통과했고 전체 187개 중 기존 health 실패 1개만 남아 BASELINED다.
전체 check는 기존 Compose app 중지에 따른 smoke만 FAIL이다. 자세한 결과는 [파일 전환 실행 기록](../exec-plans/completed/policy-file-storage.md)에 기록한다.
운영 원문 승인·운영 DB 원문 파일 이행·전체 인스턴스 교체와 신규 가입 활성화는 후순위 운영 작업으로 보류한다. 판매자 협의 후 재개하며 출시 전에는 완료해야 한다.

- 가입·checkout·푸터에서 운영자가 확정한 서비스 약관·개인정보 안내·판매자와 문의처·배송비와 출고 기준·취소/반품/환불 정책을 확인할 수 있게 한다. 고객 신청 화면과 관리자 판단 기준에 같은 정책을 적용한다.
- 가입 화면에서 승인된 필수 항목과 선택 수신 동의를 구분해 제공하고, 동의가 필요한 항목의 문서 버전·동의 일시·선택 결과를 저장한다. 기존 회원의 동의 이력은 실제 기록에 근거하며 추가 동의가 필요한 경우 운영 정책에 따라 안내한다.
- **인수 기준** — 필수 동의가 누락된 가입은 서버가 거부하고 선택 수신을 거절해도 가입할 수 있다. 게시 내용과 가입 기록에서 문서 버전을 확인할 수 있으며, 배송·반품 신청 결과가 공지된 정책과 일치한다. 담당자가 원문과 적용 조건을 확인한 뒤 게시한다.

## P1 · 다음 단계 요구사항

| ID | 사용자 요구사항 | 인수 기준 |
| --- | --- | --- |
| CART | 회원이 상품을 담고 수량 변경·삭제·선택 후 복수 상품을 주문한다. | 새로고침·재로그인 후에도 본인 장바구니가 유지된다. checkout에서 서버가 가격과 재고를 재검증하고 변경된 품목을 안내한다. 성공한 주문의 선택 품목만 장바구니에서 정리한다. |
| ACCOUNT | 이메일 기반 계정 복구와 주소록 등록·수정·삭제, 기본 배송지 설정을 제공한다. checkout에서 저장된 배송지를 선택하거나 새 주소를 입력한다. | 복구 응답에 계정 존재 여부가 드러나지 않고, 만료되거나 사용한 복구 토큰으로 재설정할 수 없다. 배송지는 소유자만 변경하며 주소록 변경이 기존 주문 배송 정보에 영향을 주지 않는다. |
| DISCOVERY | 상품명 검색·카테고리·페이지 나누기, 실제 FAQ와 문의 처리, 주문·출고·환불 알림을 제공한다. | 검색 결과 없음과 오류를 구분해 표시한다. 사용자는 문의 접수와 답변을 확인한다. 상태 이벤트 재처리 시 같은 알림이 중복 발송되지 않으며, 발송 실패를 운영자가 확인할 수 있다. |

2026-11-29 [고객센터 FAQ 화면 개편](customer-support-prd.md)은 사용자 승인 시안에 따라
목차에서 안내 본문으로 이동하고 고정 로고 헤더와 뒤로가기를 제공하도록 로컬 구현했다.
뒤로가기는 사용자 요청에 따라 화살표만 표시하고 접근 가능한 이름은 `aria-label`로 제공한다.
전체 JS 100개·Java 268개와 Chrome 여섯 너비·키보드·직접 링크·오류 복구는 PASS이며
check는 기존 구조·보안 예외만 BASELINED다. 완료한 UI를 다음 미구현 기능으로
다시 선택하지 않는다. 이번 UI의 main 반영·배포 대상 확인과 기존 운영 문구 최종 검토·
정책 승인은 별도로 남는다. [구현·검증 기록](../exec-plans/completed/support-faq-layout.md).

2026-11-29 [상품 탐색 후속 개편](product-discovery-prd.md)은 현재 `feature/73`의 기준 커밋
`fa35242`에서 카테고리 버튼·헤더 검색·서버 가격 정렬을 로컬 구현했다. JS 103개,
H2·격리 MySQL 상품 탐색 10개와 Chrome 화면·탐색 회귀가 PASS다. 전체 Java 271개는
실패·skip 0개이며 check는 기존 구조·보안 예외만 BASELINED다.
[실행 기록](../exec-plans/completed/product-category-header-search.md)에 증거를 보관했다.
이번 후속 변경은 [이슈 #77](https://github.com/JooonWooKim/nanacocoa-service/issues/77)·`feature/77`에서 관리하며 main 미반영이다. 이미 구현한 UI·정렬을 다음 미구현 기능으로 다시
선택하지 않으며 main 반영·배포 검증과 기존 운영 인수·정책 승인은 별도로 남는다.

## 출시 승인 기준

- [ ] STOCK의 실재고 등록과 P0의 인수 기준을 완료하고, 구매자·관리자 브라우저 시나리오 증거를 남긴다.
- [ ] 모의 PG로 결제 중복·타임아웃·복구를 포함한 종단 시나리오를 통과하고, 운영 반영 전 결제 환경 설정을 확인한다.
- [ ] NC-TEST-001은 feature/30 로컬에서 해소했고 엄격 191개 실패·skip 0개를 확인했다. PR #31로 main 반영 완료이며 배포 대상에서의 최종 품질 검사·남은 아키텍처/보안 기준선 검토를 완료한다.
- [ ] 임시 MySQL 8.4에서 Flyway와 JPA 검증, 기존 주문 이행, 백업·복원을 확인한다. 테스트는 실제 Toss Payments·S3를 호출하지 않는다.
- [ ] 운영자가 배송·취소·반품·환불 정책, 고객 안내 문구, 미확정 거래 확인 및 대응 절차를 승인한다.

### 2026-12-18 구매 경로 재검증

`db26ed9` 기반 로컬 변경에서 비회원의 상품·장바구니 가입 복귀, 배송지와 주문서 기본 제출, 결제 SDK 다운로드 지연 후 재시도를 보완했다. [첫 판매 계획](../exec-plans/active/mvp-first-sale-release.md)과 [종단 절차](../runbooks/commerce-e2e.md)에 따라 Chromium 390px·1280px 각각 9개, HTTP 6개, 격리 MySQL 91개, JavaScript 140개를 통과했다. 배송비 3,000원을 포함한 바로 구매 85,000원과 장바구니 86,000원은 주문별 모의 승인 1회였다. 바로 구매는 출고 후 전액 환불했다. 미병합 상태이며 운영 정책 승인, 실재고 및 운영 설정 인수, 실결제·환불, 최종 후보의 품질·복원·롤백과 공개 승인 증거가 남아 있다.

### 2026-12-07 첫 판매 구매 동선과 배송비

기준은 원격 `main` `6d993b1`과 동일한 구현 시작 시점의 로컬 기반이다. 로컬 `feature/111`에서 상품 선택 후 가입·로그인 복귀, 배송비 조회·재확인, 결제 완료에서 주문 상세 이동을 구현했다. `V22`는 주문에 배송비를 추가하고 기존 주문 총액을 보존한다. 새 주문은 접수 당시 배송비를 `totalAmount`에 포함하고 재시도·결제·전체 환불에 같은 금액을 사용한다.

Java 302개와 격리 MySQL 8.4 89개를 통과했다. 모의 PG를 사용한 Chrome 390px·1280px에서 각 7개 시나리오를 검증했다. 바로 구매 85,000원과 장바구니 86,000원을 승인했고, 바로 구매의 전액 환불과 사이트 알림을 확인했다. [PR #113](https://github.com/JooonWooKim/nanacocoa-service/pull/113)이 Harness check와 MySQL 8.4 quality를 통과하고 원격 `main`에 병합됐다(`ed401bc`). 판매자 승인 원문·배송비, 최종 출시 후보의 원격 `QUALITY`·격리 리허설과 운영 실결제·배포 증거는 대기 중이다. [첫 판매 실행 기록](../exec-plans/active/mvp-first-sale-release.md)

구현에는 기존 Controller → Service/Facade → Repository 흐름과 `SuccessMessage`, `NanacocoaException`, `ErrorCode`를 적용한다. 스키마 변경은 새 Flyway 버전으로 추가하고 결제·재고·배송 경합은 집중 테스트와 평가 카탈로그에 연결한다. 로그와 검증 증거에는 결제 키, 세션 값, 고객 주소·연락처 원문을 남기지 않는다.

### 2026-11-24 공용 설정 검증 결과

원격 `main` `9fc3234`에 `feature/50`의 로컬 변경을 적용한 깨끗한 체크아웃으로 검증했다. 배송 관리와 결제 복구 기록의 링크를 정리한 뒤 문서 검사가 통과했다. Java 264개와 평가 63개가 통과했고 전체 하네스는 기존 구조·보안 예외만 유지한 BASELINED다.

공용 설정으로 만든 격리 Compose 후보에서 앱·MySQL 8.4·Redis 기동과 health, V18 이행, 재시작과 합성 주문·결제·동의 백업·복원을 확인했다. 신규 가입과 실결제 기본 비활성, 별도 테스트 프로필의 합성 가입·모의 PG 구매도 확인했다. 실제 GitHub 검사, 운영 배포 대상 인수와 운영 활성화는 대기 중이며 **운영 배포는 보류**한다. [구현 및 검증 기록](../exec-plans/completed/release-readiness-implementation.md)

[PR #51](https://github.com/JooonWooKim/nanacocoa-service/pull/51)의 첫 GitHub 품질 검사에서는 주문 생성 응답의 만료 시각과 DB에서 조회한 시각의 정밀도 차이로 Java 테스트 1개가 실패했다. 예약 만료 시각을 기록할 때 DB와 같은 마이크로초 단위로 맞추고, H2와 격리 MySQL 8.4에서 첫 응답·재요청·조회·DB 값이 일치하는지 확인했다. 수정분의 GitHub 검사와 운영 배포 대상 인수는 대기 중이다. [회귀 수정 기록](../exec-plans/completed/pr-51-reservation-expiry-precision.md)

### 2026-11-25 최신 main 격리 재검증

`34f9153`에서 Chrome 합성 가입·로그인, 저장 배송지, 복수 상품 83,000원과 바로 구매 41,000원 모의 결제를 재검증했다. 승인 호출은 주문당 한 번이었고 동일 주문 제출 키의 만료 시각이 일치했다. 격리 Compose의 재시작·백업·복원과 병합 후 GitHub 품질 검사도 통과했다. 구매 기능 6/6, 배포 준비 2/6을 확인했으며 판매자 정책 승인, 운영 서버·실재고 인수, 운영 결제 검증, 최종 배포·공개가 남아 있다. [main 품질 검사](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/45515506630)

### 2026-12-07 신규 회원 가입·결제 재검증

원격 `main` `6d993b1`과 동일한 앱 소스로 Chrome의 신규 회원 구매 경로 6/6을 확인했다. 필수 동의 누락 요청은 거부됐고 선택 수신을 거절한 합성 회원은 가입·로그인했다. 같은 브라우저에서 바로 구매 41,000원과 장바구니 두 상품 83,000원의 모의 결제를 완료했다. 주문별 승인 1회, 수량만큼 재고 차감, 예약 수량 정리, 주문 상세 재조회와 타 회원 접근 차단을 확인했다. [실행 기록](../exec-plans/completed/mvp-signup-checkout-e2e.md)

이 검증의 구매 경로 통과율은 100%이며 마지막 배포 준비 집계는 2/6이다. 현 후보의 원격 품질 결과는 `BASELINED`로 확인했다. 동일 후보의 기준선 승인·격리 리허설과 판매자 정책 승인, 운영 대상·실재고 인수, 운영 결제 검증, 배포 승인·롤백 준비는 운영 증거로 추적한다. [현 후보 품질 검사](https://github.com/JooonWooKim/nanacocoa-service/actions/runs/47714610330)

### 2026-11-26 운영 배포 사전점검 결과

[이슈 #52](https://github.com/JooonWooKim/nanacocoa-service/issues/52)의 읽기 전용 명령을 로컬에 구현했다. 합성 CLI 검증 8개와 Java 265개가 통과했고 전체 check는 기존 구조·보안 예외를 유지한 BASELINED다. 후보 `34f9153`은 품질 검사와 격리 리허설 증거가 확인됐다. 운영 인수 증거 네 가지가 남아 2/6 충족, BLOCKED로 판정했다. main 반영과 실제 운영 인수는 대기 중이고 운영 배포는 보류한다. [사전점검 구현 기록](../exec-plans/completed/production-release-preflight-implementation.md)

## 운영 결정이 필요한 항목

판매자와의 실제 운영 기준 협의는 후순위다. 아래 항목은 즉시 개발할 기능 목록이 아니며, 판매자 협의 시 재개하고 출시 전 확정한다.

| 결정 | 제안 또는 확인할 내용 | 결정 역할 |
| --- | --- | --- |
| 배송 범위와 요금 | 사용 택배사, 출고 기한, 지역 제한, 기본·추가 요금 확정. 요금이 있다면 주문 생성 시 서버 합계에 반영 | 배송 운영·제품 |
| 취소·반품 조건 | 신청 가능 시점, 반품비 및 부담 주체, 회수·검수 기준, 환불 안내 시점 확정 | 고객 운영·제품 |
| 안내 및 동의 | 판매자·문의처, 게재할 문서 원문, 필수·선택 동의, 기존 회원 적용 방식 확정 | 서비스 운영·정책 검토 |
| 미확정 거래 운영 | 확인 중 거래를 점검하는 담당자와 문의 대응·재처리 기준 확정 | 결제 운영 |

## 근거 문서

- [2026-10-24 로컬 구매 흐름 점검](../quality/LOCAL_COMMERCE_AUDIT_2026-10-24.md)
- [현재 아키텍처](../../ARCHITECTURE.md)
- [주문 조회 구현 기록](../exec-plans/completed/order-history.md)
- [배송관리 구현 기록](../exec-plans/completed/issue-12-shipping-management.md)
- [재고·품절 구현 기록](../exec-plans/completed/issue-8-stock-availability.md)
- [마이페이지 PRD](../design-docs/PRD.md)
- [평가 카탈로그](evaluation-catalog.md)

2026-11-22 사용자의 별도 요청에 따라 이슈 #32 검증 작업을 feature/32의 커밋으로 관리한다. 원격 main 반영·운영 승인·활성화는 별도다. 위 로컬 미커밋·push 미수행 문구는 검증 완료 당시의 기록이다.

2026-11-22 다음 P1 기능으로 [이슈 #34](https://github.com/JooonWooKim/nanacocoa-service/issues/34)의
[회원 장바구니 PRD](cart-prd.md)를 준비한다. 최신 원격 main `3ed0c59`에서
`feature/34` → `origin/feature/34`를 추적한다. 사용자 결정은 서버 결제 승인 확정 후
주문 연결 항목만 정리하며 주문 이후 변경된 항목은 보존하는 것이다. 준비 문서는 로컬
미커밋이며 기능 구현·검증·main 반영은 아직 없다. ACCOUNT → DISCOVERY 순서와
판매자 운영 기준 협의·정책 승인·운영 활성화·배포 대기는 유지한다.

장바구니 [준비 실행 기록](../exec-plans/completed/cart-preparation.md)을 완료 보관했다.
문서·diff PASS, 전체 check는 기존 구조·보안 예외만 BASELINED(Java 192개 실패·skip 0개),
Compose smoke는 SKIPPED다. 준비 완료이며 장바구니 기능 구현·검증 완료는 아니다.

2026-11-22 이슈 #34의 회원 장바구니·선택 복수 상품 checkout·가격/재고 재검증·
서버 승인 커밋 후 별도 정리를 feature/34에서 구현했다. 정리 DB 실패는 READY로
재처리하며 결제 보상 취소로 전파하지 않는다. 주문 이후 수정·재등록 항목을 보존한다.
H2 전체 Java 205개·격리 MySQL 8.4.10 집중 13개·장바구니 JS 8개와 기존 JS 4개 파일,
Python 3개·장바구니 실제 HTTP 5개·기존 구매/RETURN HTTP 6개가 PASS다.
Chrome에서 복수 품목 124,000원 모의 승인/정리와 거절/유지·재로그인·로그아웃 보호를 확인했다.
최종 하네스는 BASELINED이며 결과는 [실행 기록](../exec-plans/completed/issue-34-cart-implementation.md)에 기록한다.
기존 준비 미구현 문구는 당시 기록이며 현재 코드는 로컬 미커밋·main 미반영이다.
판매자 정책 승인·실데이터·배포·운영 활성화는 완료하지 않았다.

최종 하네스는 기존 구조·보안 예외만 BASELINED, Java 205개 실패·오류·skip 0개다.
테스트 서버 runtime smoke PASS이며 운영 Compose 스택 인수는 별도 SKIPPED다.

2026-11-22 현재 head f2c955e의 Codex 리뷰가 지적 없음으로 완료되고 미해결 스레드가 없음을 확인한 뒤 [PR #35](https://github.com/JooonWooKim/nanacocoa-service/pull/35)를 main에 병합했다. 병합 커밋은 `8ae5defcbff84a1da7f2453ad3365729a975cb28`다. CART 구현·검증은 main에 반영됐으며 다음 미구현 순서는 ACCOUNT → DISCOVERY다. 이전 main 미반영 표현은 당시 기록이다. 이번 상태 문서 갱신은 로컬 미커밋이며 운영 정책 승인·배포·활성화는 별도다.

2026-11-22 사용자 선택에 따라 ACCOUNT 중 [배송지 관리](shipping-address-prd.md)를 먼저
[이슈 #36](https://github.com/JooonWooKim/nanacocoa-service/issues/36)으로 준비한다.
최신 main `8ae5def`에서 `feature/36` → `origin/feature/36`을 추적한다.
기본 배송지는 신규 checkout의 미편집 배송 정보에만 자동 입력하고 사용자 입력·기존 주문은
덮어쓰지 않는다. 기존 회원 주소는 자동 분해·이행·동기화하지 않는다.
이메일 계정 복구는 별도 후속이며 ACCOUNT 전체를 완료 처리하지 않는다.
준비·기능 구현·검증·main 반영을 구분하고 판매자 정책 승인·배포·운영 활성화 대기는 유지한다.

배송지 [준비 실행 기록](../exec-plans/completed/issue-36-shipping-address-preparation.md)을 완료 보관했다.
문서·diff PASS, 전체 check BASELINED(기존 구조/보안 예외만 유지, Java 205개 실패·skip 0개),
smoke SKIPPED다. 신규 기능 구현·검증·main 반영은 미수행이며 문서는 로컬 미커밋이다.

2026-11-22 [이슈 #36 배송지 기능](shipping-address-prd.md)을 feature/36에서 구현·집중 검증했다.
주소록은 프로필과 독립적이고 기본 배송지는 신규 미편집 폼에만 자동 입력한다. 기존 주문의
배송 정보는 주소록 수정·삭제 후에도 유지하며 주소록 변경·복구를 로그인 후 자동 실행하지 않는다.
H2 집중 13개·격리 MySQL 8.4.10·JS 주소록 10개·배송지 HTTP 5개와 Chrome 등록/수정/기본/삭제·
직접/복수 checkout·입력 보존·모의 승인·실제 만료/재로그인/로그아웃 보호 증거를 남겼다.
최종 전체 check 결과는 [구현 실행 기록](../exec-plans/completed/issue-36-shipping-address-implementation.md)에 기록한다.
현재 로컬 미커밋·main 미반영이며 계정 복구·운영 승인·실데이터·배포·활성화는 별도다.
이전 준비 완료/미구현 문구는 당시 기록이다. ACCOUNT 전체를 완료 처리하지 않는다.

최종 전체 check는 기존 구조 3개·보안 2개 예외만 BASELINED, Java 218개 실패·오류·skip 0개다.
최종 MySQL 13개는 --rerun-tasks로 실제 실행했고 모두 PASS다. 테스트 서버 runtime smoke PASS,
운영 Compose 인수는 별도 SKIPPED다. 기능 구현·검증과 원격 main 반영을 구분한다.

2026-11-22 PR #37의 [지연 응답 리뷰](https://github.com/JooonWooKim/nanacocoa-service/pull/37#discussion_r4657411656)를
로컬 수정했다. ADDRESS-07의 관리 화면 계정 전환/로그아웃 중 늦은 응답 보호를 보완하며
신규 회귀 21개가 수정 전 실패·수정 후 통과했다(주소록 JS 총 31개).
격리 Chrome 합성 지연 GET에서도 이전 주소 비표시와 새 계정 조회를 확인했다.
[수정 실행 기록](../exec-plans/completed/pr37-stale-address-response.md)에 최종 검사를 기록한다.
기존 구현 검증과 별도로 이 리뷰 수정은 미커밋·원격 미반영이며 PR 지적 해결·main 병합은 아직 하지 않았다.
이메일 계정 복구와 운영 승인·배포·활성화는 별도다.

리뷰 보완 최종 검증은 주소록 JS 31개·전체 JS 6개 파일·Java 218개 PASS, 전체 check는
기존 구조/보안 예외만 BASELINED다. smoke는 실행 스택이 없어 SKIPPED다. 로컬 수정 완료와 원격 반영을 구분한다.

2026-11-22 최신 head `fb1352a`의 Codex 재리뷰가 지적 없음으로 완료된 뒤 [PR #37](https://github.com/JooonWooKim/nanacocoa-service/pull/37)을 main `f2ccaf466587822f63a8af860764f6c7f532a010`에 병합했다. 이전 P2 스레드는 outdated이며 최신 리뷰의 미해결 지적은 없다. 위 main 미반영 표현은 당시 기록이다. 이번 상태 문서 갱신은 로컬 미커밋이며 운영 승인·배포·활성화는 별도다.


2026-11-22 다음 P1 작업을 [이슈 #38](https://github.com/JooonWooKim/nanacocoa-service/issues/38)의
[이메일 비밀번호 복구 PRD](account-recovery-prd.md)로 준비했다. 원격 main `f2ccaf4`에서
`origin/feature/38`을 생성하고 현재 작업 트리를 로컬 추적 브랜치 `feature/38`로 전환했다.
가입 이메일을 아는 회원의 재설정, SMTP와 모의 발송, 복구 후 모든 기존 세션 만료를
선택했다. 이메일을 잊은 경우의 본인 확인은 별도 후속이다. [준비 기록](../exec-plans/completed/account-recovery-preparation.md)에
기존 파일 보존과 검사 결과를 남긴다. 준비 문서는 로컬 미커밋이며 기능 구현·
RECOVERY-01~10 검증·main 반영은 미수행이다. 실제 이메일 공급자 선정·실발송·
판매자 정책 승인·배포·운영 활성화는 대기한다. 위의 기존 미반영 문구는 당시 기록이다.

이슈 #38 준비 검사는 docs·diff PASS, check BASELINED(기존 구조 예외 3개·보안 예외 2개),
Java 218개 실패·오류·skip 0개다. doctor·smoke는 환경 미검증/실행 스택 부재로 SKIPPED다.
이 결과는 기존 기능 회귀이며 RECOVERY-01~10은 구현 대기/미실행이다. 준비 실행 기록을 completed에 보관했다.

2026-11-22 이슈 #38의 이메일 비밀번호 복구를 feature/38에서 로컬 구현했다.
익명 요청·DB 요청 제한·일회용 토큰·SMTP/모의 발송·재설정 화면·모든 기존 세션 만료를
구현했으며 RECOVERY-01~10은 H2·격리 MySQL 8.4·SMTP 수신기·실제 HTTP·Chrome
증거를 조합해 PASS다. 실제 Java 프로세스 재시작 후 비밀번호·토큰 소비·요청 제한도
보존됐다. 전체 Java 237개(기존 218개 + 신규 19개)와 전체 JS 7개 파일을 통과했다.
최종 하네스 검사는 기존 구조 예외 3개·보안 예외 2개만 BASELINED이며 [구현 기록](../exec-plans/completed/account-recovery-implementation.md)에 결과를 남겼다.
위 준비/미구현 표현은 당시 기록이다. 다음 미구현 기능은 DISCOVERY이며 이메일을
잊은 경우의 본인 확인은 후속이다. 코드·문서는 로컬 미커밋이고 main 기준은 f2ccaf4다.
커밋·push·PR·main 반영과 실제 이메일 공급자 선정·운영 정책 승인·실발송·배포·활성화는 미수행이다.

최종 check의 Java 237개·문서·마이그레이션·평가는 PASS다. 검증 서버 runtime smoke도
PASS이며 doctor와 운영 Compose 스택 인수는 SKIPPED다. 실제 MySQL은 격리된 8.4.13이다.
코드·문서는 로컬 미커밋으로 유지하고 판매자 승인·실제 공급자·전 인스턴스 배포·운영 활성화는 대기한다.

2026-11-23 [이슈 #40](https://github.com/JooonWooKim/nanacocoa-service/issues/40)의 [상품 검색·카테고리 관리 PRD](product-discovery-prd.md)를 준비했다. 원격 `main` `8b9eaae`에서 만든 `origin/feature/40`을 로컬 `feature/40`이 추적한다. 준비 문서는 로컬 미커밋이며 기능 구현과 인수 검증은 후속이다.

2026-11-23 [이슈 #40](https://github.com/JooonWooKim/nanacocoa-service/issues/40)의 상품 검색·카테고리 관리를 feature/40에서 구현했다. V14 이행, 공개 상품 검색·필터·페이지, 운영자 분류 관리를 H2·격리 MySQL, 실제 HTTP·Chrome, JavaScript로 대조했다. DISCOVERY-01~06은 PASS이며 준비 당시 미구현 표기는 이전 기록이다. main 기준은 PR #39 병합 커밋 8b9eaae이고 이번 구현은 로컬 미커밋이다. [검증 기록](../exec-plans/completed/product-discovery-implementation.md)을 참조한다.

2026-11-23 [이슈 #42](https://github.com/JooonWooKim/nanacocoa-service/issues/42)의 [FAQ·1:1 문의 PRD](customer-support-prd.md)를 준비했다. 원격 `main` `0765330`에서 생성한 `origin/feature/42`를 로컬 `feature/42`가 추적한다. 문서는 로컬 미커밋이며 기능 구현과 인수 검증은 대기한다.

2026-11-23 [이슈 #42](https://github.com/JooonWooKim/nanacocoa-service/issues/42)의 공개 FAQ·회원 문의·본인 주문 선택 연결·운영자 답변을 feature/42에서 구현했다. SUPPORT-01~06은 H2·격리 MySQL, JavaScript, 실제 HTTP·Chrome으로 검증했다. 준비 당시 미구현 표기는 이전 기록이며 이번 구현은 로컬 미커밋이다. [검증 기록](../exec-plans/completed/customer-support-implementation.md)을 참조한다.

2026-11-23 `feature/44`에서 [주문 상태 알림](order-notification-prd.md)을 로컬 구현했다. 결제·정상 출고·확정 환불을 회원 알림함에서 조회하고 읽음으로 표시할 수 있다. 운영자는 실패 알림을 확인하고 개별 재시도한다. H2·격리 MySQL 8.4, 모의 PG HTTP, Chrome에서 기술 동작을 검증했다. main 반영과 운영 인수는 대기 중이다. [구현 및 검증 기록](../exec-plans/completed/order-notification-implementation.md)

2026-11-23 `feature/46`에 [1:1 문의 답변 알림](support-reply-notification-prd.md)을 구현했다. H2·격리 MySQL 8.4 이행과 경합, 모의 PG HTTP·Chrome 확인을 마쳤다. main 반영과 운영 활성화는 대기 중이다. [구현 및 검증 기록](../exec-plans/completed/support-reply-notification-implementation.md)

2026-11-24 `feature/48`에 [품절 상품 재입고 알림](restock-notification-prd.md)을 구현했다. H2·격리 MySQL 8.4의 V18 이행과 경합, 모의 PG HTTP·Chrome에서 기술 검증했다. main 반영 및 운영 활성화는 대기 중이다. [구현 및 검증 기록](../exec-plans/completed/restock-notification-implementation.md)
