#!/usr/bin/env bash
set -euo pipefail

DIFY_DEPLOY_MODE="${DIFY_DEPLOY_MODE:-auto}" # auto | docker | host
DIFY_PROXY_CONTAINERS="${DIFY_PROXY_CONTAINERS:-docker-api-1,docker-worker-1,docker-worker_beat-1,docker-plugin_daemon-1,docker-sandbox-1}"
SSRF_CONTAINER="${SSRF_CONTAINER:-docker-ssrf_proxy-1}"
GATEWAY_URL_DOCKER="${GATEWAY_URL_DOCKER:-http://host.docker.internal:8087/actuator/health}"
GATEWAY_URL_HOST="${GATEWAY_URL_HOST:-http://localhost:8087/actuator/health}"
DOCKER_PROXY_URL="${DOCKER_PROXY_URL:-http://ssrf_proxy:3128}"
LOCAL_PROXY_URL="${LOCAL_PROXY_URL:-http://127.0.0.1:3128}"
DIFY_BASE_URL="${DIFY_BASE_URL:-http://localhost}"
EXPECT_FULL_PROXY="${EXPECT_FULL_PROXY:-true}"
STRICT_EGRESS="${STRICT_EGRESS:-false}"
STRICT_EGRESS_TEST_URL="${STRICT_EGRESS_TEST_URL:-https://example.com}"

IFS=',' read -r -a CONTAINERS <<< "${DIFY_PROXY_CONTAINERS}"

warn_count=0
ok_count=0

print_section() {
  printf '\n[%s] %s\n' "$1" "$2"
}

has_docker() {
  command -v docker >/dev/null 2>&1
}

exists_container() {
  local name="$1"
  local names
  names="$(docker ps --format '{{.Names}}' 2>/dev/null || true)"
  echo "${names}" | grep -qx "${name}"
}

is_good_http_code() {
  local code="$1"
  [[ "${code}" =~ ^2[0-9][0-9]$ || "${code}" =~ ^3[0-9][0-9]$ || "${code}" == "401" || "${code}" == "403" ]]
}

resolve_mode() {
  local mode
  mode="$(echo "${DIFY_DEPLOY_MODE}" | tr '[:upper:]' '[:lower:]')"
  if [[ "${mode}" == "docker" || "${mode}" == "host" ]]; then
    echo "${mode}"
    return
  fi

  if has_docker; then
    for name in "${CONTAINERS[@]}"; do
      if exists_container "${name}"; then
        echo "docker"
        return
      fi
    done
  fi
  echo "host"
}

