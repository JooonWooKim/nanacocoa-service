# 첫 판매 결제 설정 상태 점검 구현

상태: 완료

## 목표

구매를 열기 전에 결제 설정 상태를 공개 경로 점검의 기대값과 대조한다. [구현 PRD](../../product-specs/first-sale-payment-configuration-check-prd.md)

## 하지 않는 일

실제 결제사 요청과 운영 승인·환불은 기존 첫 판매 인수에서 진행한다.

## 현재 증거

원격 `main` `ec97ffb`의 결제 설정 서비스와 공개 경로 점검을 재사용한다. [이슈 #137](https://github.com/JooonWooKim/nanacocoa-service/issues/137)

## 결정

기존 인증된 결제 키 조회와 공개 상태 조회가 같은 설정 판단을 사용한다. 익명 GET은 Boolean만 반환하고 저장하지 않도록 응답한다. CLI는 선택 옵션으로 기존 호출 호환성을 유지한다.

## 작업 분해

- [x] 익명 상태 API 및 인증 경계 구현
- [x] 공개 점검 옵션과 운영 예시 갱신
- [x] 합성 HTTP 검증
- [x] 격리 Spring 검증
- [x] Java 전체 테스트와 하네스 검증

## 진행 상황

- 2026-12-09: `feature/137`에서 API와 CLI를 구현했다. 합성 HTTP 19개가 통과했다.

## 명령과 증거

| 명령 | 상태 | 증거 |
| --- | --- | --- |
| `python3 -B src/test/python/test_public_path_check.py -v` | PASS | 합성 HTTP 19개. 선택 옵션과 오류 분류, 동시 실행 및 기존 호출 확인 |
| `./gradlew commerceE2e` | PASS | 모의 어댑터로 익명 Boolean·캐시 금지·세션 미생성·client-config 접근 제한 확인. CLI 기대값 일치 PASS, 반대 기대값 FAIL |

| `./gradlew test` | PASS | 313개, 실패·skip 0개. 비활성·설정 누락·모의 활성 및 기존 인증 경계 확인 |
| `./scripts/harness check` | BASELINED | 아키텍처·보안의 기존 예외 유지 및 회귀 확인 |
| 운영 후보 검증 | SKIPPED | 승인된 최종 후보에서 설정 점검과 제한 실구매 진행 |

## 위험과 롤백

기본 GET은 응답에 결제 키를 담지 않고 기존 클라이언트 설정의 인증 계약을 유지한다. 운영 점검은 앱의 설정을 확인하며 실제 거래는 승인된 제한 실구매에서 검증한다.

## 미해결 항목

`main` 반영, 최종 후보의 설정 점검과 실제 결제·환불 인수가 남아 있다.

## 완료 조건

익명 조회 경계와 기존 응답, 공개 경로 점검의 선택 옵션과 오류 분류를 검증한다.
