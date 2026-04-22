# Kafka 전환 후 간헐 우선순위 위반 분석 및 대응안 (2026-04-21)

## 1) 목적

- Kafka 비동기 전환 이후에도 간헐적으로 관측된 `우선순위 위반`의 원인 후보를 정리한다.
- 코드/측정 구조를 기준으로 재현 가능성이 높은 원인을 우선순위화한다.
- 재측정 신뢰도를 높이기 위한 단기/중기 해결 방안을 확정한다.

## 2) 관측된 현상

- 실행 일시: `2026-04-21 22:34 ~ 23:14 (KST)`
- 비교 대상:
  - 기존 quick: `docs/measurements/runs/kafka-quick/2026-04-21-224503-step4-summary.md`
  - 격리 quick: `docs/measurements/runs/kafka-quick-isolated/*-summary.md`
- 핵심 변화:
  - 실패 케이스: `9 -> 8`
  - 우선순위 위반 합계: `35 -> 1`
  - 중복체결 합계: `2 -> 2`
- 잔여 위반:
  - `종목 분리 병행 처리(c32)`에서 `우선순위 위반=1`, `중복체결=2`
  - 파일: `docs/measurements/runs/kafka-quick-isolated/2026-04-21-231152-step4-summary.md`

해석:

- 시나리오 간 메시지 오염은 크게 줄었으나, run 내부/경계에서 여전히 간헐 오염 또는 체크 오탐 가능성이 남아 있다.

## 3) 코드 근거 기반 원인 후보

### 후보 A. run 경계 메시지 오염 (가장 가능성 높음)

근거:

- 측정 스크립트는 `시나리오 단위`로만 topic/group를 분리한다.
  - `scripts/measure-phase9-step5-kafka.sh:23-24`
- 같은 시나리오 내부의 `동시성(c16/c32)`과 `repeat`는 동일 topic/group를 공유한다.
- 측정 테스트는 각 run마다 DB를 `TRUNCATE`하여 PK가 재사용될 수 있다.
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java:154`
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java:943-950`
- drain 대기는 `PENDING` outbox만 확인하고, Kafka 소비 완료를 직접 확인하지 않는다.
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java:549-553`

영향:

- 이전 run의 지연 소비 메시지가 다음 run의 재사용된 `orderId`에 반영되어 우선순위 위반/중복체결로 보일 수 있다.

### 후보 B. 우선순위 검증기의 경계 오탐

근거:

- 우선순위 검증은 trade를 재구성할 때 `createdAt/id`로 incoming/resting을 추론한다.
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java:618-626`
- trade 실행 시점과 주문 생성 시점이 매우 근접한 경우, 추론 모델과 실제 매칭 경로 간 미세한 차이가 누적될 수 있다.

영향:

- 실제 엔진 위반이 아닌 케이스를 위반으로 계수할 가능성을 완전히 배제하기 어렵다.

### 후보 C. Kafka 자체 순서/키 문제 (가능성 낮음)

근거:

- producer key는 `stockId`로 발행한다.
  - `src/main/java/com/example/trading/infrastructure/outbox/KafkaOrderCreatedEventDispatcher.java:42`
- 동일 stock의 파티션 정렬 보장 전제는 만족한다.

판단:

- 현재 관측 패턴은 key/partition 자체보다 run 경계 오염 구조와 더 강하게 일치한다.

## 4) 왜 "Kafka 비동기인데도" 발생할 수 있는가

- Kafka는 `파티션 내 순서`를 보장하지만, 측정 환경의 `run 경계`를 자동 보장하지는 않는다.
- 즉, Kafka 도입은 도메인 정합성의 필요조건 일부를 충족할 뿐이고,
  - topic/group 격리 수준,
  - 소비 완료 동기화,
  - 테스트 데이터 재사용 정책
  이 함께 맞물려야 측정 결과가 안정적으로 수렴한다.

## 5) 해결 방안

### 5.1 단기(즉시 적용)

1. run 단위 topic/group 완전 분리
- 기준: `scenario + concurrency + repeat + runId`
- 기대 효과: run 간 지연 메시지 유입 차단

2. drain 조건 강화
- 현재: outbox `PENDING == 0`
- 변경: `PENDING/RETRYABLE_FAILED == 0` + `소비 마커(consumed_outbox_events)` 기준 추가 검증

3. 잔여 메시지 방어
- 각 run 시작 전/후 consumer lag 및 잔여 이벤트 수를 기록
- run 시작 조건을 "잔여 0"으로 고정

4. outbox Retry/Fail 관측값 추가(판정 기준 없음)
- 항목: retry attempt 합계, `RETRYABLE_FAILED`/`DLQ_SENT`/`FATAL_FAILED`/`PENDING` 건수
- 목적: 실패 상황에서 시스템이 어떤 상태 전이를 보이는지 추적하고, 위반 원인 분석 근거를 강화

### 5.2 중기(재현성/진단 강화)

1. 위반 1건 상세 추적 리포트 추가
- 항목: `outboxEventId`, `orderId`, `stockId`, `topic`, `partition`, `offset`, `executedAt`, `createdAt`
- 목적: 실제 엔진 위반 vs 측정 오염/오탐 분리

2. 우선순위 검증기 보강
- incoming/resting 추론 실패/모호 케이스를 별도 카운트
- 모호 케이스는 위반 계수에서 분리해 보고

## 6) 실행 순서 제안

1. run 단위 topic/group 분리 적용
2. drain 조건 및 잔여 메시지 검증 추가
3. quick 재측정(동일 조건) 2회 반복
4. 잔여 위반 존재 시 상세 추적 리포트로 원인 확정

## 7) 최종 판단 기준

- 1차 합격:
  - quick 2회 연속에서 우선순위 위반/중복체결 `0`
- 2차 합격:
  - full 측정에서 우선순위 위반/과체결/중복체결 `0`
  - 재실행 간 결과 편차가 허용범위 내로 수렴

## 8) 결론

- 현재 잔여 우선순위 위반은 Kafka 비동기 자체의 본질적 한계보다, 측정 run 경계 격리 부족에서 발생했을 가능성이 높다.
- 우선 조치는 "run 단위 완전 격리 + 소비 완료 동기화"이며, 이후에도 1건 이상 남으면 검증기 오탐/엔진 경합을 상세 추적으로 분리해야 한다.
