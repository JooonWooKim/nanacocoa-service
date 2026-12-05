# 미확정 결제·환불 복구 결과 지표

| 항목 | 내용 |
| --- | --- |
| 상태 | P0 운영 후속 · 로컬 구현 및 기술 검증 완료 · main 반영 대기 |
| 기준 | 원격 `main` `77a947e` · [이슈 #91](https://github.com/JooonWooKim/nanacocoa-service/issues/91) |
| 선행 기능 | [미확정 결제·환불 현황 요약](payment-operations-summary-prd.md), [주문·결제 장애 추적](order-payment-observability-prd.md) |

운영자는 현황 화면에서 대기량과 가장 오래 지연된 건을 확인하고, 내부 지표에서 복구 처리량·결과·소요 시간의 변화를 확인한다.

| 작업 항목 | 구현 범위 | 인수 기준 |
| --- | --- | --- |
| 결과 계측 | Micrometer 타이머 `nanacocoa.payment.recovery`에 실제 실행한 복구 건수와 소요 시간을 기록한다. | 승인 확인·승인 보상·취소 확인, 자동·수동, 확정·재예약·확정 실패·내부 오류를 구분한다. 이미 확정된 건이나 아직 도래하지 않은 건은 집계에서 제외한다. |
| 내부 수집 | 명시적으로 활성화한 로컬 JVM JMX로 조회한다. | 웹 Actuator에서 지표가 노출되지 않고, 지표 태그에 결제 키·고객·주문 식별자·오류 원문이 포함되지 않는다. |
| 회귀 검증 | 모의 PG와 격리 MySQL에서 지표, 복구 결과, 경합 시 PG 호출을 대조한다. | 같은 거래를 동시에 복구해도 실제 실행만 집계하며 기존 결제 상태 전이·재시도·재고 동작과 전체 하네스가 검증된다. |

## 지표 계약

- `kind`는 주문 락에서 읽은 작업 종류다. 값은 `APPROVAL_VERIFICATION`, `APPROVAL_COMPENSATION`, `CANCELLATION`이다. 승인 확인 중 이미 취소된 거래를 발견해 보상 완료로 기록한 경우에도 해당 시도는 승인 확인으로 분류한다.
- `source`는 `AUTOMATIC` 또는 `MANUAL`이다. `result`는 `SUCCESS`(복구 완료), `PENDING`(재예약 또는 보상 전환), `FAILED`(확정 실패), `INTERNAL_ERROR`(복구 처리 중 예외)다.
- 계측 범위는 락과 재시도 시각 검사를 통과한 뒤의 PG 확인과 결과 저장이다. 배치 준비, 락 획득 실패, 작업 조회 실패는 기존 장애 로그에서 확인한다. 타이머는 시도 횟수를 기록하므로 한 거래가 재시도되면 여러 번 집계될 수 있다.

## 운영 조회

1. 내부에서 JVM에 접근할 수 있는 운영자가 `SPRING_JMX_ENABLED=true`와 `MANAGEMENT_ENDPOINTS_JMX_EXPOSURE_INCLUDE=metrics`를 지정해 앱을 기동한다. 같은 호스트에서 앱 프로세스에 접근 권한이 있는 로컬 JMX 클라이언트로 연결한다. 원격 JMX 포트를 열 필요는 없다.
2. 기본 도메인의 `org.springframework.boot:type=Endpoint,name=Metrics`에서 `listNames()`로 지표 이름을 찾는다. `metric(String, List)`에 지표 이름과 태그 목록(예: `kind:CANCELLATION`, `source:AUTOMATIC`, `result:PENDING`)을 전달한다. `COUNT`는 시도 수, `TOTAL_TIME`은 누적 시간(초)이다. 해당 조합을 처음 기록한 뒤부터 시계열이 나타난다.
3. 동일 JVM에서 연속 조회한 두 값의 차이로 구간 처리량과 평균 소요 시간을 확인한다. 재시작으로 누적치가 초기화되면 새 기준을 잡는다. 현재 대기량과 지연은 기존 결제 운영 현황 화면에서 확인한다.

운영 대상 환경의 로컬 연결과 수집 주기 인수는 배포 시 진행한다.

## 검증 결과

Java 281개와 격리 MySQL 8.4.10 품질 검사 70개를 통과했다. 로컬 JMX 지표 조회, 웹 비노출, 모의 PG 복구와 경합을 대조했다. 전체 하네스는 기존 아키텍처·보안 예외를 유지한 `BASELINED`다. [완료 실행 기록](../exec-plans/completed/issue-91-payment-recovery-metrics.md).
