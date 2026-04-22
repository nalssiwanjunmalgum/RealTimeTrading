# Phase 9 Step4 부하 테스트 결과 분석 (2026-04-20)

## 1) 목적

- Step4 본 측정(확장 시나리오 반영) 결과를 집계하고, 실패 패턴과 병목 후보를 정리한다.
- deadlock이 특정 시나리오에서만 발생한 원인을 코드 경로 관점에서 분석한다.

## 2) 측정 범위와 데이터 소스

- 실행 일시: `2026-04-20 21:32 ~ 22:49 (KST)`
- 실행 범위: `6개 시나리오 x 동시성 16/32/64 x 반복 3 = 54 run`
- 결과 파일: `docs/measurements/runs/2026-04-20-21*`, `2026-04-20-22*`
- 시나리오별 summary:
  - `2026-04-20-214947-step4-summary.md` (동일 종목 다중 incoming 경쟁)
  - `2026-04-20-220028-step4-summary.md` (동일 종목 다중 incoming 반대 방향 경쟁)
  - `2026-04-20-221349-step4-summary.md` (체결 vs 취소 경쟁)
  - `2026-04-20-222526-step4-summary.md` (부분체결 연쇄 경쟁)
  - `2026-04-20-223752-step4-summary.md` (종목 분리 병행 처리)
  - `2026-04-20-224938-step4-summary.md` (동일 종목 BUY/SELL incoming 혼합 경쟁)

## 3) 전체 결과 요약

- 총 `54 run` 중 `13 FAIL` (`24.1%`)
- 실패 원인 카운트:
  - `p95 > 300ms`: `8`
  - `p99 > 800ms`: `1`
  - `deadlock > 0`: `5 run` (deadlock 총 `7`)
  - 정합성 위반(우선순위/과체결/중복체결): `0`

동시성 레벨별:

| 동시성 | FAIL/총계 | 평균 p95 | 평균 p99 |
| --- | --- | --- | --- |
| 16 | 1/18 | 87.8ms | 130.7ms |
| 32 | 2/18 | 167.2ms | 248.9ms |
| 64 | 10/18 | 317.6ms | 428.7ms |

해석:

- 동시성 `64`에서 tail latency가 임계치(`p95 <= 300ms`)를 넘기며 실패가 집중됐다.
- 처리량(`throughput`)은 대체로 `29~31 req/s`로 유지되어, 주된 실패 원인은 처리량 붕괴보다 대기 시간 증가로 해석된다.

## 4) 시나리오별 결과

| 시나리오 | FAIL/총계 | 평균 p95 | 평균 p99 | deadlock 합계 |
| --- | --- | --- | --- | --- |
| 동일 종목 다중 incoming 경쟁 | 3/9 | 248.8ms | 354.2ms | 0 |
| 동일 종목 다중 incoming 반대 방향 경쟁 | 0/9 | 86.6ms | 123.6ms | 0 |
| 체결 vs 취소 경쟁 | 5/9 | 152.0ms | 212.2ms | 7 |
| 부분체결 연쇄 경쟁 | 3/9 | 281.1ms | 386.8ms | 0 |
| 종목 분리 병행 처리 | 1/9 | 190.0ms | 260.6ms | 0 |
| 동일 종목 BUY/SELL incoming 혼합 경쟁 | 1/9 | 186.7ms | 279.3ms | 0 |

핵심 관찰:

- deadlock은 `체결 vs 취소 경쟁`에서만 발생했다.
- 정합성 지표는 전 시나리오에서 모두 0으로 유지됐다.
- `부분체결 연쇄 경쟁`과 `동일 종목 다중 incoming 경쟁`은 주로 `c64`에서 지연 임계치 초과로 실패했다.

## 5) DB I/O 관찰 (이번 측정에서 추가한 항목)

- 논리 I/O(`Com_select`, `Com_insert`, `Com_update`, `Questions`)는 시나리오/동시성에 따라 증가했으나, deadlock 발생 여부와 1:1 대응하지는 않았다.
- 물리 읽기(`Innodb_data_reads`, `Innodb_buffer_pool_reads`)는 대부분 0 또는 매우 소수였다.
- `Innodb_buffer_pool_read_requests`는 높은 편(수십만)이나, 해당 수치 자체보다 락 경합 패턴이 실패에 더 직접적으로 연결된다.

해석:

