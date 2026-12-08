#!/usr/bin/env bash
# Serial image builder for the factory stand.
# Builds one compose service at a time (never parallel Maven/Docker builds).
# Usage:
#   factory/scripts/stand-build.sh identity
#   factory/scripts/stand-build.sh identity gateway
#   factory/scripts/stand-build.sh --changed [--base origin/main]
#   factory/scripts/stand-build.sh --all
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"

ALL=0
CHANGED=0
BASE_REF=""
SERVICES=()

usage() {
  cat <<'EOF'
Usage: factory/scripts/stand-build.sh [service...] [--changed] [--all] [--base <ref>]

Builds compose app images one-by-one with COMPOSE_PARALLEL_LIMIT=1.
Requires an active stand (.stand.env) so image tags match COMPOSE_PROJECT_NAME.

Examples:
  factory/scripts/stand-build.sh identity
  factory/scripts/stand-build.sh --changed
  factory/scripts/stand-build.sh --all
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --all) ALL=1; shift ;;
    --changed) CHANGED=1; shift ;;
    --base) BASE_REF="${2:-}"; shift 2 ;;
    --base=*) BASE_REF="${1#*=}"; shift ;;
    -h|--help) usage; exit 0 ;;
    --*)
      echo "unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
    *)
      SERVICES+=("$(normalize_service_name "$1")")
      shift
      ;;
  esac
done

require_docker
export COMPOSE_PARALLEL_LIMIT=1

ENV_FILE="$(stand_env_path)"
if [[ ! -f "${ENV_FILE}" ]]; then
  echo "missing ${ENV_FILE}; run factory/scripts/stand-up.sh first (writes .stand.env), then build" >&2
  exit 1
fi
load_stand_env
export COMPOSE_PROJECT_NAME

if [[ "${ALL}" -eq 1 ]]; then
  SERVICES=("${APP_SERVICES[@]}")
elif [[ "${CHANGED}" -eq 1 ]]; then
  base="$(resolve_diff_base "${BASE_REF}")"
  mapfile -t SERVICES < <(changed_services_from_diff "${base}")
  if ((${#SERVICES[@]} == 0)); then
    echo "no changed app services vs ${base}"
    exit 0
  fi
  echo "building changed vs ${base}: ${SERVICES[*]}"
fi

if ((${#SERVICES[@]} == 0)); then
  echo "pass service names, --changed, or --all" >&2
  usage >&2
  exit 1
fi

for svc in "${SERVICES[@]}"; do
  if ! is_app_service "${svc}"; then
    echo "not an app image service: ${svc}" >&2
    exit 1
  fi
done

echo "stand ${COMPOSE_PROJECT_NAME}: serial build of ${#SERVICES[@]} service(s)"
build_services_serial "${SERVICES[@]}"
echo "build done: ${SERVICES[*]}"
