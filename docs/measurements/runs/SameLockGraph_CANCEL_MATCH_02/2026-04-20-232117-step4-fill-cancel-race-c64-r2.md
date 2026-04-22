# Step4 단일 실행 기록

- 시각: `2026-04-20-232117`
- 시나리오: `체결 vs 취소 경쟁`
- 동시성: `64`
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
| Com_select | 13687 | 기록값 | - |
| Com_insert | 1010 | 기록값 | - |
| Com_update | 3833 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 30199 | 기록값 | - |
| Innodb_data_reads | 1 | 기록값 | - |
| Innodb_data_writes | 17881 | 기록값 | - |
| Innodb_buffer_pool_reads | 1 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 400037 | 기록값 | - |
| p95 latency | 263ms | <= 300ms | PASS |
| p99 latency | 342ms | <= 800ms | PASS |
| throughput | 31.23 req/s | 관측값 | - |
| 측정 소요 시간 | 32021ms | <= 300000ms | PASS |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `PASS`
