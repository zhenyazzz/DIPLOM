#!/usr/bin/env bash
set -euo pipefail

FACTORY_USED_PORTS="${FACTORY_USED_PORTS:-}"

port_in_used_list() {
  local port="$1"
  [[ " ${FACTORY_USED_PORTS} " == *" ${port} "* ]]
}

port_is_free() {
  local port="$1"
  if port_in_used_list "${port}"; then
    return 1
  fi
  if command -v ss >/dev/null 2>&1; then
    ! ss -Hln "( sport = :${port} )" 2>/dev/null | grep -q .
    return $?
  fi
  if command -v netstat >/dev/null 2>&1; then
    ! netstat -an 2>/dev/null | grep -Eq "[ ent:]${port}[[:space:]].*LISTEN"
    return $?
  fi
  (echo >/dev/tcp/127.0.0.1/"${port}") >/dev/null 2>&1 && return 1 || return 0
}

pick_free_port() {
  local start="$1"
  local port="$start"
  local tries=0
  while (( tries < 400 )); do
    if port_is_free "${port}"; then
      FACTORY_USED_PORTS="${FACTORY_USED_PORTS} ${port}"
      echo "${port}"
      return 0
    fi
    port=$((port + 1))
    tries=$((tries + 1))
  done
  echo "failed to find free port near ${start}" >&2
  return 1
}
