# Step4 단일 실행 기록

- 시각: `2026-04-21-230816`
- 시나리오: `부분체결 연쇄 경쟁`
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
| Com_select | 12275 | 기록값 | - |
| Com_insert | 3489 | 기록값 | - |
| Com_update | 5788 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 32744 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 19834 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 286703 | 기록값 | - |
| p95 latency | 176ms | <= 300ms | PASS |
| p99 latency | 230ms | <= 800ms | PASS |
| throughput | 28.25 req/s | 관측값 | - |
| 측정 소요 시간 | 35402ms | <= 30000ms | FAIL |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
