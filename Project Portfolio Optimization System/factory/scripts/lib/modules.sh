#!/usr/bin/env bash
set -euo pipefail

MAVEN_MODULE_ORDER=(
  libs/common-web
  libs/common-security
  libs/service-contracts
  services/identity
  services/calc
  services/fts
  services/finance
  services/notify
  services/domain
  services/gateway
)

changed_paths_from_diff() {
  local base="$1"
  local root project_name
  root="$(git_root)"
  project_name="$(basename "$(project_root)")"

  local file path
  while IFS= read -r file; do
    [[ -z "${file}" ]] && continue
    path="${file//\\//}"
    if [[ -n "${project_name}" && "${path}" == "${project_name}/"* ]]; then
      path="${path#"${project_name}/"}"
    fi
    printf '%s\n' "${path}"
  done < <(
    {
      git -C "${root}" diff --name-only "${base}...HEAD" 2>/dev/null || true
      git -C "${root}" diff --name-only "${base}" 2>/dev/null || true
      git -C "${root}" diff --name-only --cached 2>/dev/null || true
      git -C "${root}" ls-files --others --exclude-standard 2>/dev/null || true
    } | awk 'NF && !seen[$0]++'
  )
}

map_paths_to_modules() {
  local -A hit=()
  local path
  while IFS= read -r path; do
    [[ -z "${path}" ]] && continue
    case "${path}" in
      libs/common-web/*|libs/common-web) hit[libs/common-web]=1 ;;
      libs/common-security/*|libs/common-security) hit[libs/common-security]=1 ;;
      libs/service-contracts/*|libs/service-contracts) hit[libs/service-contracts]=1 ;;
      services/identity/*|services/identity) hit[services/identity]=1 ;;
      services/calc/*|services/calc) hit[services/calc]=1 ;;
      services/fts/*|services/fts) hit[services/fts]=1 ;;
      services/finance/*|services/finance) hit[services/finance]=1 ;;
      services/notify/*|services/notify) hit[services/notify]=1 ;;
      services/domain/*|services/domain) hit[services/domain]=1 ;;
      services/gateway/*|services/gateway) hit[services/gateway]=1 ;;
      frontend/*|frontend) hit[frontend]=1 ;;
      factory/e2e/*|factory/e2e|e2e/*|e2e) hit[e2e]=1 ;;
      factory/postman/*|factory/postman|postman/*|postman) hit[postman]=1 ;;
    esac
  done

  local -A expand=()
  local m
  for m in "${!hit[@]}"; do
    expand["${m}"]=1
  done
  if [[ -n "${hit[libs/common-web]+x}" || -n "${hit[libs/common-security]+x}" || -n "${hit[libs/service-contracts]+x}" ]]; then
    for m in services/identity services/calc services/fts services/finance services/notify services/domain services/gateway; do
      expand["${m}"]=1
    done
  fi

  local ordered
  for ordered in "${MAVEN_MODULE_ORDER[@]}" frontend e2e postman; do
    if [[ -n "${expand[${ordered}]+x}" ]]; then
      printf '%s\n' "${ordered}"
    fi
  done
}

maven_pom_for_module() {
  local module="$1"
  printf '%s/%s/pom.xml' "$(factory_root)" "${module}"
}

module_needs_stand() {
  local module="$1"
  case "${module}" in
    frontend|e2e|postman) return 0 ;;
    *) return 1 ;;
  esac
}

stand_apps_for_modules() {
  local -A apps=()
  local module
  while IFS= read -r module; do
    case "${module}" in
      services/identity) apps[identity]=1 ;;
      services/domain) apps[domain]=1; apps[identity]=1; apps[gateway]=1 ;;
      services/gateway) apps[gateway]=1; apps[identity]=1 ;;
      services/calc) apps[calc]=1 ;;
      services/fts) apps[fts]=1 ;;
      services/finance) apps[finance]=1; apps[fts]=1 ;;
      services/notify) apps[notify]=1; apps[identity]=1 ;;
      frontend|e2e|postman)
        apps[identity]=1
        apps[gateway]=1
        apps[domain]=1
        apps[frontend]=1
        ;;
    esac
  done
  local ordered
  for ordered in identity calc fts finance notify domain gateway frontend; do
    if [[ -n "${apps[${ordered}]+x}" ]]; then
      printf '%s\n' "${ordered}"
    fi
  done
}
