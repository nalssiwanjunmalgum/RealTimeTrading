# S4 전환 후 재측정 비교 리포트 (2026-04-28)

## 목적

- split 스캐폴딩 적용 이후(`runtime.mode=split`, `service.role=all`)에
  `NORMAL/BURST/LIMIT` 3개 가정 재측정 결과를 전환 전(C1)과 비교한다.

## 실행 세트

1. 전환 전 기준(C1)
- `docs/measurements/runs/msa-c1-normal-20260428-220816`
- `docs/measurements/runs/msa-c1-burst-20260428-220816`
- `docs/measurements/runs/msa-c1-limit-20260428-220816`

2. 전환 후(S4)
- `docs/measurements/runs/msa-s4-normal-20260428-224841`
- `docs/measurements/runs/msa-s4-burst-20260428-224841`
- `docs/measurements/runs/msa-s4-limit-20260428-224841`

## 핵심 비교 요약

| 라벨 | 지표 | C1 | S4 | 변화 |
| --- | --- | ---: | ---: | --- |
| NORMAL | outbox pending | 2200 | 470 | 개선 |
| NORMAL | p95 / p99 | 233 / 317 ms | 150 / 207 ms | 개선 |
| NORMAL | throughput | 141.14 req/s | 200.08 req/s | 개선 |
| BURST | outbox pending | 1050 | 1035 | 소폭 개선 |
| BURST | p95 / p99 | 385 / 544 ms | 455 / 677 ms | 악화 |
| BURST | throughput | 171.14 req/s | 199.48 req/s | 개선 |
| LIMIT | outbox pending | 744 | 800 | 소폭 악화 |
| LIMIT | p95 / p99 | 616 / 679 ms | 620 / 666 ms | 유사 |
| LIMIT | throughput | 208.99 req/s | 215.66 req/s | 개선 |

## 해석

1. NORMAL 구간
- split 적용 후 pending/지연/처리량이 모두 개선되어 기본 구간 안정성은 좋아졌다.

2. BURST/LIMIT 구간
- 처리량은 증가했지만 p95 지연은 여전히 임계 초과.
- hot key 구간 병목은 구조 분리 스캐폴딩만으로 해결되지 않았고,
  matching 경계(lock/settle) 최적화가 여전히 필요하다.

3. 정합성
- 모든 실행에서 우선순위 위반/과체결/중복체결은 0 유지.

## 결론

1. S4 완료 판정
- 전환 후 비교 리포트 1세트 작성 완료.
- split 전환으로 baseline(NORMAL) 개선 효과는 확인.

2. 후속 우선순위
- BURST/LIMIT 지연 개선을 위한 `matching` 경계 최적화(D단계 세부 튜닝)로 진행.
- 필요 시 role 분리 실행(`order`/`matching` 개별 프로세스) 측정을 추가해 edge별 병목을 재분해.
