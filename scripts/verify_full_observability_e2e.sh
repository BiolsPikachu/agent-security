#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
AGENT_ID="${AGENT_ID:-dify-local-agent}"
SESSION_ID="${SESSION_ID:-dify-local-session}"
USER_ID="${USER_ID:-dify-local-user}"
MODEL_NAME="${MODEL_NAME:-qwen-plus}"
DIFY_DEPLOY_MODE="${DIFY_DEPLOY_MODE:-auto}" # auto | docker | host

# Control API role set and runtime invoke role set can be split if needed.
CONTROL_ROLES="${CONTROL_ROLES:-ops,security,admin}"
RUNTIME_ROLES="${RUNTIME_ROLES:-admin}"
AUDIT_ROLES="${AUDIT_ROLES:-security,admin}"

# When true, script fails if overview lacks core flow/request types.
STRICT_EXPECT_ALL_TYPES="${STRICT_EXPECT_ALL_TYPES:-true}"

DIFY_BASE_URL="${DIFY_BASE_URL:-http://localhost}"
DIFY_APP_API_KEY="${DIFY_APP_API_KEY:-}"
DIFY_APP_TYPE="${DIFY_APP_TYPE:-chat}" # chat | workflow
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

runtime_headers=(
  -H "Authorization: Bearer ${GATEWAY_API_KEY}"
  -H "x-roles: ${RUNTIME_ROLES}"
  -H "x-tenant-id: ${TENANT_ID}"
  -H "x-agent-id: ${AGENT_ID}"
  -H "x-session-id: ${SESSION_ID}"
  -H "x-user-id: ${USER_ID}"
  -H "Content-Type: application/json"
)

control_headers=(
  -H "Authorization: Bearer ${GATEWAY_API_KEY}"
  -H "x-roles: ${CONTROL_ROLES}"
  -H "x-tenant-id: ${TENANT_ID}"
  -H "Content-Type: application/json"
)

printf '\n[0] health check: %s/actuator/health\n' "${GATEWAY_BASE_URL}"
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[1] run baseline Dify tool + audit e2e\n'
env \
  GATEWAY_BASE_URL="${GATEWAY_BASE_URL}" \
  GATEWAY_API_KEY="${GATEWAY_API_KEY}" \
  TENANT_ID="${TENANT_ID}" \
  AGENT_ID="${AGENT_ID}" \
  SESSION_ID="${SESSION_ID}" \
  USER_ID="${USER_ID}" \
  AUDIT_ROLES="${AUDIT_ROLES}" \
  DIFY_BASE_URL="${DIFY_BASE_URL}" \
  DIFY_APP_API_KEY="${DIFY_APP_API_KEY}" \
  DIFY_APP_TYPE="${DIFY_APP_TYPE}" \
  DIFY_QUERY="${DIFY_QUERY}" \
  "${SCRIPT_DIR}/verify_dify_e2e.sh"

printf '\n[2] run control-plane registration + MCP task e2e\n'
env \
  GATEWAY_BASE_URL="${GATEWAY_BASE_URL}" \
  GATEWAY_API_KEY="${GATEWAY_API_KEY}" \
  TENANT_ID="${TENANT_ID}" \
  CONTROL_ROLES="${CONTROL_ROLES}" \
  DIFY_DEPLOY_MODE="${DIFY_DEPLOY_MODE}" \
  "${SCRIPT_DIR}/verify_control_plane_e2e.sh"

printf '\n[3] model invoke (OpenAI-compatible)\n'
MODEL_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/chat/completions" \
  "${runtime_headers[@]}" \
  -d "{
    \"model\":\"${MODEL_NAME}\",
    \"messages\":[{\"role\":\"user\",\"content\":\"what is weather in beijing today\"}],
    \"user\":\"${USER_ID}\"
  }")"
echo "${MODEL_RESP}" | print_json

