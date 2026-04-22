# Step4 단일 실행 기록

- 시각: `2026-04-20-221102`
- 시나리오: `체결 vs 취소 경쟁`
- 동시성: `64`
- 반복: `1`

| 항목 | 값 | 기준 | 판정 |
| --- | --- | --- | --- |
| 요청 수 | 1000 | 1000 | PASS |
| 성공 수 | 1000 | - | - |
| 실패 수 | 0 | - | - |
| deadlock count | 1 | 0 | FAIL |
| lock timeout count | 0 | <= 1/1000 req | PASS |
| lock acquisition failure | 0 | 기록값 | - |
| retry count | 0 | deadlock 최대 2회 | PASS |
| Com_select | 13854 | 기록값 | - |
| Com_insert | 1013 | 기록값 | - |
| Com_update | 3858 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 30516 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 18601 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 407072 | 기록값 | - |
| p95 latency | 247ms | <= 300ms | PASS |
| p99 latency | 334ms | <= 800ms | PASS |
| throughput | 31.28 req/s | 관측값 | - |
| 측정 소요 시간 | 31973ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
