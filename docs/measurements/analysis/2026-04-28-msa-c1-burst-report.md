# MSA 전환 가정 기반 비교 리포트 (BURST)

## 1. 실행 메타

- 실행 ID: `msa-c1-burst-20260428-220816`
- 실행 일시: `2026-04-28 22:13 (KST)`
- 환경: `local (docker compose)`

## 2. 트래픽 가정 라벨

- 라벨: `BURST`
- 가정 설명: 동일 종목 집중 유입이 단기간 급증하는 상황
- 검증 질문: 정합성을 유지하면서 burst 지연을 통제 가능한가?

## 3. 시나리오 정의

- 시나리오명: `same-stock-incoming`
- 종목 패턴: `single-stock(hot key)`
- 동시성/요청량: `48 / 1000`
- 실행 시간: `warmup 5s + measure 30s`
- 반복 횟수: `1`

## 4. 관측 지표

- Ingress:
  - create success rate: `100%`
  - create p95/p99: `385ms / 544ms`
  - create throughput: `171.14 req/s`
- Drain:
  - outbox pending: `1050`
  - consumer lag: 절대값 미수집(추세 기반 별도 수집 필요)
- 운영 진단:
  - deadlock/timeout/retry: `0/0/0`
- 정합성:
  - 우선순위/과체결/중복체결: `0/0/0`

## 5. 판정

- 판정: `WARN`
- 근거:
  - 정합성 위반은 없지만 p95가 임계 초과(`385ms > 300ms`)
  - hot key burst에서 tail 지연 악화 확인

## 6. 병목 단계 추정

- 1차 병목 단계: `matching/lock`
- 근거: deadlock은 없지만 지연이 먼저 악화되고, hot key 집중 패턴
- 확신도: `중`

## 7. 개선 액션

- 즉시 개선: matching lock/settle 구간 시간 분해 지표 기준 튜닝
- 다음 실행 변경 조건: `listener-concurrency`/partition 정렬 실험
- 재측정: 동일 `BURST` 가정 재실행

## 8. 참조 경로

- 원본 실행 결과: `docs/measurements/runs/msa-c1-burst-20260428-220816/2026-04-28-221317-step4-same-stock-incoming-c48-r1.md`