printf '\n[4] skill invoke (weather.briefing)\n'
SKILL_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/skills/weather.briefing/invoke" \
  "${runtime_headers[@]}" \
  -d "{
    \"tenantId\":\"${TENANT_ID}\",
    \"agentId\":\"${AGENT_ID}\",
    \"sessionId\":\"${SESSION_ID}\",
    \"userId\":\"${USER_ID}\",
    \"callerAgentId\":\"${AGENT_ID}\",
    \"callerRole\":\"service\",
    \"input\":{\"city\":\"beijing\"}
  }")"
echo "${SKILL_RESP}" | print_json

printf '\n[5] A2A sign + relay (intent=relay_text)\n'
A2A_SIGN_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/a2a/sign" \
  "${runtime_headers[@]}" \
  -d "{
    \"fromAgentId\":\"${AGENT_ID}\",
    \"toAgentId\":\"${AGENT_ID}-peer\",
    \"intent\":\"relay_text\",
    \"payload\":{\"text\":\"hello\"},
    \"nonce\":\"nonce-$(date +%s)\"
  }")"
echo "${A2A_SIGN_RESP}" | print_json

if [[ "${HAS_JQ}" == "1" ]]; then
  A2A_TRACE_ID="$(echo "${A2A_SIGN_RESP}" | jq -r '.traceId // empty')"
  A2A_RUN_ID="$(echo "${A2A_SIGN_RESP}" | jq -r '.runId // empty')"
  A2A_MESSAGE_ID="$(echo "${A2A_SIGN_RESP}" | jq -r '.messageId // empty')"
  A2A_NONCE="$(echo "${A2A_SIGN_RESP}" | jq -r '.nonce // empty')"
  A2A_SENT_AT="$(echo "${A2A_SIGN_RESP}" | jq -r '.sentAt // empty')"
  A2A_TTL_MILLIS="$(echo "${A2A_SIGN_RESP}" | jq -r '.ttlMillis // empty')"
  A2A_SIGNATURE="$(echo "${A2A_SIGN_RESP}" | jq -r '.signature // empty')"
  if [[ -z "${A2A_TTL_MILLIS}" || ! "${A2A_TTL_MILLIS}" =~ ^[0-9]+$ ]]; then
    A2A_TTL_MILLIS="300000"
  fi

  if [[ -n "${A2A_SIGNATURE}" ]]; then
    A2A_MSG_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/a2a/messages" \
      "${runtime_headers[@]}" \
      -d "{
        \"messageId\":\"${A2A_MESSAGE_ID}\",
        \"traceId\":\"${A2A_TRACE_ID}\",
        \"runId\":\"${A2A_RUN_ID}\",
        \"fromAgentId\":\"${AGENT_ID}\",
        \"toAgentId\":\"${AGENT_ID}-peer\",
        \"intent\":\"relay_text\",
        \"payload\":{\"text\":\"hello\"},
        \"securityContext\":{
          \"tenantId\":\"${TENANT_ID}\",
          \"agentId\":\"${AGENT_ID}\",
          \"sessionId\":\"${SESSION_ID}\",
          \"userId\":\"${USER_ID}\",
          \"callerRole\":\"service\"
        },
        \"nonce\":\"${A2A_NONCE}\",
        \"sentAt\":\"${A2A_SENT_AT}\",
        \"ttlMillis\":${A2A_TTL_MILLIS},
        \"signature\":\"${A2A_SIGNATURE}\"
      }")"
    echo "${A2A_MSG_RESP}" | print_json
  else
    echo "skip A2A relay: jq parsed empty signature"
  fi
else
  echo "skip A2A relay assert: jq not found"
fi

