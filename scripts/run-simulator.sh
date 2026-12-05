#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

cd "${ROOT_DIR}/backend"
./mvnw -q -pl hazri-core test-compile compile
java -cp "hazri-core/target/classes" com.xnacro.hazri.core.sim.SimulationMain
