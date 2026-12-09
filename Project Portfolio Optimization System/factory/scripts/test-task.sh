#!/usr/bin/env bash
# Task-scoped local quality gate for the agent factory.
# Default local path: affected unit/IT + optional API smoke / Playwright against the stand.
# Coverage gate is opt-in (--coverage). Semgrep / gitleaks / Trivy / Sonar stay in CI only.
# Never rebuilds all Java services in parallel.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/modules.sh"

ROOT="$(project_root)"
FACTORY="$(factory_dir)"
REPORT_DIR="${FACTORY}/reports"
REPORT_JSON="${REPORT_DIR}/test-task.json"
COVERAGE_JSON="${REPORT_DIR}/coverage-changed.json"
COVERAGE_THRESHOLD="${COVERAGE_THRESHOLD:-70}"
RUN_COVERAGE=0
SKIP_SMOKE=0
SKIP_E2E=0
SKIP_STAND=0
FORCE_STAND=0
UNIT_ONLY=0
BASE_REF=""
KEEP_STAND=0
STARTED_STAND=0

usage() {
  cat <<'EOF'
Usage: factory/scripts/test-task.sh [options]

  Local default = tests only (unit/IT + optional smoke/e2e against stand).
  Coverage gate and scanners (Semgrep/gitleaks/Trivy/Sonar) belong in CI.

  --base <ref>       Diff base (default: origin/main or main)
  --unit-only        Maven/frontend unit tests only; no stand/smoke/e2e
  --coverage         Opt-in changed-line coverage gate (CI uses this; skip locally)
  --skip-smoke       Skip API/e2e adjacent smoke
  --skip-e2e         Skip Playwright
  --skip-stand       Never stand up apps (fail if smoke needed)
  --force-stand      Always ensure stand for smoke
  --keep-stand       Do not stand-down on exit
  -h, --help
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --base) BASE_REF="${2:-}"; shift 2 ;;
    --base=*) BASE_REF="${1#*=}"; shift ;;
    --unit-only) UNIT_ONLY=1; SKIP_SMOKE=1; SKIP_E2E=1; SKIP_STAND=1; shift ;;
    --coverage) RUN_COVERAGE=1; shift ;;
    --skip-smoke) SKIP_SMOKE=1; shift ;;
    --skip-e2e) SKIP_E2E=1; shift ;;
    --skip-stand) SKIP_STAND=1; shift ;;
    --force-stand) FORCE_STAND=1; shift ;;
    --keep-stand) KEEP_STAND=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "unknown option: $1" >&2; usage >&2; exit 1 ;;
  esac
done

mkdir -p "${REPORT_DIR}"

if [[ -z "${JAVA_HOME:-}" ]] || ! java -version 2>&1 | head -n1 | grep -q '"25\.'; then
  for candidate in \
    "/c/Program Files/Microsoft/jdk-25.0.3.9-hotspot" \
    "C:/Program Files/Microsoft/jdk-25.0.3.9-hotspot" \
    "/mnt/c/Program Files/Microsoft/jdk-25.0.3.9-hotspot"
  do
    if [[ -x "${candidate}/bin/java" ]]; then
      export JAVA_HOME="${candidate}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      break
    fi
  done
fi

resolve_python() {
  local candidate
  for candidate in \
    "${PY:-}" \
    "/c/Users/${USER:-${USERNAME:-Admin}}/AppData/Local/Programs/Python/Python311/python.exe" \
    "/c/Users/Admin/AppData/Local/Programs/Python/Python311/python.exe" \
    "/c/Python311/python.exe" \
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
  echo "python3 required for report JSON" >&2
  return 1
}
PY="$(resolve_python)"
export PY

BASE_REF="$(resolve_diff_base "${BASE_REF}")"
echo "test-task base=${BASE_REF}"

