# 제품 명세 인덱스

상태: 활성
갱신 조건: 외부에서 관찰 가능한 API 흐름이나 위험이 변경될 때

기존 동작은 Controller, 정적 페이지 client, 테스트로 표현되며 새 기능은
집중 명세와 실행 가능한 검증을 함께 유지합니다.

- [아키텍처](../../ARCHITECTURE.md)는 경계와 데이터 흐름의 기준입니다.
- [평가 카탈로그](evaluation-catalog.md)는 주요 동작과 위험을 실행 가능한
  테스트에 연결합니다.
- [커머스 출시 PRD](commerce-launch-prd.md)는 구현 우선순위와 기능별 인수 기준,
  출시 승인 조건을 정의합니다.
- [미확정 결제·환불 현황 PRD](payment-operations-summary-prd.md)는 [이슈 #89](https://github.com/JooonWooKim/nanacocoa-service/issues/89)의 복구 시각별 집계와 목록 조회 기준을 정의합니다.
- [미확정 결제·환불 복구 결과 지표 PRD](payment-recovery-metrics-prd.md)는 복구 결과 계측과 내부 JMX 조회 절차를 정의합니다.
- [운영자 FAQ 초안 편집 PRD](faq-editor-prd.md)는 [이슈 #85](https://github.com/JooonWooKim/nanacocoa-service/issues/85)의 초안 편집·저장·미리보기, 충돌 처리와 검토용 JSON 내보내기 기준을 정의합니다.
- [1:1 문의 추가 질문과 답변 PRD](support-follow-up-prd.md)는 [이슈 #83](https://github.com/JooonWooKim/nanacocoa-service/issues/83)의 추가 질문·답변 각 한 건, 운영 대기 목록과 사이트 알림 계약을 정의합니다.
- [품절 상품 재입고 알림 PRD](restock-notification-prd.md)는 [이슈 #48](https://github.com/JooonWooKim/nanacocoa-service/issues/48)의 회원 신청·확정 재입고·알림 기준을 정의합니다. `feature/48`에서 로컬 구현 및 기술 검증을 진행했으며 main 반영은 대기 중입니다.
- [1:1 문의 답변 알림 PRD](support-reply-notification-prd.md)는 [이슈 #46](https://github.com/JooonWooKim/nanacocoa-service/issues/46)의 답변 확정 감지, 회원 알림함과 문의 상세 연결, 운영자 재시도를 정의합니다. `feature/46` 로컬 구현과 기술 검증을 마쳤으며 main 반영과 운영 인수는 대기 중입니다.
- [사이트 내 주문 상태 알림 PRD](order-notification-prd.md)는 [이슈 #44](https://github.com/JooonWooKim/nanacocoa-service/issues/44)의 결제·출고·환불 확정 알림, 회원 알림함, 운영자 실패·재시도 계약을 정의합니다. `feature/44` 로컬 구현과 기술 검증을 진행했으며 main 반영과 운영 인수는 대기 중입니다.
- [1:1 문의 사진 첨부](customer-support-prd.md)는 이슈 #87의 파일 제한, 비공개 조회와 재전송 계약을 정의한다.
- [고객센터 FAQ·1:1 문의 PRD](customer-support-prd.md)는 [이슈 #42](https://github.com/JooonWooKim/nanacocoa-service/issues/42)의 공개 FAQ, 본인 주문 선택 연결, 문의 접수·조회, 운영자 답변의 인수 기준을 정의합니다. feature/42에서 로컬 구현과 기술 검증을 완료했으며 main 반영은 별도입니다.
- [상품 검색·카테고리 관리 PRD](product-discovery-prd.md)는 [이슈 #40](https://github.com/JooonWooKim/nanacocoa-service/issues/40)의 공개 상품명 검색·필터·페이지와 운영자 카테고리 관리 인수 기준을 정의합니다. feature/40에서 로컬 구현·기술 검증을 완료했습니다. FAQ·문의 처리와 주문 상태 알림은 후속입니다.
- [이메일 비밀번호 복구 PRD](account-recovery-prd.md)는 [이슈 #38](https://github.com/JooonWooKim/nanacocoa-service/issues/38)의
  SMTP·모의 발송·일회용 복구 링크·비밀번호 재설정·모든 기존 세션 만료 계약을 정의합니다.
  `feature/38` → `origin/feature/38`에서 [준비](../exec-plans/completed/account-recovery-preparation.md) 후
  [로컬 구현·기술 검증](../exec-plans/completed/account-recovery-implementation.md)을 수행했습니다. RECOVERY-01~10은 PASS입니다.
  최종 check는 기존 구조/보안 예외만 BASELINED이며 코드·문서는 로컬 미커밋입니다. main 반영·실발송·배포·활성화는 미수행입니다.
- [회원 배송지 관리 PRD](shipping-address-prd.md)는 [이슈 #36](https://github.com/JooonWooKim/nanacocoa-service/issues/36)의
  주소록·기본 배송지·checkout 자동 입력/선택·기존 주문 보존 인수 기준을 정의합니다.
  `feature/36`에서 [준비](../exec-plans/completed/issue-36-shipping-address-preparation.md) 후 주소록·기본값·checkout 연결을 로컬 구현·검증했습니다. [PR #37](https://github.com/JooonWooKim/nanacocoa-service/pull/37)로 main에 반영했습니다. ACCOUNT 계정 복구는 후속입니다.
- [회원 장바구니와 복수 상품 주문 PRD](cart-prd.md)는 [이슈 #34](https://github.com/JooonWooKim/nanacocoa-service/issues/34)의
  회원별 저장·선택 구매·가격/재고 재검증·승인 확정 후 정리와 경합·권한 인수 기준을 정의합니다.
  `feature/34`에서 [준비](../exec-plans/completed/cart-preparation.md) 후 로컬 구현·기술 검증을 진행했습니다. 서버 승인 후 별도 정리·실패 재처리·변경 항목 보존을 제공하며 [PR #35](https://github.com/JooonWooKim/nanacocoa-service/pull/35)로 main에 반영했습니다.
- [P0 구매·환불·재입고 종단 검증 PRD](p0-commerce-e2e-prd.md)는
  [이슈 #32](https://github.com/JooonWooKim/nanacocoa-service/issues/32)의 합성 정책·모의 PG
  검증 환경, 구매·반품·환불·복구·재입고 시나리오와 화면/API/DB 증거 기준을 정의합니다.
  `feature/32`에서 PRD 12개 기술 시나리오와 Safari 실제 확인창·배송/반품 전체 흐름을 검증했습니다.
  추가 서버 재신청 회귀를 포함해 [PR #33](https://github.com/JooonWooKim/nanacocoa-service/pull/33)로 main 반영을 완료했습니다. 운영 승인은 별도이며 이번 병합 상태 문서 갱신은 로컬 미커밋입니다.
- [상태 확인 계약 정비 PRD](health-check-prd.md)는 이슈 #30의 Actuator 통일, 정상/장애 상태와 공개 응답 보호, health 실패 기준선 해소 인수 기준을 정의합니다.
  `feature/30`에서 구현하고 전체 엄격 191개 실패·skip 0개를 확인했습니다. PR #31로 main에 반영됐습니다.
- [서비스 안내·약관·가입 동의 PRD](service-policy-prd.md)는 이슈 #28의 승인 문서 게시,
  가입 동의 버전·이력, 실패 처리와 운영 활성화 선행 조건을 정의합니다.
  [준비 기록](../exec-plans/completed/issue-28-policy-preparation.md)과 [PR #29](https://github.com/JooonWooKim/nanacocoa-service/pull/29)에서 구현·검증 범위를 확인합니다.
  PR #29로 main 반영을 완료했으며 정책 승인·운영 활성화는 별도입니다.
- [세션 보안 구현 PRD](session-security-prd.md)는 CSRF 발급·검증, 세션 ID 회전과 로그아웃 계약을 정의합니다.
- [결제 환경과 모의 PG PRD](payment-environment-prd.md)는 운영 결제 활성화, 비활성 상태의 API·화면, 모의 PG 검증 기준을 정의합니다.
- [주문 제출 멱등성 구현 PRD](order-submission-idempotency-prd.md)는 checkout
  재제출과 응답 복구, 중복 주문·재고 예약 방지 기준을 정의합니다.
- [미확정 결제·환불 운영 PRD](payment-operations-prd.md)는 관리자 거래 조회와
  개별 복구의 화면·API, 권한·경합 방어 및 인수 기준을 정의합니다.
- [마이페이지 주문 목록·상세 PRD](order-history-prd.md)는 본인 주문 조회,
  주문 당시 정보와 결제 결과 표시, 인수 테스트를 정의합니다.
- [출고 CSV 결과 대조 PRD](shipping-csv-reconcile-prd.md)는 원본 파일과 현재 저장 송장 비교의 구현 범위와 인수 기준을 정의합니다.
- [선택한 CSV 송장 일괄 출고 등록 PRD](shipping-csv-dispatch-prd.md)는 선택 확인, 주문별 등록과 재시도 계약을 정의합니다.
- [출고 송장 CSV 사전검사 PRD](shipping-csv-check-prd.md)는 CSV 형식, 서버 판정과 상세 이동의 인수 기준을 정의합니다.
- [배송관리 구현 PRD](shipping-management-prd.md)는 관리자 출고, 구매자
  배송 조회, 결제 취소와의 경계, 인수 기준을 정의합니다.
- [취소·반품·환불 PRD](cancellation-return-prd.md)은 구매자 신청,
  운영 승인·회수·검수, 기존 환불·복구·재입고 연결을 정의합니다.
  이슈 #26 구현은 PR #27로 main에 반영됐으며 기본 비활성입니다. 운영 정책 승인·출시 검증은 별도입니다.
- [마이페이지 PRD](../design-docs/PRD.md)는 회원 프로필·비밀번호 관리의
  인수 조건과 범위 경계를 정의합니다.
- [기술부채 NC-TEST-001](../exec-plans/tech-debt-tracker.md)은 현재 인증·상태
  확인 계약 충돌을 기록합니다.

사용자에게 보이는 새 기능은 구현 전이나 구현과 함께 인수 조건, 실패 동작,
인가, 데이터 영향, 연결된 테스트를 포함한 집중 명세를 추가해야 합니다.
- [주문·결제 장애 추적 PRD](order-payment-observability-prd.md)는 [이슈 #57](https://github.com/JooonWooKim/nanacocoa-service/issues/57)의 요청 번호·오류 화면·자동 복구 및 비식별 해결 자료의 기준을 정의합니다. [PR #58](https://github.com/JooonWooKim/nanacocoa-service/pull/58)로 main에 반영됐으며 운영 인수는 대기 중입니다.
- [Slack 장애 접수와 해결 자료 회신 PRD](slack-incident-intake-prd.md)는 [이슈 #59](https://github.com/JooonWooKim/nanacocoa-service/issues/59)의 접수·중복 방지·스레드 회신과 모의 Slack 검증 기준을 정의합니다. [PR #60](https://github.com/JooonWooKim/nanacocoa-service/pull/60)로 모의 구현이 main에 반영됐으며 실제 연동은 대기 중입니다.
- [장애 자료 실제 Slack 회신 파일럿 PRD](slack-incident-reply-pilot-prd.md)는 [이슈 #65](https://github.com/JooonWooKim/nanacocoa-service/issues/65)의 합성 회신·중복 방지와 테스트 채널 인수를 정의합니다. 로컬 구현과 모의 검증을 마쳤습니다.
- [주문·결제 AI 장애 분석 PRD](incident-analysis-prd.md)는 [이슈 #61](https://github.com/JooonWooKim/nanacocoa-service/issues/61)의 로컬 CLI, 모의 모델, 근거 검증과 호출 한도를 정의합니다. [PR #62](https://github.com/JooonWooKim/nanacocoa-service/pull/62)로 모의 구현이 main에 반영됐으며 실제 모델 연결은 대기 중입니다.
- [장애 분석 실제 모델 파일럿 PRD](incident-analysis-live-pilot-prd.md)는 [이슈 #63](https://github.com/JooonWooKim/nanacocoa-service/issues/63)의 합성 장애 검증, 후보·근거 검증과 전용 프로젝트 인수 기준을 정의합니다. 로컬 구현과 모의 HTTP 검증을 마쳤으며 실제 호출 인수는 대기 중입니다.
- [운영자 취소·반품 대기 작업함 PRD](return-work-queue-prd.md)는 단계별 대기 집계와 접수 순서 탐색 기준을 정의합니다.
- [운영자 재고 조정 이력 PRD](inventory-adjustment-history-prd.md)는 수동 조정 기록, 상품별 조회, 권한과 이행 범위를 정의합니다.
- [운영자 실재고 CSV 대조 PRD](inventory-csv-reconcile-prd.md)는 실사 후 확정한 판매 가능 수량의 행별 비교, 권한과 인수 기준을 정의합니다.
- [운영자 실재고 CSV 선택 조정 PRD](inventory-csv-adjustment-prd.md)는 차이 행 선택, 재고 버전 검사 및 행별 저장 결과의 인수 기준을 정의합니다.
- [운영자 판매 활성화 대상 점검 및 선택 적용 PRD](inventory-sale-activation-prd.md)는 판매 가능 수량이 있는 판매 중지 상품을 고르고 활성화하는 범위와 인수 기준을 정의합니다.
- [운영자 재고·판매 상태 출시 인수 대조 PRD](inventory-acceptance-reconcile-prd.md)는 인수 목록의 기대 수량·공개 판매 상태와 시스템 값을 대조하고 결과를 보관하는 범위를 정의합니다.
- [운영자 재고 점검 목록 PRD](inventory-review-prd.md)는 상품명·판매 상태 검색, 페이지 이동과 재고 수정 인수 기준을 정의합니다.
- [격리 MySQL 8.4 품질 검사 PRD](mysql-quality-gate-prd.md)는 [이슈 #54](https://github.com/JooonWooKim/nanacocoa-service/issues/54)의 로컬·GitHub 공통 실행, 이행·JPA 및 주문·재고·결제 테스트와 실패 증거 기준을 정의합니다. [PR #56](https://github.com/JooonWooKim/nanacocoa-service/pull/56)으로 main에 반영했고 병합 후 H2·MySQL 검사를 통과했습니다.
- [기본 Compose MySQL 포트 격리 PRD](mysql-port-isolation-prd.md)는 [이슈 #73](https://github.com/JooonWooKim/nanacocoa-service/issues/73)의 기본 내부망, 로컬 디버그 오버레이와 데이터 보존 기준을 정의합니다.
- [운영 배포 사전점검 PRD](production-release-preflight-prd.md)는 [이슈 #52](https://github.com/JooonWooKim/nanacocoa-service/issues/52)의 후보 품질 검사와 운영 인수 증거를 대조하는 명령 및 인수 기준을 정의합니다. [PR #53](https://github.com/JooonWooKim/nanacocoa-service/pull/53)이 main에 반영됐고 실제 운영 인수는 대기 중입니다.
- [배포 후보 격리 리허설 PRD](release-rehearsal-prd.md)는 [이슈 #67](https://github.com/JooonWooKim/nanacocoa-service/issues/67)의 후보 고정, 격리 기동, 합성 DB 재시작·복원과 REHEARSAL 증거 기준을 정의합니다. [PR #68](https://github.com/JooonWooKim/nanacocoa-service/pull/68)로 main에 반영했습니다.
- [배포 사전점검 증거 자동 수집 PRD](release-evidence-prd.md)는 [이슈 #69](https://github.com/JooonWooKim/nanacocoa-service/issues/69)의 GitHub 품질·격리 리허설 증거 수집과 후보 일치 검증을 정의합니다.
- [배포 후보 롤백 리허설 PRD](release-rollback-prd.md)는 [이슈 #71](https://github.com/JooonWooKim/nanacocoa-service/issues/71)의 후보 이행, 배포 전 백업을 이용한 이전 앱 복원과 주문 조회를 정의합니다.
- [배포 검증 재현성과 PR 품질 검사 PRD](release-readiness-prd.md)는 [이슈 #50](https://github.com/JooonWooKim/nanacocoa-service/issues/50)의 공통 설정, 깨끗한 체크아웃 검증, GitHub 품질 검사와 격리 배포 리허설을 기록합니다. [PR #51](https://github.com/JooonWooKim/nanacocoa-service/pull/51)이 main에 반영됐고 병합 후 품질 검사도 통과했습니다.
