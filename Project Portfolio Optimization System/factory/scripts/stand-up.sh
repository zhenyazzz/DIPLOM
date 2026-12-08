#!/usr/bin/env bash
# Factory stand workflow:
#   Start of day:  factory/scripts/stand-up.sh
#       → full stack (infra + all apps + frontend) from existing images (--no-build).
#   Bootstrap once: factory/scripts/stand-build.sh --all
#       → serial image build if images are missing (never parallel).
#   After a task:  factory/scripts/stand-build.sh <svc...>  OR  factory/scripts/stand-up.sh --rebuild-changed
#       → rebuild ONLY changed services, restart those; rest stay up.
# Never: full parallel --build of all Java images. COMPOSE_PARALLEL_LIMIT=1 always.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/common.sh"
# shellcheck disable=SC1091
source "${SCRIPT_DIR}/lib/ports.sh"

ROOT="$(factory_root)"
ENV_FILE="$(stand_env_path)"
INFRA_ENV="${ROOT}/infra/.env"

INFRA_ONLY=0
DO_BUILD=0
NO_BUILD=1
REBUILD_CHANGED=0
ALL_APPS=0
SERVICES_CSV=""
BASE_REF=""
WAIT_HEALTH=1

usage() {
  cat <<'EOF'
Usage: factory/scripts/stand-up.sh [options]

  (no flags)            Start/ensure FULL stack from existing images (--no-build)
  --infra-only          Start only postgres, redis, kafka, minio
  --no-build            Use existing images (default)
  --build               Build images first (serial); requires --services, --rebuild-changed, or --all-apps
  --services a,b        App services to start/restart (comma-separated)
  --rebuild-changed     Diff vs --base → serial build → restart only those
  --all-apps            Explicitly target every app (with --build: serial rebuild all — bootstrap only)
  --base <ref>          Base ref for --rebuild-changed
  --no-wait             Skip health waits
  -h, --help            Show help

Fresh stand writes .stand.env (ports + COMPOSE_PROJECT_NAME).
Default: full stack, no image rebuild (fast start-of-day).
Missing images → run: factory/scripts/stand-build.sh --all   (serial bootstrap)
After task → rebuild only changed, leave the rest running.
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --infra-only) INFRA_ONLY=1; shift ;;
    --no-build) NO_BUILD=1; DO_BUILD=0; shift ;;
    --build) DO_BUILD=1; NO_BUILD=0; shift ;;
    --services) SERVICES_CSV="${2:-}"; shift 2 ;;
    --services=*) SERVICES_CSV="${1#*=}"; shift ;;
    --rebuild-changed) REBUILD_CHANGED=1; DO_BUILD=1; NO_BUILD=0; shift ;;
    --all-apps) ALL_APPS=1; shift ;;
    --base) BASE_REF="${2:-}"; shift 2 ;;
    --base=*) BASE_REF="${1#*=}"; shift ;;
    --no-wait) WAIT_HEALTH=0; shift ;;
    -h|--help) usage; exit 0 ;;
    *)
      echo "unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

require_docker
export COMPOSE_PARALLEL_LIMIT=1

