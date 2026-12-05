# 이슈 #95 · 운영자 취소·반품 대기 작업함

상태: 완료 · 로컬 구현 및 기술 검증

## 목표

운영자가 단계별 대기 건수와 오래된 신청을 찾아 기존 상세에서 확인한다.

## 하지 않는 일

실제 운영 정책 승인과 결제 활성화는 배포 대상 인수에서 다룬다.

## 현재 증거

[이슈 #95](https://github.com/JooonWooKim/nanacocoa-service/issues/95) · [구현 PRD](../../product-specs/return-work-queue-prd.md) · 기준 `e496d35`.

## 결정

분류 쿼리를 건수와 목록이 공유하며 동일한 읽기 스냅샷에서 조회한다. 작업함 목록은 최소 신청 데이터로 구성하고 처리 진입점은 기존 상세를 사용한다.

## 작업 분해

- [x] 원격 기준 확인과 추적 브랜치 준비
- [x] 분류, 조회, 화면 연결
- [x] H2·격리 MySQL·브라우저 확인

## 진행 상황

- 2026-12-05: 기존 출시 PRD 변경을 보존하고 `feature/95`로 전환했다.
- 2026-12-05: 단계 검색과 상세·로그인 복귀 경로를 연결했다.

- 2026-12-05: 격리 MySQL과 Chrome에서 단계 집계·페이지·권한과 상세 복귀를 검증했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `node --test src/test/js/*.test.cjs` | PASS | JavaScript 13개 파일 |
| `./gradlew test --rerun-tasks` | PASS | Java 283개, 실패·skip 0개. 작업함 회귀 1개 등록 |
| `./scripts/harness mysql-quality` | PASS | 격리 MySQL 8.4.10 72개, 실패·skip 0개 |
| Chrome | PASS | 390px·1280px, 합성 신청 21건, 키보드·페이지 이동·상세 복귀·재로그인·빈 목록·권한 실패 |
| `python3 -B src/test/python/commerce_e2e_http.py` | PASS | 모의 PG 구매·취소·반품·환불·재입고 시나리오 6개 |
| `./scripts/harness check` | BASELINED | 기존 아키텍처 예외 3개·보안 예외 1개. Java·문서·이행·평가·Compose smoke 통과 |
| `doctor` | SKIPPED | 로컬 설정과 기존 8080 포트 소유자 확인. 격리 시험 및 Compose smoke는 통과 |

## 위험과 롤백

작업함은 관리자 읽기 전용이며 처리 권한은 기존 상세가 검증한다. 스키마 변경 없이 이전 앱으로 롤백할 수 있다.

## 미해결 항목

배포 대상의 운영 정책과 업무 인수.

## 완료 조건

- [x] 단계 분류·페이지·권한·정책 회귀 확인
