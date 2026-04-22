# Step4 단일 실행 기록

- 시각: `2026-04-20-231538`
- 시나리오: `체결 vs 취소 경쟁`
- 동시성: `32`
- 반복: `1`

| 항목 | 값 | 기준 | 판정 |
| --- | --- | --- | --- |
| 요청 수 | 1000 | 1000 | PASS |
| 성공 수 | 1000 | - | - |
| 실패 수 | 0 | - | - |
| deadlock count | 0 | 0 | PASS |
| lock timeout count | 0 | <= 1/1000 req | PASS |
| lock acquisition failure | 0 | 기록값 | - |
| retry count | 0 | deadlock 최대 2회 | PASS |
| Com_select | 12392 | 기록값 | - |
| Com_insert | 1021 | 기록값 | - |
| Com_update | 3408 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 27543 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 17132 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 365232 | 기록값 | - |
| p95 latency | 126ms | <= 300ms | PASS |
| p99 latency | 166ms | <= 800ms | PASS |
| throughput | 31.19 req/s | 관측값 | - |
| 측정 소요 시간 | 32060ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `PASS`
