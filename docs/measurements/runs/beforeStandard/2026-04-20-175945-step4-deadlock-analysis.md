# Step4 Deadlock 분석

- 기준 summary: `2026-04-20-175333-step4-summary.md`
- deadlock 발생 run 수: `4`
- deadlock 총합: `5`

## deadlock 발생 run

| 파일 | 시나리오 | 동시성 | 반복 | deadlock | timeout | p95 | p99 | 우선순위 위반 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2026-04-20-171543-step4-fill-cancel-race-c16-r1.md | 체결 vs 취소 경쟁 | 16 | 1 | 1 | 0 | 109 | 172 | 2 |
| 2026-04-20-171908-step4-fill-cancel-race-c16-r3.md | 체결 vs 취소 경쟁 | 16 | 3 | 2 | 0 | 107 | 150 | 2 |
| 2026-04-20-172529-step4-fill-cancel-race-c64-r1.md | 체결 vs 취소 경쟁 | 64 | 1 | 1 | 0 | 309 | 448 | 0 |
| 2026-04-20-172837-step4-fill-cancel-race-c64-r3.md | 체결 vs 취소 경쟁 | 64 | 3 | 1 | 0 | 339 | 434 | 0 |

## 시나리오 합계

| 시나리오 | deadlock 합계 |
| --- | --- |
| 체결 vs 취소 경쟁 | 5 |

## 1차 관찰

- deadlock은 `체결 vs 취소 경쟁` 시나리오에서만 발생했다.
- lock timeout은 동반되지 않았고, DB가 deadlock victim을 선택해 처리한 패턴이다.
- 재실행 우선순위: deadlock 발생 조합(시나리오+동시성) 먼저 반복 측정.
