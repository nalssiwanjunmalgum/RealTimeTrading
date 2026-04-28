# Step4 단일 실행 기록

- 시각: `2026-04-28-225812`
- 시나리오: `동일 종목 다중 incoming 경쟁`
- 동시성: `80`
- 반복: `1`

| 항목 | 값 | 기준 | 판정 |
| --- | --- | --- | --- |
| 요청 수 | 1000 | 1000 | PASS |
| 성공 수 | 1000 | - | - |
| 실패 수 | 0 | - | - |
| 성공률 | 100.00% | 기록값 | - |
| 실패율 | 0.00% | 기록값 | - |
| deadlock count | 0 | 0 | PASS |
| lock timeout count | 0 | <= 1/1000 req | PASS |
| lock acquisition failure | 0 | 기록값 | - |
| retry count | 0 | deadlock 최대 2회 | PASS |
| Com_select | 8668 | 기록값 | - |
| Com_insert | 2940 | 기록값 | - |
| Com_update | 4943 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Com_commit | 2564 | 기록값 | - |
| Com_rollback | 0 | 기록값 | - |
| 요청당 read 수 | 8.67 | 기록값 | - |
| 요청당 write 수 | 7.88 | 기록값 | - |
| Questions | 24257 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 16550 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 228874 | 기록값 | - |
| outbox retry attempts | 0 | 기록값 | - |
| outbox retryable_failed count | 0 | 기록값 | - |
| outbox dlq_sent count | 0 | 기록값 | - |
| outbox fatal_failed count | 0 | 기록값 | - |
| outbox pending count | 800 | 기록값 | - |
| outbox fail total | 0 | 기록값 | - |
| relay cycle success | 23 | 기록값 | - |
| relay cycle error | 0 | 기록값 | - |
| relay candidate total | 1150 | 기록값 | - |
| publish dispatched | 1144 | 기록값 | - |
| publish retryable_failed | 0 | 기록값 | - |
| publish fatal_failed | 0 | 기록값 | - |
| publish dlq_dispatched | 0 | 기록값 | - |
| outbox status PUBLISHED | 1144 | 기록값 | - |
| outbox status RETRYABLE_FAILED | 0 | 기록값 | - |
| outbox status DLQ_SENT | 0 | 기록값 | - |
| outbox status FATAL_FAILED | 0 | 기록값 | - |
| kafka publish avg wait | 6.85ms | 기록값 | - |
| consume listener success | 420 | 기록값 | - |
| consume listener error | 0 | 기록값 | - |
| consume listener avg | 82.62ms | 기록값 | - |
| consume deserialize avg | 0.11ms | 기록값 | - |
| consume ack avg | 7.04ms | 기록값 | - |
| consume tx success total | 14968.76ms | 기록값 | - |
| consume tx error total | 0.00ms | 기록값 | - |
| consume dedupe duplicates | 0 | 기록값 | - |
| consume dedupe insert total | 1154.19ms | 기록값 | - |
| consume->matching success total | 13812.19ms | 기록값 | - |
| consume->matching error total | 0.00ms | 기록값 | - |
| matching total success | 13768.85ms | 기록값 | - |
| matching total error | 0.00ms | 기록값 | - |
| matching candidate query total | 1904.73ms | 기록값 | - |
| matching lock pair total | 3674.24ms | 기록값 | - |
| matching settle total | 5965.19ms | 기록값 | - |
| matching trades | 0 | 기록값 | - |
| Order Create 요청 수 | 1000 | 기록값 | - |
| Order Create 성공 수 | 1000 | 기록값 | - |
| Order Create 실패 수 | 0 | 기록값 | - |
| Order Create 성공률 | 100.00% | 기록값 | - |
| Order Create p95 latency | 620ms | 기록값 | - |
| Order Create p99 latency | 666ms | 기록값 | - |
| p95 latency | 620ms | <= 300ms | FAIL |
| p99 latency | 666ms | <= 800ms | PASS |
| throughput (create-only) | 215.66 req/s | 관측값 | - |
| 요청 처리 소요 시간 | 4637ms | <= 30000ms | PASS |
| Drain 대기 시간 | 30103ms | 기록값 | - |
| E2E 소요 시간(Create+Drain) | 34740ms | 기록값 | - |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
