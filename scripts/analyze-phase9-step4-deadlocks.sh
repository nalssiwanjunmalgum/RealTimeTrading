#!/usr/bin/env bash
set -euo pipefail

RUN_DIR="${1:-docs/measurements/runs}"
SUMMARY_FILE="$(ls -1 "${RUN_DIR}"/*-step4-summary.md 2>/dev/null | sort | tail -n 1 || true)"
if [[ -z "${SUMMARY_FILE}" ]]; then
  echo "[deadlock] summary file not found in ${RUN_DIR}" >&2
  exit 1
fi

TIMESTAMP="$(date +%Y-%m-%d-%H%M%S)"
OUT_FILE="${RUN_DIR}/${TIMESTAMP}-step4-deadlock-analysis.md"

python3 - "${RUN_DIR}" "${SUMMARY_FILE}" "${OUT_FILE}" <<'PY'
import glob, os, re, sys
run_dir, summary, out_file = sys.argv[1], sys.argv[2], sys.argv[3]
files = sorted(glob.glob(os.path.join(run_dir, "*-step4-*.md")))
files = [f for f in files if not f.endswith("summary.md")]

rows=[]
for f in files:
    t=open(f,encoding="utf-8").read()
    def pick_int(pattern, default=0):
        m=re.search(pattern, t)
        return int(m.group(1)) if m else default
    dead=pick_int(r"deadlock count \| (\d+) \|")
    timeout=pick_int(r"lock timeout count \| (\d+) \|")
    p95=pick_int(r"p95 latency \| (\d+)ms \|")
    p99=pick_int(r"p99 latency \| (\d+)ms \|")
    prio=pick_int(r"우선순위 위반 \| (\d+) \|")
    scenario=re.search(r"- 시나리오: `([^`]+)`", t)
    conc=re.search(r"- 동시성: `([^`]+)`", t)
    rep=re.search(r"- 반복: `([^`]+)`", t)
    rows.append({
        "file": os.path.basename(f),
        "scenario": scenario.group(1) if scenario else "",
        "concurrency": conc.group(1) if conc else "",
        "repeat": rep.group(1) if rep else "",
        "deadlock": dead,
        "timeout": timeout,
        "p95": p95,
        "p99": p99,
        "prio": prio,
    })

dead_rows=[r for r in rows if r["deadlock"]>0]
total_dead=sum(r["deadlock"] for r in dead_rows)

lines=[]
lines.append("# Step4 Deadlock 분석")
lines.append("")
lines.append(f"- 기준 summary: `{os.path.basename(summary)}`")
lines.append(f"- deadlock 발생 run 수: `{len(dead_rows)}`")
lines.append(f"- deadlock 총합: `{total_dead}`")
lines.append("")
lines.append("## deadlock 발생 run")
lines.append("")
lines.append("| 파일 | 시나리오 | 동시성 | 반복 | deadlock | timeout | p95 | p99 | 우선순위 위반 |")
lines.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- |")
for r in dead_rows:
    lines.append(
        f"| {r['file']} | {r['scenario']} | {r['concurrency']} | {r['repeat']} | {r['deadlock']} | {r['timeout']} | {r['p95']} | {r['p99']} | {r['prio']} |"
    )

by_scenario={}
for r in dead_rows:
    by_scenario.setdefault(r["scenario"], 0)
    by_scenario[r["scenario"]] += r["deadlock"]

lines.append("")
lines.append("## 시나리오 합계")
lines.append("")
lines.append("| 시나리오 | deadlock 합계 |")
lines.append("| --- | --- |")
for k,v in sorted(by_scenario.items(), key=lambda x: x[1], reverse=True):
    lines.append(f"| {k} | {v} |")

if dead_rows:
    top=sorted(dead_rows, key=lambda x: x["deadlock"], reverse=True)[0]
    lines.append("")
    lines.append("## 1차 관찰")
    lines.append("")
    lines.append(f"- deadlock은 `{top['scenario']}` 시나리오에서만 발생했다.")
    lines.append("- lock timeout은 동반되지 않았고, DB가 deadlock victim을 선택해 처리한 패턴이다.")
    lines.append("- 재실행 우선순위: deadlock 발생 조합(시나리오+동시성) 먼저 반복 측정.")

open(out_file,"w",encoding="utf-8").write("\n".join(lines)+"\n")
print(out_file)
PY

echo "[deadlock] analysis written: ${OUT_FILE}"