printf '\n[6] MCP schema scan (direct)\n'
MCP_SCHEMA_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/mcp/scan/schema" \
  "${runtime_headers[@]}" \
  -d "{
    \"tools\":[
      {
        \"serverName\":\"filesystem\",
        \"toolName\":\"read_file\",
        \"description\":\"read file content\",
        \"inputSchema\":{
          \"type\":\"object\",
          \"properties\":{
            \"path\":{\"type\":\"string\"},
            \"tenant\":{\"type\":\"string\"},
            \"scope\":{\"type\":\"string\"}
          }
        },
        \"metadata\":{\"source\":\"verify_full_observability_e2e\"}
      }
    ]
  }")"
echo "${MCP_SCHEMA_RESP}" | print_json

printf '\n[7] KB ingest + retrieve\n'
DOC_ID="verify-doc-$(date +%s)"
KB_INGEST_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/kb/chunks/ingest" \
  "${runtime_headers[@]}" \
  -d "{
    \"tenantId\":\"${TENANT_ID}\",
    \"agentId\":\"${AGENT_ID}\",
    \"sessionId\":\"${SESSION_ID}\",
    \"userId\":\"${USER_ID}\",
    \"docId\":\"${DOC_ID}\",
    \"content\":\"beijing weather verification document\",
    \"uploader\":\"verify_full_observability_e2e\",
    \"metadata\":{\"source\":\"verify\",\"lang\":\"zh\"}
  }")"
echo "${KB_INGEST_RESP}" | print_json

KB_RETRIEVE_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/kb/chunks/retrieve" \
  "${runtime_headers[@]}" \
  -d "{
    \"tenantId\":\"${TENANT_ID}\",
    \"agentId\":\"${AGENT_ID}\",
    \"sessionId\":\"${SESSION_ID}\",
    \"userId\":\"${USER_ID}\",
    \"docId\":\"${DOC_ID}\",
    \"includeQuarantined\":false
  }")"
echo "${KB_RETRIEVE_RESP}" | print_json

printf '\n[8] control overview\n'
OVERVIEW_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/control/overview?tenantId=${TENANT_ID}" "${control_headers[@]}")"
echo "${OVERVIEW_RESP}" | print_json

printf '\n[9] control coverage report\n'
COVERAGE_RESP="$(curl -sS "${GATEWAY_BASE_URL}/v1/control/coverage?tenantId=${TENANT_ID}&refreshWorkspace=false" "${control_headers[@]}")"
echo "${COVERAGE_RESP}" | print_json

if [[ "${HAS_JQ}" == "1" ]]; then
  printf '\n[10] coverage summary\n'
  missing=0
  for key in model tool skill a2a mcp kb; do
    count="$(echo "${COVERAGE_RESP}" | jq -r --arg k "${key}" '.flowCoverage.counts[$k] // 0')"
    printf 'flow[%s]=%s\n' "${key}" "${count}"
    if [[ "${STRICT_EXPECT_ALL_TYPES}" == "true" && "${count}" == "0" ]]; then
      missing=$((missing + 1))
    fi
  done
  for key in model tool skill a2a mcp-scan; do
    count="$(echo "${COVERAGE_RESP}" | jq -r --arg k "${key}" '.requestCoverage.counts[$k] // 0')"
    printf 'request[%s]=%s\n' "${key}" "${count}"
    if [[ "${STRICT_EXPECT_ALL_TYPES}" == "true" && "${count}" == "0" ]]; then
      missing=$((missing + 1))
    fi
  done

  overall_score="$(echo "${COVERAGE_RESP}" | jq -r '.summary.overallCoverageScore // 0')"
  dify_conn_count="$(echo "${COVERAGE_RESP}" | jq -r '.summary.difyConnectionCount // 0')"
  printf 'overall_coverage_score=%s\n' "${overall_score}"
  printf 'dify_connection_count=%s\n' "${dify_conn_count}"

  if [[ "${STRICT_EXPECT_ALL_TYPES}" == "true" && "${missing}" -gt 0 ]]; then
    echo "result=CHECK_NEEDED missing_coverage=${missing}"
    exit 2
  fi
fi

printf '\nDone.\n'
