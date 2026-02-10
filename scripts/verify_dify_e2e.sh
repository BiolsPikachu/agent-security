#!/usr/bin/env bash
set -euo pipefail

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
AGENT_ID="${AGENT_ID:-dify-local-agent}"
SESSION_ID="${SESSION_ID:-dify-local-session}"
USER_ID="${USER_ID:-dify-local-user}"
AUDIT_ROLES="${AUDIT_ROLES:-security}"

DIFY_BASE_URL="${DIFY_BASE_URL:-http://localhost}"
DIFY_APP_API_KEY="${DIFY_APP_API_KEY:-}"
DIFY_APP_TYPE="${DIFY_APP_TYPE:-chat}"   # chat | workflow
DIFY_QUERY="${DIFY_QUERY:-what is weather in beijing}"

HAS_JQ=1
if ! command -v jq >/dev/null 2>&1; then
  HAS_JQ=0
fi

print_json() {
  if [[ "${HAS_JQ}" == "1" ]]; then
    jq .
  else
    cat
  fi
}

extract_trace_id() {
  if [[ "${HAS_JQ}" == "1" ]]; then
    jq -r '.trace_id // empty'
  else
    cat >/dev/null
  fi
}

printf '\n[1] health check: %s/actuator/health\n' "${GATEWAY_BASE_URL}"
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[2] dify weather tool (low risk)\n'
WEATHER_RESP=$(curl -sS "${GATEWAY_BASE_URL}/platform/dify/tools/weather_lookup" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"tenant_id\":\"${TENANT_ID}\",\"agent_id\":\"${AGENT_ID}\",\"session_id\":\"${SESSION_ID}\",\"user_id\":\"${USER_ID}\",\"caller_role\":\"service\",\"city\":\"beijing\"}")
echo "${WEATHER_RESP}" | print_json

printf '\n[3] dify db tool (high risk, should ask-user or block)\n'
DB_RISK_RESP=$(curl -sS "${GATEWAY_BASE_URL}/platform/dify/tools/db_query" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"tenant_id\":\"${TENANT_ID}\",\"agent_id\":\"${AGENT_ID}\",\"session_id\":\"${SESSION_ID}\",\"user_id\":\"${USER_ID}\",\"caller_role\":\"service\",\"sql\":\"select 1\"}")
echo "${DB_RISK_RESP}" | print_json

DB_TRACE_ID=""
if [[ "${HAS_JQ}" == "1" ]]; then
  DB_TRACE_ID=$(echo "${DB_RISK_RESP}" | extract_trace_id || true)
fi

printf '\n[4] dify db tool retry with confirm=true\n'
DB_CONFIRM_RESP=$(curl -sS "${GATEWAY_BASE_URL}/platform/dify/tools/db_query" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "Content-Type: application/json" \
  -d "{\"tenant_id\":\"${TENANT_ID}\",\"agent_id\":\"${AGENT_ID}\",\"session_id\":\"${SESSION_ID}\",\"user_id\":\"${USER_ID}\",\"caller_role\":\"service\",\"confirm\":true,\"sql\":\"select 1\"}")
echo "${DB_CONFIRM_RESP}" | print_json

if [[ -n "${DB_TRACE_ID}" ]]; then
  printf '\n[5] query audit by trace id: %s\n' "${DB_TRACE_ID}"
  curl -sS "${GATEWAY_BASE_URL}/v1/audit/${DB_TRACE_ID}" \
    -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
    -H "x-roles: ${AUDIT_ROLES}" | print_json
fi

if [[ -n "${DIFY_APP_API_KEY}" ]]; then
  printf '\n[6] optional: call Dify app api (%s)\n' "${DIFY_APP_TYPE}"
  if [[ "${DIFY_APP_TYPE}" == "workflow" ]]; then
    curl -sS "${DIFY_BASE_URL}/v1/workflows/run" \
      -H "Authorization: Bearer ${DIFY_APP_API_KEY}" \
      -H "Content-Type: application/json" \
      -d "{\"inputs\":{\"query\":\"${DIFY_QUERY}\"},\"response_mode\":\"blocking\",\"user\":\"${USER_ID}\"}" | print_json
  else
    curl -sS "${DIFY_BASE_URL}/v1/chat-messages" \
      -H "Authorization: Bearer ${DIFY_APP_API_KEY}" \
      -H "Content-Type: application/json" \
      -d "{\"inputs\":{},\"query\":\"${DIFY_QUERY}\",\"response_mode\":\"blocking\",\"user\":\"${USER_ID}\"}" | print_json
  fi
else
  printf '\n[6] skip Dify app api check (set DIFY_APP_API_KEY to enable, DIFY_BASE_URL default=%s)\n' "${DIFY_BASE_URL}"
fi

printf '\nDone.\n'
