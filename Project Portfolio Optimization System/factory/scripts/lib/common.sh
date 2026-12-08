#!/usr/bin/env bash
set -euo pipefail

export COMPOSE_PARALLEL_LIMIT="${COMPOSE_PARALLEL_LIMIT:-1}"

INFRA_SERVICES=(postgres redis kafka minio)
APP_SERVICES=(identity calc fts finance notify domain gateway frontend)
JVM_SERVICES=(identity calc fts finance notify domain gateway)

project_root() {
  local here
  here="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
  echo "${here}"
}

factory_dir() {
  echo "$(project_root)/factory"
}

factory_root() {
  project_root
}

git_root() {
  git -C "$(project_root)" rev-parse --show-toplevel 2>/dev/null
}

stand_env_path() {
  echo "$(project_root)/.stand.env"
}

compose_file() {
  echo "$(project_root)/infra/docker-compose.yml"
}

compose_cmd() {
  local env_file
  env_file="$(stand_env_path)"
  docker compose --project-directory "$(project_root)/infra" -f "$(compose_file)" --env-file "${env_file}" "$@"
}

require_docker() {
  if ! docker info >/dev/null 2>&1; then
    echo "docker is not running" >&2
    exit 1
  fi
}

write_env_kv() {
  local key="$1"
  local value="$2"
  local escaped
  escaped="${value//\\/\\\\}"
  escaped="${escaped//\"/\\\"}"
  printf '%s="%s"\n' "${key}" "${escaped}"
}

load_stand_env() {
  local env_file
  env_file="$(stand_env_path)"
  if [[ ! -f "${env_file}" ]]; then
    echo "missing ${env_file}; run factory/scripts/stand-up.sh first" >&2
    exit 1
  fi
  while IFS= read -r line || [[ -n "${line}" ]]; do
    line="${line%$'\r'}"
    [[ -z "${line}" || "${line}" == \#* ]] && continue
    local key="${line%%=*}"
    local value="${line#*=}"
    if [[ "${value}" == \"*\" ]]; then
      value="${value:1:${#value}-2}"
      value="${value//\\\"/\"}"
      value="${value//\\\\/\\}"
    fi
    printf -v "${key}" '%s' "${value}"
    export "${key}"
  done < "${env_file}"
}

normalize_service_name() {
  local raw="$1"
  raw="$(echo "${raw}" | tr '[:upper:]' '[:lower:]' | tr -d '[:space:]')"
  case "${raw}" in
    identity|domain|calc|finance|fts|notify|gateway|frontend|postgres|redis|kafka|minio)
      printf '%s' "${raw}"
      ;;
    *)
      echo "unknown service: ${raw}" >&2
      return 1
      ;;
  esac
}

parse_service_list() {
  local csv="$1"
  local -a out=()
  local part
  IFS=',' read -r -a parts <<< "${csv}"
  for part in "${parts[@]}"; do
    [[ -z "${part}" ]] && continue
    out+=("$(normalize_service_name "${part}")")
  done
  printf '%s\n' "${out[@]}"
}

is_app_service() {
  local svc="$1"
  local known
  for known in "${APP_SERVICES[@]}"; do
    if [[ "${known}" == "${svc}" ]]; then
      return 0
    fi
  done
  return 1
}

resolve_diff_base() {
  local preferred="${1:-}"
  if [[ -n "${preferred}" ]]; then
    printf '%s' "${preferred}"
    return 0
  fi
  local root
  root="$(git_root)"
  if [[ -z "${root}" ]]; then
    echo "not a git repository; pass --base <ref>" >&2
    return 1
  fi
  if git -C "${root}" rev-parse --verify origin/main >/dev/null 2>&1; then
    printf 'origin/main'
    return 0
  fi
  if git -C "${root}" rev-parse --verify main >/dev/null 2>&1; then
    printf 'main'
    return 0
  fi
  if git -C "${root}" rev-parse --verify origin/master >/dev/null 2>&1; then
    printf 'origin/master'
    return 0
  fi
  echo "cannot resolve base branch; pass --base <ref>" >&2
  return 1
}

changed_services_from_diff() {
  local base="$1"
  local root factory rel
  root="$(git_root)"
  factory="$(factory_root)"
  rel="${factory#"${root}"/}"
  rel="${rel#/}"

  local -A hit=()
  local file path svc
  while IFS= read -r file; do
    [[ -z "${file}" ]] && continue
    path="${file}"
    if [[ -n "${rel}" && "${path}" == "${rel}/"* ]]; then
      path="${path#"${rel}/"}"
    fi
    case "${path}" in
      services/identity/*|services/identity) hit[identity]=1 ;;
      services/domain/*|services/domain) hit[domain]=1 ;;
      services/calc/*|services/calc) hit[calc]=1 ;;
      services/finance/*|services/finance) hit[finance]=1 ;;
      services/fts/*|services/fts) hit[fts]=1 ;;
      services/notify/*|services/notify) hit[notify]=1 ;;
      services/gateway/*|services/gateway) hit[gateway]=1 ;;
      frontend/*|frontend) hit[frontend]=1 ;;
      libs/common-security/*|libs/common-web/*|libs/service-contracts/*|infra/docker/Dockerfile.jvm)
        for svc in "${JVM_SERVICES[@]}"; do
          hit["${svc}"]=1
        done
        ;;
      infra/docker-compose.yml)
        for svc in "${APP_SERVICES[@]}"; do
          hit["${svc}"]=1
        done
        ;;
    esac
  done < <(git -C "${root}" diff --name-only "${base}...HEAD" 2>/dev/null || git -C "${root}" diff --name-only "${base}")

  local ordered
  for ordered in "${APP_SERVICES[@]}"; do
    if [[ -n "${hit[${ordered}]+x}" ]]; then
      printf '%s\n' "${ordered}"
    fi
  done
}

wait_services_healthy() {
  local -a services=("$@")
  local deadline=$((SECONDS + 900))
  local svc cid health
  for svc in "${services[@]}"; do
    echo "waiting for healthy: ${svc}"
    while true; do
      cid="$(compose_cmd ps -q "${svc}" 2>/dev/null || true)"
      health="missing"
      if [[ -n "${cid}" ]]; then
        health="$(docker inspect --format='{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "${cid}" 2>/dev/null || echo missing)"
      fi
      if [[ "${health}" == "healthy" ]]; then
        break
      fi
      if (( SECONDS >= deadline )); then
        echo "timeout waiting for ${svc} (health=${health})" >&2
        compose_cmd ps
        compose_cmd logs --no-color --tail=120 "${svc}" || true
        exit 1
      fi
      sleep 5
    done
  done
}

build_services_serial() {
  local -a services=("$@")
  local svc
  if ((${#services[@]} == 0)); then
    echo "no services to build" >&2
    return 1
  fi
  export COMPOSE_PARALLEL_LIMIT=1
  for svc in "${services[@]}"; do
    echo "building (serial 1/1): ${svc}"
    compose_cmd build "${svc}"
  done
}
