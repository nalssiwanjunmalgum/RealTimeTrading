# Pending Backlog 시나리오 정상성 분석 (2026-04-28)

## 질문

- `awaitOutboxDrain(30_000)`를 줬는데도 `outbox pending`이 남는 결과가 정상인가?
- 시나리오별로 허용 가능한 잔여인지, 병목 신호인지 구분이 필요한가?

## 분석 기준

1. 정합성 위반 여부(우선순위/과체결/중복체결)
2. p95/p99 임계 초과 여부
3. pending 잔여 규모와 추세
4. 시나리오 특성(hot key vs multi-stock)

## 코드/측정 전제

- 측정 종료 후 `awaitOutboxDrain(30_000)` 수행
- drain 조건은 `PENDING == 0` 기준(소비 완료 마커와 완전 일치 아님)
- 근거:
  - `src/test/java/com/example/trading/order/application/Phase9Step4MeasurementMySqlTest.java`
  - `docs/measurements/analysis/2026-04-22-outbox-pending-backlog-problem.md`

## 시나리오별 판정

### 1) NORMAL (`multi-stock-parallel`, c16)

- C1: pending `2200`, p95 `233ms`, PASS
- S4: pending `470`, p95 `150ms`, PASS
- 판정:
  - **pending 잔여 자체는 정상이라 보기 어렵다(운영 backlog 신호)**.
  - 다만 S4에서 크게 감소해 개선 추세는 확인.
  - 즉 “허용된 정상”이 아니라 “관리 가능한 경고 지표가 개선된 상태”.

### 2) BURST (`same-stock-incoming`, c48)

- C1: pending `1050`, p95 `385ms`, FAIL
- S4: pending `1035`, p95 `455ms`, FAIL
- 판정:
  - **hot key burst에서 drain 지연이 지속되는 비정상 신호**.
  - pending은 비슷하게 남고 p95는 악화되어, 30초 drain으로 해소되지 않음.

### 3) LIMIT (`same-stock-incoming`, c80)

- C1: pending `744`, p95 `616ms`, FAIL
- S4: pending `800`, p95 `620ms`, FAIL
- 판정:
  - **한계 구간 진입으로 인한 지속 병목 신호**.
  - pending이 낮아도 p95가 임계 초과라 운영상 정상으로 볼 수 없음.

## 결론

1. 공통
- 30초 추가 drain 후 pending 잔여는 “정상 완료”가 아니라 backlog 관측 신호다.
- 특히 BURST/LIMIT에서는 해소되지 않는 병목으로 해석해야 한다.

2. NORMAL
- 개선은 확인되나 pending 잔여가 0이 아니므로 완전 정상으로 확정할 수는 없다.

3. BURST/LIMIT
- 현재 결과는 “정상”이 아니라 “추가 개선 필요” 상태.
- split 스캐폴딩만으로는 hot key 구간 병목이 해소되지 않았다.

## 다음 액션

1. drain 판정 기준 보강
- `PENDING==0` 단일 기준에 `RETRYABLE_FAILED`, 소비 마커, lag 추세를 결합

2. 시나리오별 목표선 분리
- NORMAL: pending 경고선 하향 + p95/p99 유지
- BURST/LIMIT: matching lock/settle 구간 튜닝 후 재측정

3. 재현성 검증
- 각 시나리오 3회 이상 반복해 평균/편차로 판정 고정
