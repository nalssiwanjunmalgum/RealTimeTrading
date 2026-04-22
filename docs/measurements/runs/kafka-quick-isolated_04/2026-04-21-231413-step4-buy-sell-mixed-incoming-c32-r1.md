# Step4 단일 실행 기록

- 시각: `2026-04-21-231413`
- 시나리오: `동일 종목 BUY/SELL incoming 혼합 경쟁`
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
| Com_select | 11185 | 기록값 | - |
| Com_insert | 2741 | 기록값 | - |
| Com_update | 4752 | 기록값 | - |
| Com_delete | 0 | 기록값 | - |
| Questions | 28738 | 기록값 | - |
| Innodb_data_reads | 0 | 기록값 | - |
| Innodb_data_writes | 17567 | 기록값 | - |
| Innodb_buffer_pool_reads | 0 | 기록값 | - |
| Innodb_buffer_pool_read_requests | 304500 | 기록값 | - |
| p95 latency | 252ms | <= 300ms | PASS |
| p99 latency | 356ms | <= 800ms | PASS |
| throughput | 29.85 req/s | 관측값 | - |
| 측정 소요 시간 | 33498ms | <= 30000ms | FAIL |
| 우선순위 위반 | 0 | 0 | PASS |
| 과체결 위반 | 0 | 0 | PASS |
| 중복체결 위반 | 0 | 0 | PASS |

- 최종 판정: `FAIL`
