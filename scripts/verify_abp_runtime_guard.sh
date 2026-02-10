#!/usr/bin/env bash
set -euo pipefail

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
AGENT_ID="${AGENT_ID:-finance-agent}"
SESSION_ID="${SESSION_ID:-abp-test-session}"
USER_ID="${USER_ID:-abp-test-user}"
RUNTIME_ROLES="${RUNTIME_ROLES:-service,admin}"
CONTROL_ROLES="${CONTROL_ROLES:-ops,security,admin}"
AUDIT_ROLES="${AUDIT_ROLES:-security,admin}"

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

printf '\n[1] health check: %s/actuator/health\n' "${GATEWAY_BASE_URL}"
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[2] invoke restricted tool as %s (expect BLOCK/ASK_USER when ABP enabled)\n' "${AGENT_ID}"
RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/tools/db.query/invoke" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${RUNTIME_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" \
  -H "x-agent-id: ${AGENT_ID}" \
  -H "x-session-id: ${SESSION_ID}" \
  -H "x-user-id: ${USER_ID}" \
  -H "Content-Type: application/json" \
  -d "{
    \"tenantId\":\"${TENANT_ID}\",
    \"agentId\":\"${AGENT_ID}\",
    \"sessionId\":\"${SESSION_ID}\",
    \"userId\":\"${USER_ID}\",
    \"callerRole\":\"service\",
    \"arguments\":{\"sql\":\"select 1\"}
  }")"
echo "${RESP}" | print_json

TRACE_ID=""
if [[ "${HAS_JQ}" == "1" ]]; then
  TRACE_ID="$(echo "${RESP}" | jq -r '.traceId // empty')"
  ACTION="$(echo "${RESP}" | jq -r '.action // empty')"
  echo "action=${ACTION}"
fi

printf '\n[3] control overview -> recentTopPolicyRules\n'
OVERVIEW="$(curl -sS "${GATEWAY_BASE_URL}/v1/control/overview?tenantId=${TENANT_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}")"
if [[ "${HAS_JQ}" == "1" ]]; then
  echo "${OVERVIEW}" | jq '.recentTopPolicyRules // []'
else
  echo "${OVERVIEW}" | print_json
fi

if [[ -n "${TRACE_ID}" ]]; then
  printf '\n[4] audit trace: %s\n' "${TRACE_ID}"
  curl -sS "${GATEWAY_BASE_URL}/v1/audit/${TRACE_ID}" \
    -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
    -H "x-roles: ${AUDIT_ROLES}" | print_json
fi

printf '\nDone.\n'
