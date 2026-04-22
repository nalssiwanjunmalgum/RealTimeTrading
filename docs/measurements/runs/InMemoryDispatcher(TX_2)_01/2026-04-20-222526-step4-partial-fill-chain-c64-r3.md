# Step4 단일 실행 기록

- 시각: `2026-04-20-222526`
- 시나리오: `부분체결 연쇄 경쟁`
- 동시성: `64`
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
| Com_select | 13673 | 기록값 | - |
| Com_insert | 2222 | 기록값 | - |
| Com_update | 5056 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 31469 | 기록값 | - |
| Innodb_data_reads | 1 | 기록값 | - |
| Innodb_data_writes | 22495 | 기록값 | - |
| Innodb_buffer_pool_reads | 1 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 370756 | 기록값 | - |
| p95 latency | 686ms | <= 300ms | FAIL |
| p99 latency | 872ms | <= 800ms | FAIL |
| throughput | 29.15 req/s | 관측값 | - |
| 측정 소요 시간 | 34306ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
