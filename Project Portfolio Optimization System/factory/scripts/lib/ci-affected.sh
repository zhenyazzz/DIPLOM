#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/common.sh"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/modules.sh"

BASE="${1:?base ref}"
changed_paths_from_diff "${BASE}" | map_paths_to_modules | while IFS= read -r m; do
  case "${m}" in
    libs/*|services/*) printf '%s\n' "${m}" ;;
  esac
done
