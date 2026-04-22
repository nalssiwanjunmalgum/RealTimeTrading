# Step4 단일 실행 기록

- 시각: `2026-04-22-151737`
- 시나리오: `종목 분리 병행 처리`
- 동시성: `16`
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
| Com_select | 15867 | 기록값 | - |
| Com_insert | 3835 | 기록값 | - |
| Com_update | 9543 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 41916 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 24714 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 358588 | 기록값 | - |
| outbox retry attempts | 0 | 기록값 | - |
| outbox retryable_failed count | 0 | 기록값 | - |
| outbox dlq_sent count | 0 | 기록값 | - |
| outbox fatal_failed count | 0 | 기록값 | - |
| outbox pending count | 0 | 기록값 | - |
| outbox fail total | 0 | 기록값 | - |
| p95 latency | 96ms | <= 300ms | PASS |
| p99 latency | 138ms | <= 800ms | PASS |
| throughput | 30.90 req/s | 관측값 | - |
| 측정 소요 시간 | 32367ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
