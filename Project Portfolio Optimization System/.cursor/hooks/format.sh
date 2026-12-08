#!/usr/bin/env bash
set -euo pipefail
# Cursor afterFileEdit hook: format/lint touched frontend files with oxlint when available.
# Reads JSON from stdin; fail-open on missing tools.

input="$(cat || true)"
file="$(printf '%s' "${input}" | python -c 'import json,sys
try:
  d=json.load(sys.stdin)
except Exception:
  d={}
print(d.get("file") or d.get("path") or d.get("uri") or "")' 2>/dev/null || true)"

if [[ -z "${file}" ]]; then
  echo '{}'
  exit 0
fi

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
rel="${file}"
case "${rel}" in
  "${root}"/*) rel="${rel#"${root}"/}" ;;
esac

case "${rel}" in
  frontend/src/*.{ts,tsx,js,jsx}|frontend/src/*)
    if [[ -f "${root}/frontend/package.json" ]] && command -v npx >/dev/null 2>&1; then
      (cd "${root}/frontend" && npx --yes oxlint --fix "${root}/${rel}" >/dev/null 2>&1 || true)
    fi
    ;;
esac

echo '{}'
exit 0
