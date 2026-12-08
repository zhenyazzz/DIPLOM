#!/usr/bin/env bash
set -euo pipefail

# Fail if the PR diff weakens or deletes tests / lowers coverage threshold.

BASE_REF="${1:-}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"

ROOT="$(factory_root)"
GIT_ROOT="$(git_root)"
if [[ -z "${BASE_REF}" ]]; then
  BASE_REF="$(resolve_diff_base "")"
fi

DIFF="$(git -C "${GIT_ROOT}" diff "${BASE_REF}...HEAD" -- \
  ':(glob)**/*Test.java' \
  ':(glob)**/*Tests.java' \
  ':(glob)**/*.spec.ts' \
  ':(glob)**/test-task.sh' \
  ':(glob)**/ci.yml' \
  ':(glob)**/coverage_changed.py' \
  ':(glob)**/playwright.config.ts' \
  || true)"

if [[ -z "${DIFF}" ]]; then
  echo "tests-not-weakened: no test-related diff"
  exit 0
fi

violations=0

if echo "${DIFF}" | grep -E '^\-\s*(@Test|@ParameterizedTest|test\(|it\(|describe\()' >/dev/null; then
  if ! echo "${DIFF}" | grep -E '^\+\s*(@Test|@ParameterizedTest|test\(|it\(|describe\()' >/dev/null; then
    echo "tests-not-weakened: removed test annotations/calls without replacements" >&2
    violations=1
  fi
fi

if echo "${DIFF}" | grep -E '^\-.*(@Disabled|@Ignored|xit\(|xdescribe\(|test\.skip|it\.skip)' >/dev/null; then
  true
fi

if echo "${DIFF}" | grep -E '^\+.*(enabled\s*=\s*false|@Disabled|@Ignored|test\.skip|it\.skip|xit\(|xdescribe\()' >/dev/null; then
  echo "tests-not-weakened: newly skipped/disabled tests" >&2
  violations=1
fi

if echo "${DIFF}" | grep -E '^\-.*threshold.*70|^\-.*COVERAGE_THRESHOLD=70|^\-.*"threshold":\s*70' >/dev/null; then
  if echo "${DIFF}" | grep -E '^\+.*threshold.*[0-6][0-9]|^\+.*COVERAGE_THRESHOLD=[0-6][0-9]' >/dev/null; then
    echo "tests-not-weakened: coverage threshold lowered below 70" >&2
    violations=1
  fi
fi

deleted="$(git -C "${GIT_ROOT}" diff --diff-filter=D --name-only "${BASE_REF}...HEAD" -- \
  ':(glob)**/*Test.java' ':(glob)**/*Tests.java' ':(glob)**/*.spec.ts' || true)"
if [[ -n "${deleted}" ]]; then
  echo "tests-not-weakened: deleted test files:" >&2
  echo "${deleted}" >&2
  violations=1
fi

if (( violations > 0 )); then
  exit 1
fi
echo "tests-not-weakened: OK"
