# Step4 단일 실행 기록

- 시각: `2026-04-20-223518`
- 시나리오: `종목 분리 병행 처리`
- 동시성: `64`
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
| Com_select | 14855 | 기록값 | - |
| Com_insert | 3208 | 기록값 | - |
| Com_update | 10778 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 35821 | 기록값 | - |
| Innodb_data_reads | 1 | 기록값 | - |
| Innodb_data_writes | 23521 | 기록값 | - |
| Innodb_buffer_pool_reads | 1 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 383271 | 기록값 | - |
| p95 latency | 335ms | <= 300ms | FAIL |
| p99 latency | 440ms | <= 800ms | PASS |
| throughput | 30.41 req/s | 관측값 | - |
| 측정 소요 시간 | 32887ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
