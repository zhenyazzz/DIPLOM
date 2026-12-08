#!/usr/bin/env bash
# Full suite — NOT the default agent loop. For humans / nightly.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/modules.sh"

ROOT="$(project_root)"
FACTORY="$(factory_dir)"
export COMPOSE_PARALLEL_LIMIT=1

if [[ -z "${JAVA_HOME:-}" ]]; then
  if [[ -d "C:/Program Files/Microsoft/jdk-25.0.3.9-hotspot" ]]; then
    export JAVA_HOME="C:/Program Files/Microsoft/jdk-25.0.3.9-hotspot"
    export PATH="${JAVA_HOME}/bin:${PATH}"
  fi
fi

echo "test-all: installing shared libs"
mvn -f "${ROOT}/libs/common-web/pom.xml" -q install -DskipTests
mvn -f "${ROOT}/libs/common-security/pom.xml" -q install -DskipTests
mvn -f "${ROOT}/libs/service-contracts/pom.xml" -q install -DskipTests

for module in "${MAVEN_MODULE_ORDER[@]}"; do
  case "${module}" in
    libs/*) continue ;;
  esac
  echo "test-all: mvn test ${module}"
  mvn -f "${ROOT}/${module}/pom.xml" test
done

echo "test-all: frontend lint + build"
(cd "${ROOT}/frontend" && npm ci --no-audit --no-fund && npm run lint && npm run build)

if [[ ! -f "$(stand_env_path)" ]]; then
  bash "${SCRIPT_DIR}/stand-up.sh" || {
    bash "${SCRIPT_DIR}/stand-build.sh" --all
    bash "${SCRIPT_DIR}/stand-up.sh"
  }
else
  bash "${SCRIPT_DIR}/stand-up.sh"
fi
load_stand_env
bash "${SCRIPT_DIR}/lib/smoke-api.sh"
(cd "${FACTORY}/e2e" && npm ci --no-audit --no-fund && npx playwright install chromium && npm run test:smoke)

echo "test-all PASSED"