read_env_value() {
  local file="$1"
  local key="$2"
  local line
  if [[ ! -f "${file}" ]]; then
    return 0
  fi
  line="$(grep -E "^${key}=" "${file}" | tail -n 1 || true)"
  if [[ -z "${line}" ]]; then
    return 0
  fi
  local value="${line#*=}"
  value="${value%$'\r'}"
  if [[ "${value}" == \"*\" ]]; then
    value="${value:1:${#value}-2}"
    value="${value//\\\"/\"}"
    value="${value//\\\\/\\}"
  fi
  printf '%s' "${value}"
}

ensure_fresh_env() {
  if [[ -z "${CORE_JWT_SECRET:-}" ]]; then
    CORE_JWT_SECRET="$(read_env_value "${INFRA_ENV}" CORE_JWT_SECRET || true)"
  fi
  CORE_JWT_SECRET="${CORE_JWT_SECRET:-local-dev-secret-at-least-32-bytes!!}"
  if (( ${#CORE_JWT_SECRET} < 32 )); then
    echo "CORE_JWT_SECRET must be at least 32 bytes" >&2
    exit 1
  fi

  NOTIFY_EMAIL_MODE="${NOTIFY_EMAIL_MODE:-$(read_env_value "${INFRA_ENV}" NOTIFY_EMAIL_MODE)}"
  NOTIFY_EMAIL_MODE="${NOTIFY_EMAIL_MODE:-stub}"
  NOTIFY_MAIL_HOST="${NOTIFY_MAIL_HOST:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_HOST)}"
  NOTIFY_MAIL_PORT="${NOTIFY_MAIL_PORT:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_PORT)}"
  NOTIFY_MAIL_PORT="${NOTIFY_MAIL_PORT:-587}"
  NOTIFY_MAIL_USERNAME="${NOTIFY_MAIL_USERNAME:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_USERNAME)}"
  NOTIFY_MAIL_PASSWORD="${NOTIFY_MAIL_PASSWORD:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_PASSWORD)}"
  NOTIFY_MAIL_FROM="${NOTIFY_MAIL_FROM:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_FROM)}"
  NOTIFY_MAIL_OVERRIDE_TO="${NOTIFY_MAIL_OVERRIDE_TO:-$(read_env_value "${INFRA_ENV}" NOTIFY_MAIL_OVERRIDE_TO)}"

  PROJECT_NAME="${COMPOSE_PROJECT_NAME:-ppo-$$-$(printf '%04x' "${RANDOM}")}"
  PROJECT_NAME="$(echo "${PROJECT_NAME}" | tr '[:upper:]' '[:lower:]' | tr -cd 'a-z0-9_-')"

  HOST_PG_PORT="$(pick_free_port 15432)"
  HOST_REDIS_PORT="$(pick_free_port 16379)"
  HOST_KAFKA_PORT="$(pick_free_port 19092)"
  HOST_MINIO_API_PORT="$(pick_free_port 19000)"
  HOST_MINIO_CONSOLE_PORT="$(pick_free_port 19001)"
  HOST_IDENTITY_HTTP_PORT="$(pick_free_port 18080)"
  HOST_IDENTITY_GRPC_PORT="$(pick_free_port 19080)"
  HOST_DOMAIN_HTTP_PORT="$(pick_free_port 18084)"
  HOST_DOMAIN_GRPC_PORT="$(pick_free_port 19084)"
  HOST_CALC_HTTP_PORT="$(pick_free_port 18081)"
  HOST_CALC_GRPC_PORT="$(pick_free_port 19081)"
  HOST_FINANCE_HTTP_PORT="$(pick_free_port 18082)"
  HOST_FINANCE_GRPC_PORT="$(pick_free_port 19082)"
  HOST_FTS_HTTP_PORT="$(pick_free_port 18083)"
  HOST_FTS_GRPC_PORT="$(pick_free_port 19083)"
  HOST_NOTIFY_HTTP_PORT="$(pick_free_port 18087)"
  HOST_GATEWAY_HTTP_PORT="$(pick_free_port 18090)"
  HOST_FRONTEND_PORT="$(pick_free_port 5173)"

  NOTIFY_APP_BASE_URL="http://localhost:${HOST_FRONTEND_PORT}"

  umask 077
  {
    write_env_kv COMPOSE_PROJECT_NAME "${PROJECT_NAME}"
    write_env_kv CORE_JWT_SECRET "${CORE_JWT_SECRET}"
    write_env_kv NOTIFY_EMAIL_MODE "${NOTIFY_EMAIL_MODE}"
    write_env_kv NOTIFY_MAIL_HOST "${NOTIFY_MAIL_HOST}"
    write_env_kv NOTIFY_MAIL_PORT "${NOTIFY_MAIL_PORT}"
    write_env_kv NOTIFY_MAIL_USERNAME "${NOTIFY_MAIL_USERNAME}"
    write_env_kv NOTIFY_MAIL_PASSWORD "${NOTIFY_MAIL_PASSWORD}"
    write_env_kv NOTIFY_MAIL_FROM "${NOTIFY_MAIL_FROM}"
    write_env_kv NOTIFY_MAIL_OVERRIDE_TO "${NOTIFY_MAIL_OVERRIDE_TO}"
    write_env_kv NOTIFY_APP_BASE_URL "${NOTIFY_APP_BASE_URL}"
    write_env_kv HOST_PG_PORT "${HOST_PG_PORT}"
    write_env_kv HOST_REDIS_PORT "${HOST_REDIS_PORT}"
    write_env_kv HOST_KAFKA_PORT "${HOST_KAFKA_PORT}"
    write_env_kv HOST_MINIO_API_PORT "${HOST_MINIO_API_PORT}"
    write_env_kv HOST_MINIO_CONSOLE_PORT "${HOST_MINIO_CONSOLE_PORT}"
    write_env_kv HOST_IDENTITY_HTTP_PORT "${HOST_IDENTITY_HTTP_PORT}"
    write_env_kv HOST_IDENTITY_GRPC_PORT "${HOST_IDENTITY_GRPC_PORT}"
    write_env_kv HOST_DOMAIN_HTTP_PORT "${HOST_DOMAIN_HTTP_PORT}"
    write_env_kv HOST_DOMAIN_GRPC_PORT "${HOST_DOMAIN_GRPC_PORT}"
    write_env_kv HOST_CALC_HTTP_PORT "${HOST_CALC_HTTP_PORT}"
    write_env_kv HOST_CALC_GRPC_PORT "${HOST_CALC_GRPC_PORT}"
    write_env_kv HOST_FINANCE_HTTP_PORT "${HOST_FINANCE_HTTP_PORT}"
    write_env_kv HOST_FINANCE_GRPC_PORT "${HOST_FINANCE_GRPC_PORT}"
    write_env_kv HOST_FTS_HTTP_PORT "${HOST_FTS_HTTP_PORT}"
    write_env_kv HOST_FTS_GRPC_PORT "${HOST_FTS_GRPC_PORT}"
    write_env_kv HOST_NOTIFY_HTTP_PORT "${HOST_NOTIFY_HTTP_PORT}"
    write_env_kv HOST_GATEWAY_HTTP_PORT "${HOST_GATEWAY_HTTP_PORT}"
    write_env_kv HOST_FRONTEND_PORT "${HOST_FRONTEND_PORT}"
    write_env_kv BASE_URL "http://localhost:${HOST_FRONTEND_PORT}"
    write_env_kv GATEWAY_URL "http://localhost:${HOST_GATEWAY_HTTP_PORT}"
    write_env_kv IDENTITY_URL "http://localhost:${HOST_IDENTITY_HTTP_PORT}"
  } > "${ENV_FILE}"

  export COMPOSE_PROJECT_NAME="${PROJECT_NAME}"
}

print_endpoints() {
  echo
  echo "stand ready: ${COMPOSE_PROJECT_NAME}"
  if [[ "${INFRA_ONLY}" -eq 1 && -z "${SERVICES_CSV}" && "${REBUILD_CHANGED}" -eq 0 ]]; then
    echo "mode:      infra-only"
  fi
  echo "frontend:  http://localhost:${HOST_FRONTEND_PORT}"
  echo "gateway:   http://localhost:${HOST_GATEWAY_HTTP_PORT}"
  echo "identity:  http://localhost:${HOST_IDENTITY_HTTP_PORT}"
  echo "env file:  ${ENV_FILE}"
}

resolve_target_apps() {
  local -a targets=()
  local line
  if [[ "${REBUILD_CHANGED}" -eq 1 ]]; then
    local base
    base="$(resolve_diff_base "${BASE_REF}")"
    echo "changed services vs ${base}:" >&2
    while IFS= read -r line; do
      [[ -z "${line}" ]] && continue
      targets+=("${line}")
      echo "  - ${line}" >&2
    done < <(changed_services_from_diff "${base}")
    if ((${#targets[@]} == 0)); then
      echo "no app services changed vs ${base}" >&2
    fi
  elif [[ -n "${SERVICES_CSV}" ]]; then
    while IFS= read -r line; do
      [[ -z "${line}" ]] && continue
      if is_app_service "${line}"; then
        targets+=("${line}")
      else
        echo "skip non-app service in --services: ${line}" >&2
      fi
    done < <(parse_service_list "${SERVICES_CSV}")
  elif [[ "${ALL_APPS}" -eq 1 ]]; then
    targets=("${APP_SERVICES[@]}")
  elif [[ "${INFRA_ONLY}" -eq 0 ]]; then
    targets=("${APP_SERVICES[@]}")
  fi
  printf '%s\n' "${targets[@]}"
}

if [[ "${DO_BUILD}" -eq 1 && "${REBUILD_CHANGED}" -eq 0 && -z "${SERVICES_CSV}" && "${ALL_APPS}" -eq 0 ]]; then
  echo "--build without --services/--rebuild-changed requires --all-apps (refusing full rebuild)" >&2
  exit 1
fi

STAND_EXISTS=0
if [[ -f "${ENV_FILE}" ]]; then
  STAND_EXISTS=1
fi

if [[ "${STAND_EXISTS}" -eq 1 ]]; then
  load_stand_env
  export COMPOSE_PROJECT_NAME
  if [[ "${INFRA_ONLY}" -eq 0 && -z "${SERVICES_CSV}" && "${REBUILD_CHANGED}" -eq 0 && "${DO_BUILD}" -eq 0 && "${ALL_APPS}" -eq 0 ]]; then
    echo "stand ${COMPOSE_PROJECT_NAME}: ensuring full stack is up (--no-build)"
    ALL_APPS=1
  else
    echo "updating stand ${COMPOSE_PROJECT_NAME}"
  fi
else
  ensure_fresh_env
  echo "starting stand ${COMPOSE_PROJECT_NAME} (full stack, --no-build)"
fi

mapfile -t TARGET_APPS < <(resolve_target_apps)
# Drop empty line mapfile can leave when resolver prints nothing.
if ((${#TARGET_APPS[@]} == 1)) && [[ -z "${TARGET_APPS[0]:-}" ]]; then
  TARGET_APPS=()
fi

echo "bringing up infra: ${INFRA_SERVICES[*]}"
compose_cmd up -d "${INFRA_SERVICES[@]}"

if [[ "${WAIT_HEALTH}" -eq 1 ]]; then
  wait_services_healthy "${INFRA_SERVICES[@]}"
fi

if [[ "${INFRA_ONLY}" -eq 1 && ${#TARGET_APPS[@]} -eq 0 ]]; then
  print_endpoints
  exit 0
fi

if [[ "${DO_BUILD}" -eq 1 && ${#TARGET_APPS[@]} -gt 0 ]]; then
  echo "serial build (COMPOSE_PARALLEL_LIMIT=1): ${TARGET_APPS[*]}"
  build_services_serial "${TARGET_APPS[@]}"
fi

if [[ ${#TARGET_APPS[@]} -gt 0 ]]; then
  echo "starting apps without parallel rebuild: ${TARGET_APPS[*]}"
  if [[ "${DO_BUILD}" -eq 1 ]]; then
    compose_cmd --profile apps up -d --no-build "${TARGET_APPS[@]}"
  else
    compose_cmd --profile apps up -d --no-build "${TARGET_APPS[@]}" || {
      echo "app start failed; images may be missing." >&2
      echo "Bootstrap (serial, once):  factory/scripts/stand-build.sh --all" >&2
      echo "Or only needed services:   factory/scripts/stand-build.sh ${TARGET_APPS[*]}" >&2
      echo "Then:                      factory/scripts/stand-up.sh" >&2
      exit 1
    }
  fi
  if [[ "${WAIT_HEALTH}" -eq 1 ]]; then
    wait_services_healthy "${TARGET_APPS[@]}"
  fi
fi

print_endpoints