- 이번 실패 패턴은 디스크 I/O 병목보다 트랜잭션 락 획득 대기/충돌 영향이 더 크다.

## 6) deadlock 심층 분석 (체결 vs 취소 경쟁)

### 6.1 사실

- deadlock 발생 run: 5건
- 발생 시나리오: `체결 vs 취소 경쟁`만 해당
- lock timeout 동반: 없음

### 6.2 코드 경로 기반 원인 후보

`OrderService.cancel()` 경로:

- 주문 조회: `findByIdAndUserId(...)` (주문 row 선락 없음)
- 그 다음 락:
  - BUY 취소: 포트폴리오 row 락
  - SELL 취소: 보유종목 row 락
- 마지막에 `order.cancel(...)`로 주문 row update

`MatchingService.matchByOrderId()` 경로:

- 주문 2건(incoming/candidate) row를 먼저 `findByIdForUpdate(...)`로 락
- 그 다음 포트폴리오/보유종목 row 락

즉, 두 경로의 락 순서가 아래처럼 엇갈릴 여지가 있다.

- 취소 경로: `portfolio/holding -> order(update 시점 락)`
- 매칭 경로: `order -> portfolio/holding`

위 순서 역전은 교착 조건을 만든다.

근거 코드:

- `src/main/java/com/example/trading/order/application/OrderService.java`
- `src/main/java/com/example/trading/matching/application/MatchingService.java`
- `src/main/java/com/example/trading/order/infrastructure/persistence/OrderJpaRepository.java`

## 7) 예상 병목/문제점

1. 고동시성(`64`)에서 단일 종목 경합 집중으로 인한 tail latency 급증
2. `체결 vs 취소 경쟁`에서 락 순서 역전 가능성으로 인한 deadlock
3. retry 정책이 deadlock을 허용하더라도 지연 임계치 초과를 해소하지 못하는 구간 존재

## 8) 개선 우선순위 제안

1. 취소 경로 락 순서 정렬
   - 취소 시에도 주문 row를 `FOR UPDATE`로 먼저 락해 `order -> portfolio/holding` 순서로 통일 검토
2. deadlock 재현 테스트 강화
   - `fill-cancel-race`에 대해 deadlock 재현/비재현 회귀 테스트를 분리해 검증
3. c64 집중 재측정
   - 수정 후 `fill-cancel-race`, `same-stock-incoming`, `partial-fill-chain` 중심으로 우선 재측정

## 9) 결론

- 현재 Step4는 정합성은 안정적이지만, 고동시성 tail latency와 `체결 vs 취소 경쟁` deadlock으로 인해 완전 통과 상태가 아니다.
- 다음 작업의 핵심은 `취소 경로 락 순서 정렬`과 `c64 구간 재검증`이다.

## 10) 후속 조치 및 재측정 결과 (2026-04-20 23:22)

### 10.1 적용한 수정

- `OrderService.cancel()`에서 주문을 `FOR UPDATE`로 먼저 선락하도록 변경했다.
  - 변경 파일: `src/main/java/com/example/trading/order/application/OrderService.java`
- `OrderJpaRepository`에 `findByIdAndUserIdForUpdate(...)`를 추가했다.
  - 변경 파일: `src/main/java/com/example/trading/order/infrastructure/persistence/OrderJpaRepository.java`

### 10.2 재측정 범위

- 시나리오: `체결 vs 취소 경쟁(fill-cancel-race)`만 재측정
- 설정: `동시성 16/32/64`, 각 `3회` (총 `9 run`)
- summary: `docs/measurements/runs/2026-04-20-232239-step4-summary.md`

### 10.3 재측정 결과

- 실패: `0/9`
- deadlock 합계: `0`
- timeout 합계: `0`
- `p95 > 300ms`: `0`
- `p99 > 800ms`: `0`
- 최종 판정: `Step4 상태: 완료`, `Step5 진입 권고: 가능` (시나리오 단위 summary 기준)

### 10.4 해석

- deadlock 집중 시나리오였던 `체결 vs 취소 경쟁`에서 deadlock이 재현되지 않았다.
- 취소 경로의 주문 선락 적용이 lock order 역전 가능성을 줄였을 가능성이 높다.
- 단, 전체 Step4 완전 판정을 위해서는 다른 시나리오(`c64` 지연 초과가 있던 조합)에 대한 재측정이 추가로 필요하다.