run_docker_checks() {
  if ! has_docker; then
    echo "docker command not found, cannot run docker mode checks"
    warn_count=$((warn_count + 1))
    return
  fi

  print_section 1 "container proxy env"
  for name in "${CONTAINERS[@]}"; do
    if ! exists_container "${name}"; then
      echo "- ${name}: missing (skip)"
      warn_count=$((warn_count + 1))
      continue
    fi

    echo "- ${name}:"
    env_dump="$(docker exec "${name}" sh -lc 'printf "  HTTP_PROXY=%s\n  HTTPS_PROXY=%s\n  NO_PROXY=%s\n" "${HTTP_PROXY:-${http_proxy:-}}" "${HTTPS_PROXY:-${https_proxy:-}}" "${NO_PROXY:-${no_proxy:-}}"' 2>/dev/null || true)"
    if [[ -z "${env_dump}" ]]; then
      echo "  cannot read env"
      warn_count=$((warn_count + 1))
      continue
    fi
    echo "${env_dump}"

    if echo "${env_dump}" | grep -q 'HTTP_PROXY=$'; then
      echo "  warning: HTTP_PROXY is empty"
      warn_count=$((warn_count + 1))
    else
      ok_count=$((ok_count + 1))
    fi

    if [[ "${EXPECT_FULL_PROXY}" == "true" ]] && echo "${env_dump}" | grep -Eiq 'NO_PROXY=.*(^|,)[[:space:]]*host\.docker\.internal([[:space:]]*,|$)'; then
      echo "  warning: NO_PROXY contains host.docker.internal, gateway calls may bypass proxy"
      warn_count=$((warn_count + 1))
    fi
  done

  print_section 2 "gateway connectivity from each container"
  for name in "${CONTAINERS[@]}"; do
    if ! exists_container "${name}"; then
      continue
    fi
    echo "- ${name}: ${GATEWAY_URL_DOCKER}"
    docker exec -e TARGET_URL="${GATEWAY_URL_DOCKER}" -e PROXY_URL="${DOCKER_PROXY_URL}" "${name}" sh -lc '
if ! command -v curl >/dev/null 2>&1; then
  echo "  curl=missing"
  exit 0
fi
direct_code=$(curl -sS -m 8 -o /dev/null -w "%{http_code}" "${TARGET_URL}" || true)
proxy_code=$(curl -sS -m 8 -x "${PROXY_URL}" -o /dev/null -w "%{http_code}" "${TARGET_URL}" || true)
echo "  direct_http_code=${direct_code}"
echo "  via_proxy_http_code=${proxy_code}"
' || true
  done

  if [[ "${STRICT_EGRESS}" == "true" ]]; then
    print_section 4 "strict egress check (direct outbound should fail)"
    for name in "${CONTAINERS[@]}"; do
      if ! exists_container "${name}"; then
        continue
      fi
      echo "- ${name}: ${STRICT_EGRESS_TEST_URL}"
      result="$(docker exec -e TARGET_URL="${STRICT_EGRESS_TEST_URL}" -e PROXY_URL="${DOCKER_PROXY_URL}" "${name}" sh -lc '
if ! command -v curl >/dev/null 2>&1; then
  echo "direct=missing proxy=missing"
  exit 0
fi
direct_code=$(curl -sS -m 8 -o /dev/null -w "%{http_code}" "${TARGET_URL}" || true)
proxy_code=$(curl -sS -m 8 -x "${PROXY_URL}" -o /dev/null -w "%{http_code}" "${TARGET_URL}" || true)
echo "direct=${direct_code} proxy=${proxy_code}"
' || true)"
      echo "  ${result}"
      direct_code="$(echo "${result}" | sed -n 's/.*direct=\([0-9][0-9][0-9]\).*/\1/p' | head -n1)"
      proxy_code="$(echo "${result}" | sed -n 's/.*proxy=\([0-9][0-9][0-9]\).*/\1/p' | head -n1)"

      if is_good_http_code "${direct_code:-000}"; then
        echo "  warning: direct outbound is reachable, strict egress is NOT enforced"
        warn_count=$((warn_count + 1))
      else
        ok_count=$((ok_count + 1))
      fi
      if is_good_http_code "${proxy_code:-000}"; then
        ok_count=$((ok_count + 1))
      else
        echo "  warning: outbound via proxy failed, verify proxy ACL"
        warn_count=$((warn_count + 1))
      fi
    done
  fi

  print_section 3 "ssrf proxy access log (recent)"
  if exists_container "${SSRF_CONTAINER}"; then
    docker exec "${SSRF_CONTAINER}" sh -lc '
found=0
for f in /var/log/squid/access.log /var/log/access.log; do
  if [ -f "$f" ]; then
    found=1
    echo "  file: $f"
    tail -n 80 "$f" | grep -E "host\.docker\.internal:8087| host\.docker\.internal | 8087 " || true
  fi
done
if [ "$found" -eq 0 ]; then
  echo "  no squid access log found in common paths"
fi
' || true
  else
    echo "- ${SSRF_CONTAINER}: missing (skip)"
    warn_count=$((warn_count + 1))
  fi
}

