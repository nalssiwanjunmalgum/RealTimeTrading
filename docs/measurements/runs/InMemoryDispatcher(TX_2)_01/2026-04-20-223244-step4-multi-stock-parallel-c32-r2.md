# Step4 단일 실행 기록

- 시각: `2026-04-20-223244`
- 시나리오: `종목 분리 병행 처리`
- 동시성: `32`
- 반복: `2`

| 항목 | 값 | 기준 | 판정 |
| --- | --- | --- | --- |
| 요청 수 | 1000 | 1000 | PASS |
| 성공 수 | 1000 | - | - |
| 실패 수 | 0 | - | - |
| deadlock count | 0 | 0 | PASS |
| lock timeout count | 0 | <= 1/1000 req | PASS |
| lock acquisition failure | 0 | 기록값 | - |
| retry count | 0 | deadlock 최대 2회 | PASS |
| Com_select | 15372 | 기록값 | - |
| Com_insert | 3154 | 기록값 | - |
| Com_update | 10616 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 36756 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 23307 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 404143 | 기록값 | - |
| p95 latency | 152ms | <= 300ms | PASS |
| p99 latency | 216ms | <= 800ms | PASS |
| throughput | 30.74 req/s | 관측값 | - |
| 측정 소요 시간 | 32527ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `PASS`
