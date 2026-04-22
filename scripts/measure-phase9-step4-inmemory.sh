#!/usr/bin/env bash
set -euo pipefail

STEP4_OUTPUT_DIR="${STEP4_OUTPUT_DIR:-docs/measurements/runs/inmemory}" \
  scripts/measure-phase9-step4.sh

