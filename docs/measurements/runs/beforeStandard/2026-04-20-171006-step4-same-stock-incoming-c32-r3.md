# Step4 단일 실행 기록

- 시각: `2026-04-20-171006`
- 시나리오: `동일 종목 다중 incoming 경쟁`
- 동시성: `32`
- 반복: `3`

| 항목 | 값 | 기준 | 판정 |
| --- | --- | --- | --- |
| 요청 수 | 1000 | 1000 | PASS |
| 성공 수 | 1000 | - | - |
| 실패 수 | 0 | - | - |
| deadlock count | 0 | 0 | PASS |
| lock timeout count | 0 | <= 1/1000 req | PASS |
| lock acquisition failure | 0 | 기록값 | - |
| retry count | 0 | deadlock 최대 2회 | PASS |
| p95 latency | 344ms | <= 300ms | FAIL |
| p99 latency | 498ms | <= 800ms | PASS |
| throughput | 29.33 req/s | 관측값 | - |
| 측정 소요 시간 | 34094ms | <= 300000ms | PASS |
| 우선순위 위반 | 1 | 0 | FAIL |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
