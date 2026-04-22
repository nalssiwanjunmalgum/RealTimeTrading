#!/usr/bin/env bash
set -euo pipefail

INMEMORY_SUMMARY="${1:-}"
KAFKA_SUMMARY="${2:-}"

if [[ -z "${INMEMORY_SUMMARY}" ]]; then
  INMEMORY_SUMMARY="$(ls -1 docs/measurements/runs/inmemory/*-step4-summary.md 2>/dev/null | sort | tail -n 1 || true)"
fi
if [[ -z "${KAFKA_SUMMARY}" ]]; then
  KAFKA_SUMMARY="$(ls -1 docs/measurements/runs/kafka/*-step4-summary.md 2>/dev/null | sort | tail -n 1 || true)"
fi

if [[ -z "${INMEMORY_SUMMARY}" || ! -f "${INMEMORY_SUMMARY}" ]]; then
  echo "[compare] in_memory summary file not found: ${INMEMORY_SUMMARY}" >&2
  exit 1
fi
if [[ -z "${KAFKA_SUMMARY}" || ! -f "${KAFKA_SUMMARY}" ]]; then
  echo "[compare] kafka summary file not found: ${KAFKA_SUMMARY}" >&2
  exit 1
fi

OUT_DIR="${COMPARE_OUTPUT_DIR:-docs/measurements/analysis}"
mkdir -p "${OUT_DIR}"
TIMESTAMP="$(date +%Y-%m-%d-%H%M%S)"
OUT_FILE="${OUT_DIR}/${TIMESTAMP}-step4-inmemory-vs-kafka.md"

python3 - "${INMEMORY_SUMMARY}" "${KAFKA_SUMMARY}" "${OUT_FILE}" <<'PY'
import sys
from pathlib import Path

in_file = Path(sys.argv[1])
k_file = Path(sys.argv[2])
out_file = Path(sys.argv[3])

def parse_summary(path: Path):
    rows = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.startswith("| "):
            continue
        cols = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cols) < 21:
            continue
        if cols[0] in ("시나리오", "---"):
            continue
        scenario = cols[0]
        conc = cols[1]
        rep = cols[2]
        key = (scenario, conc, rep)
        rows[key] = {
            "deadlock": int(cols[3]),
            "timeout": int(cols[4]),
            "p95": int(cols[5]),
            "p99": int(cols[6]),
            "throughput": float(cols[7]),
            "priority": int(cols[17]),
            "oversell": int(cols[18]),
            "dupfill": int(cols[19]),
            "verdict": cols[20],
        }
    return rows

in_rows = parse_summary(in_file)
k_rows = parse_summary(k_file)
keys = sorted(set(in_rows.keys()) & set(k_rows.keys()))

lines = []
lines.append("# InMemory vs Kafka 비교 결과")
lines.append("")
lines.append(f"- InMemory: `{in_file}`")
lines.append(f"- Kafka: `{k_file}`")
lines.append(f"- 비교 건수: `{len(keys)}`")
lines.append("")
lines.append("| 시나리오 | 동시성 | 반복 | p95 Δ(ms) (K-I) | p99 Δ(ms) (K-I) | throughput Δ(req/s) (K-I) | deadlock Δ | timeout Δ | 정합성 위반(InMemory/Kafka) | 판정(InMemory/Kafka) |")
lines.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")

for key in keys:
    scenario, conc, rep = key
    i = in_rows[key]
    k = k_rows[key]
    p95d = k["p95"] - i["p95"]
    p99d = k["p99"] - i["p99"]
    thd = k["throughput"] - i["throughput"]
    dld = k["deadlock"] - i["deadlock"]
    tod = k["timeout"] - i["timeout"]
    inv_i = i["priority"] + i["oversell"] + i["dupfill"]
    inv_k = k["priority"] + k["oversell"] + k["dupfill"]
    lines.append(
        f"| {scenario} | {conc} | {rep} | {p95d} | {p99d} | {thd:.2f} | {dld} | {tod} | {inv_i}/{inv_k} | {i['verdict']}/{k['verdict']} |"
    )

if not keys:
    lines.append("")
    lines.append("> 공통 키(시나리오/동시성/반복)가 없어 비교할 수 없습니다.")

out_file.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(out_file)
PY

echo "[compare] wrote ${OUT_FILE}"

