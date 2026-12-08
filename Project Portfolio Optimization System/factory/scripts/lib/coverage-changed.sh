#!/usr/bin/env bash
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
resolve_python() {
  local candidate
  for candidate in \
    "${PY:-}" \
    "/c/Users/${USER:-${USERNAME:-Admin}}/AppData/Local/Programs/Python/Python311/python.exe" \
    "/c/Users/Admin/AppData/Local/Programs/Python/Python311/python.exe" \
    "python3" \
    "python"
  do
    [[ -z "${candidate}" ]] && continue
    if [[ -x "${candidate}" ]] || command -v "${candidate}" >/dev/null 2>&1; then
      if "${candidate}" -c 'import sys; raise SystemExit(0 if sys.version_info[0] >= 3 else 1)' >/dev/null 2>&1; then
        printf '%s' "${candidate}"
        return 0
      fi
    fi
  done
  return 1
}
PY="$(resolve_python)"
exec "${PY}" "${SCRIPT_DIR}/coverage_changed.py" "$@"
