#!/usr/bin/env bash
set -euo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://localhost:18090}"
EMAIL="${SMOKE_EMAIL:-admin@portfolio.local}"
PASSWORD="${SMOKE_PASSWORD:-Admin123!}"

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

login_json="$(curl -fsS -X POST "${GATEWAY_URL}/api/v1/auth/login" \
  -H 'Content-Type: application/json' \
  -d "{\"email\":\"${EMAIL}\",\"password\":\"${PASSWORD}\"}")"

TOKEN="$(printf '%s' "${login_json}" | "${PY}" -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')"
if [[ -z "${TOKEN}" ]]; then
  echo "smoke-api: missing accessToken" >&2
  exit 1
fi

curl -fsS "${GATEWAY_URL}/api/v1/users/me" -H "Authorization: Bearer ${TOKEN}" >/dev/null

gql_file="$(mktemp)"
curl -fsS -X POST "${GATEWAY_URL}/graphql" \
  -H "Authorization: Bearer ${TOKEN}" \
  -H 'Content-Type: application/json' \
  -d '{"query":"{ projects { id code title } }"}' > "${gql_file}"

"${PY}" - "${gql_file}" <<'PY'
import json, sys
with open(sys.argv[1], encoding="utf-8") as fh:
    body = json.load(fh)
errors = body.get("errors")
if errors:
    raise SystemExit(f"graphql errors: {errors}")
projects = body.get("data", {}).get("projects")
if not isinstance(projects, list):
    raise SystemExit(f"unexpected graphql body: {body}")
print("smoke-api: login → me → graphql projects OK")
PY
rm -f "${gql_file}"