mapfile -t MODULES < <(changed_paths_from_diff "${BASE_REF}" | map_paths_to_modules)
if ((${#MODULES[@]} == 0)); then
  echo "no mapped modules in diff; defaulting to libs/common-web (narrow probe)"
  MODULES=(libs/common-web)
fi

echo "affected modules:"
printf '  - %s\n' "${MODULES[@]}"

STEPS_FILE="$(mktemp)"
OVERALL=0
NEED_STAND=0

for m in "${MODULES[@]}"; do
  if module_needs_stand "${m}"; then
    NEED_STAND=1
  fi
done
if (( FORCE_STAND == 1 )); then
  NEED_STAND=1
fi
if (( UNIT_ONLY == 1 || SKIP_STAND == 1 )); then
  NEED_STAND=0
fi

write_report() {
  "${PY}" - "${REPORT_JSON}" "${COVERAGE_JSON}" "${BASE_REF}" "${COVERAGE_THRESHOLD}" "${OVERALL}" "${STEPS_FILE}" <<'PY'
import json, sys
out, cov_path, base, thr, overall, steps_path = sys.argv[1:7]
steps = []
with open(steps_path, encoding="utf-8") as fh:
    for line in fh:
        line = line.rstrip("\n")
        if not line:
            continue
        name, ok, detail = line.split("\t", 2)
        steps.append({"name": name, "ok": ok == "1", "detail": detail})
coverage = None
try:
    with open(cov_path, encoding="utf-8") as fh:
        coverage = json.load(fh)
except Exception:
    pass
payload = {
    "base": base,
    "coverageThreshold": int(thr),
    "passed": int(overall) == 0,
    "steps": steps,
    "coverage": coverage,
}
with open(out, "w", encoding="utf-8") as fh:
    json.dump(payload, fh, indent=2)
    fh.write("\n")
print(f"wrote {out}")
PY
}

cleanup() {
  local rc=$?
  write_report || true
  rm -f "${STEPS_FILE}"
  if (( STARTED_STAND == 1 && KEEP_STAND == 0 )); then
    echo "standing down (started by test-task)"
    bash "${SCRIPT_DIR}/stand-down.sh" || true
  fi
  exit "${rc}"
}
trap cleanup EXIT

record() {
  local name="$1" ok="$2" detail="$3"
  printf '%s\t%s\t%s\n' "${name}" "${ok}" "${detail}" >> "${STEPS_FILE}"
  if [[ "${ok}" != "1" ]]; then
    OVERALL=1
  fi
}

ensure_libs() {
  local need_common=0 need_sec=0 need_contracts=0
  local m
  for m in "${MODULES[@]}"; do
    case "${m}" in
      services/*|libs/common-security)
        need_common=1
        need_sec=1
        ;;
      libs/service-contracts|services/gateway|services/domain|services/finance|services/notify|services/calc|services/fts)
        need_contracts=1
        ;;
    esac
  done
  if (( need_common == 1 )); then
    mvn -f "${ROOT}/libs/common-web/pom.xml" -q install -DskipTests
  fi
  if (( need_sec == 1 )); then
    mvn -f "${ROOT}/libs/common-security/pom.xml" -q install -DskipTests
  fi
  if (( need_contracts == 1 )); then
    mvn -f "${ROOT}/libs/service-contracts/pom.xml" -q install -DskipTests
  fi
}

run_maven_module() {
  local module="$1"
  local pom
  pom="$(maven_pom_for_module "${module}")"
  if [[ ! -f "${pom}" ]]; then
    record "maven:${module}" 0 "missing pom"
    return
  fi
  echo "mvn test -f ${module}/pom.xml"
  if mvn -f "${pom}" test; then
    record "maven:${module}" 1 "ok"
  else
    record "maven:${module}" 0 "mvn test failed"
  fi
}

run_frontend_unit() {
  if [[ ! -f "${ROOT}/frontend/package.json" ]]; then
    return
  fi
  echo "frontend lint"
  if (cd "${ROOT}/frontend" && npm ci --no-audit --no-fund && npm run lint); then
    record "frontend:lint" 1 "ok"
  else
    record "frontend:lint" 0 "lint failed"
  fi
}

ensure_stand() {
  if [[ -f "$(stand_env_path)" ]]; then
    load_stand_env
    echo "reusing stand ${COMPOSE_PROJECT_NAME} (ensure full stack)"
    bash "${SCRIPT_DIR}/stand-up.sh"
    load_stand_env
    record "stand" 1 "reuse ${COMPOSE_PROJECT_NAME}"
    return
  fi
  if (( SKIP_STAND == 1 )); then
    if (( SKIP_SMOKE == 1 && SKIP_E2E == 1 )); then
      echo "stand skipped (--skip-stand with smoke/e2e disabled)"
      record "stand" 1 "skipped"
      return
    fi
    echo "stand required but --skip-stand set" >&2
    record "stand" 0 "missing stand"
    return
  fi
  echo "standing up full stack (--no-build); bootstrap images serially if missing"
  if ! bash "${SCRIPT_DIR}/stand-up.sh"; then
    echo "images missing — serial bootstrap of needed apps for smoke"
    mapfile -t APPS < <(printf '%s\n' "${MODULES[@]}" | stand_apps_for_modules)
    if ((${#APPS[@]} == 0)); then
      APPS=("${APP_SERVICES[@]}")
    fi
    bash "${SCRIPT_DIR}/stand-up.sh" --infra-only
    bash "${SCRIPT_DIR}/stand-build.sh" "${APPS[@]}"
    bash "${SCRIPT_DIR}/stand-up.sh" --services "$(IFS=,; echo "${APPS[*]}")" --no-build
  fi
  STARTED_STAND=1
  load_stand_env
  record "stand" 1 "up ${COMPOSE_PROJECT_NAME}"
}

run_smoke_api() {
  if (( SKIP_SMOKE == 1 )); then
    return
  fi
  load_stand_env
  export GATEWAY_URL="${GATEWAY_URL:-http://localhost:${HOST_GATEWAY_HTTP_PORT:-18090}}"
  if command -v postman >/dev/null 2>&1; then
    echo "postman collection run ppo-smoke"
    if postman collection run "${FACTORY}/postman/collections/ppo-smoke" \
        --env-var "GATEWAY_URL=${GATEWAY_URL}" \
        --env-var "baseUrl=${GATEWAY_URL}"; then
      record "smoke:postman" 1 "ok"
      return
    fi
    echo "postman CLI failed; falling back to curl smoke"
  fi
  if bash "${SCRIPT_DIR}/lib/smoke-api.sh"; then
    record "smoke:api" 1 "ok"
  else
    record "smoke:api" 0 "failed"
  fi
}

run_e2e() {
  if (( SKIP_E2E == 1 || SKIP_SMOKE == 1 )); then
    return
  fi
  load_stand_env
  export BASE_URL="${BASE_URL:-http://localhost:${HOST_FRONTEND_PORT:-5173}}"
  echo "playwright smoke BASE_URL=${BASE_URL}"
  if (cd "${FACTORY}/e2e" && npm ci --no-audit --no-fund && npx playwright install chromium && npm run test:smoke); then
    record "smoke:e2e" 1 "ok"
  else
    record "smoke:e2e" 0 "failed"
  fi
}

ensure_libs

for m in "${MODULES[@]}"; do
  case "${m}" in
    libs/*|services/*) run_maven_module "${m}" ;;
    frontend) run_frontend_unit ;;
    e2e|postman)
      if (( UNIT_ONLY == 0 )); then
        NEED_STAND=1
      fi
      ;;
  esac
done

if (( NEED_STAND == 1 )); then
  if (( UNIT_ONLY == 1 )); then
    echo "stand skipped (--unit-only)"
    record "stand" 1 "skipped"
  else
    ensure_stand
    run_smoke_api
    run_e2e
  fi
fi

if (( RUN_COVERAGE == 1 )); then
  echo "coverage gate ≥ ${COVERAGE_THRESHOLD}% changed lines"
  if "${PY}" "${SCRIPT_DIR}/lib/coverage_changed.py" "${BASE_REF}" "${COVERAGE_THRESHOLD}" "${COVERAGE_JSON}"; then
    record "coverage" 1 "ok"
  else
    record "coverage" 0 "below threshold"
  fi
else
  echo "coverage gate skipped (local default); pass --coverage or rely on CI"
  record "coverage" 1 "skipped"
fi

if (( OVERALL != 0 )); then
  echo "test-task FAILED"
  exit 1
fi
echo "test-task PASSED"
exit 0
