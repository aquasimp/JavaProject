#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
PROFILE="${1:-dev}"

cd "${ROOT_DIR}/backend"
./mvnw -pl hazri-server spring-boot:run -Dspring-boot.run.profiles="${PROFILE}"