run_host_checks() {
  print_section 1 "host proxy env"
  local current_http_proxy current_https_proxy current_no_proxy
  current_http_proxy="${HTTP_PROXY:-${http_proxy:-}}"
  current_https_proxy="${HTTPS_PROXY:-${https_proxy:-}}"
  current_no_proxy="${NO_PROXY:-${no_proxy:-}}"
  printf '  HTTP_PROXY=%s\n' "${current_http_proxy}"
  printf '  HTTPS_PROXY=%s\n' "${current_https_proxy}"
  printf '  NO_PROXY=%s\n' "${current_no_proxy}"

  if [[ -z "${current_http_proxy}" && -z "${current_https_proxy}" ]]; then
    echo "  warning: host proxy env is empty"
    warn_count=$((warn_count + 1))
  else
    ok_count=$((ok_count + 1))
  fi

  if [[ "${EXPECT_FULL_PROXY}" == "true" ]] && echo "${current_no_proxy}" | grep -Eiq '(^|,)[[:space:]]*(localhost|127\.0\.0\.1)([[:space:]]*,|$)'; then
    echo "  warning: NO_PROXY contains localhost/127.0.0.1, local gateway calls may bypass proxy"
    warn_count=$((warn_count + 1))
  fi

  print_section 2 "gateway connectivity from host"
  direct_code="$(curl -sS -m 8 -o /dev/null -w "%{http_code}" "${GATEWAY_URL_HOST}" || true)"
  echo "- direct ${GATEWAY_URL_HOST}"
  echo "  direct_http_code=${direct_code}"
  if is_good_http_code "${direct_code}"; then
    ok_count=$((ok_count + 1))
  else
    warn_count=$((warn_count + 1))
  fi

  if [[ -n "${LOCAL_PROXY_URL}" ]]; then
    proxy_code="$(curl -sS -m 8 -x "${LOCAL_PROXY_URL}" -o /dev/null -w "%{http_code}" "${GATEWAY_URL_HOST}" || true)"
    echo "- via proxy ${LOCAL_PROXY_URL}"
    echo "  proxy_http_code=${proxy_code}"
    if is_good_http_code "${proxy_code}"; then
      ok_count=$((ok_count + 1))
    else
      warn_count=$((warn_count + 1))
    fi
  fi

  print_section 3 "dify endpoint from host"
  dify_code="$(curl -sS -m 8 -o /dev/null -w "%{http_code}" "${DIFY_BASE_URL}" || true)"
  echo "- ${DIFY_BASE_URL}"
  echo "  http_code=${dify_code}"
  if is_good_http_code "${dify_code}" || [[ "${dify_code}" == "404" ]]; then
    ok_count=$((ok_count + 1))
  else
    warn_count=$((warn_count + 1))
  fi

  if [[ "${STRICT_EGRESS}" == "true" ]]; then
    print_section 4 "strict egress check (host mode)"
    direct_out_code="$(curl -sS -m 8 -o /dev/null -w "%{http_code}" "${STRICT_EGRESS_TEST_URL}" || true)"
    proxy_out_code="$(curl -sS -m 8 -x "${LOCAL_PROXY_URL}" -o /dev/null -w "%{http_code}" "${STRICT_EGRESS_TEST_URL}" || true)"
    echo "- target=${STRICT_EGRESS_TEST_URL}"
    echo "  direct_out_http_code=${direct_out_code}"
    echo "  proxy_out_http_code=${proxy_out_code}"
    if is_good_http_code "${direct_out_code}"; then
      echo "  warning: direct outbound is reachable, strict egress is NOT enforced"
      warn_count=$((warn_count + 1))
    else
      ok_count=$((ok_count + 1))
    fi
    if is_good_http_code "${proxy_out_code}"; then
      ok_count=$((ok_count + 1))
    else
      warn_count=$((warn_count + 1))
    fi
  fi
}

MODE="$(resolve_mode)"
print_section 0 "deploy mode: ${MODE}"

if [[ "${MODE}" == "docker" ]]; then
  run_docker_checks
else
  run_host_checks
fi

print_section 9 "summary"
echo "ok=${ok_count} warn=${warn_count}"
if [[ "${warn_count}" -gt 0 ]]; then
  echo "result=CHECK_NEEDED"
  exit 2
fi
echo "result=PASS"
