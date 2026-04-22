# Step4 단일 실행 기록

- 시각: `2026-04-22-151620`
- 시나리오: `부분체결 연쇄 경쟁`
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
| Com_select | 16088 | 기록값 | - |
| Com_insert | 4127 | 기록값 | - |
| Com_update | 6412 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 41593 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 22482 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 344707 | 기록값 | - |
| outbox retry attempts | 0 | 기록값 | - |
| outbox retryable_failed count | 0 | 기록값 | - |
| outbox dlq_sent count | 0 | 기록값 | - |
| outbox fatal_failed count | 0 | 기록값 | - |
| outbox pending count | 0 | 기록값 | - |
| outbox fail total | 0 | 기록값 | - |
| p95 latency | 229ms | <= 300ms | PASS |
| p99 latency | 286ms | <= 800ms | PASS |
| throughput | 30.22 req/s | 관측값 | - |
| 측정 소요 시간 | 33090ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
