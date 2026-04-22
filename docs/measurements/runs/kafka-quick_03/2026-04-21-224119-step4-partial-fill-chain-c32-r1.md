# Step4 단일 실행 기록

- 시각: `2026-04-21-224119`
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
| Com_select | 12760 | 기록값 | - |
| Com_insert | 3455 | 기록값 | - |
| Com_update | 5939 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 33823 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 20935 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 279999 | 기록값 | - |
| p95 latency | 340ms | <= 300ms | FAIL |
| p99 latency | 467ms | <= 800ms | PASS |
| throughput | 29.53 req/s | 관측값 | - |
| 측정 소요 시간 | 33865ms | <= 30000ms | FAIL |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
