#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"

ENV_FILE="$(stand_env_path)"

require_docker

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "no active stand (.stand.env missing); nothing to tear down"
  exit 0
fi

load_stand_env

echo "tearing down stand ${COMPOSE_PROJECT_NAME}"
compose_cmd --profile apps down -v --remove-orphans
rm -f "${ENV_FILE}"
echo "stand removed"
