# Outbox PENDING 잔여 문제 정리 (2026-04-22)

## 문제 정의

- `kafka-quick-edge-unshared_05` 측정에서 정합성 위반(우선순위/과체결/중복체결)은 `0`이었지만,
- 일부 run 종료 시점에 `outbox_events.status = PENDING`이 잔여로 남았다.
- 최종 집계 기준 `outbox pending 합 = 516`이다.

## 재현 범위

- 측정 디렉터리: `docs/measurements/runs/kafka-quick-edge-unshared_05`
- PENDING 잔여가 확인된 run:
  - `2026-04-22-150704-step4-same-stock-incoming-c16-r1.md`: `41`
  - `2026-04-22-150823-step4-same-stock-incoming-c32-r1.md`: `442`
  - `2026-04-22-151905-step4-multi-stock-parallel-c32-r1.md`: `33`
- 그 외 run은 `outbox pending count = 0`.

## 관찰 요약

- 잔여는 전체 run에 균등 분포가 아니라 특정 고부하 조합에 집중됐다.
- `outbox fail total = 0`, `retryable_failed/dlq_sent/fatal_failed = 0`이므로 영구 실패 누적 징후는 없다.
- 따라서 본 이슈는 우선 “장애 실패”보다 “종료 시점 backlog 미소진” 성격이 강하다.

## 코드 근거

1. relay 처리 주기/배치
- `OrderCreatedOutboxRelay`는 `fixedDelay=200ms`, poll `50건`으로 동작한다.
- 근거:
  - `src/main/java/com/example/trading/infrastructure/outbox/OrderCreatedOutboxRelay.java`
  - `src/main/resources/application.yml` (`trading.outbox.relay-fixed-delay-ms`)

2. 이벤트 처리 모델
- relay 후보를 순차 처리하며, 이벤트별 `REQUIRES_NEW` 트랜잭션에서 publish 처리한다.
- Kafka publish는 `.get(timeout)`으로 ACK를 동기 대기한다.
- 근거:
  - `src/main/java/com/example/trading/infrastructure/outbox/OrderCreatedEventProcessor.java`
  - `src/main/java/com/example/trading/infrastructure/outbox/KafkaOrderCreatedEventDispatcher.java`

3. 측정 drain 대기 조건
- 측정 run 종료 직전에 `awaitOutboxDrain(30_000)`을 수행하고,
- `PENDING`이 0이 아니면 timeout 후 그대로 다음 집계로 진행한다.
- 근거:
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java`

4. run 간 누적 여부
- 각 run 시작 전에 `outbox_events`를 포함한 테이블을 `TRUNCATE`한다.
- 따라서 이번 수치는 run 간 누적 오염보다는 각 run 내부 backlog로 해석하는 것이 타당하다.
- 근거:
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java` (`resetDatabase`)

## 원인 가설 (우선순위)

### 가설 A (우선)
- 고부하 구간에서 outbox 생성 속도가 relay 처리량(주기/배치/동기 publish 대기)을 초과한다.
- 결과적으로 30초 drain timeout 시점까지 일부 이벤트가 `PENDING`으로 남는다.

### 가설 B
- 동일 종목 집중 시나리오에서 consumer 처리 지연이 커지고, relay->consumer->commit 연쇄 지연으로 drain 완료가 늦어진다.

### 가설 C
- drain 조건이 `PENDING`만 기준이라, 운영 의미의 “완전 소진” 판단(예: 소비 마커 반영 완료)과 불일치가 있다.

## 영향

- 현재 정합성 결과 자체를 부정하진 않지만, 측정 종료 시점 해석 신뢰도를 떨어뜨린다.
- 운영 알람 관점에서는 backlog 신호를 놓치거나 과소평가할 수 있다.

## 대응 계획

1. drain 기준 보강
- `PENDING == 0` 단일 조건에서 확장:
  - `RETRYABLE_FAILED`(재시도 가능 상태)도 함께 체크
  - 필요 시 소비 마커(`consumed_outbox_events`) 기준 보조 검증 추가

2. drain 관측 시간 분리
- 본측정 구간과 별개로 drain-only 대기/관측 구간을 분리해,
- “실제 처리 성능”과 “종료 시점 backlog”를 분리 보고한다.

3. relay 처리량 튜닝 실험
- `relay-fixed-delay-ms`, 배치 크기, publish timeout 조합을 실험군으로 정의해
- `PENDING` 잔여와 p95/p99/throughput의 트레이드오프를 수치화한다.

## 판정 기준

- 본 문서 기준에서 `outbox pending`은 정합성 PASS/FAIL 판정값이 아니라 운영 관측 지표다.
- 단, 추세가 지속되거나 증가하면 Step5 운영 게이트에서 경고 항목으로 승격한다.
