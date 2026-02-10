#!/usr/bin/env bash
set -euo pipefail

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
CONTROL_ROLES="${CONTROL_ROLES:-ops}"
DIFY_DEPLOY_MODE="${DIFY_DEPLOY_MODE:-auto}" # auto | docker | host
EXTERNAL_AGENT_ID="${EXTERNAL_AGENT_ID:-dify-chatflow-demo}"

resolve_connection_base_url() {
  if [[ -n "${CONNECTION_BASE_URL:-}" ]]; then
    echo "${CONNECTION_BASE_URL}"
    return
  fi

  local mode
  mode="$(echo "${DIFY_DEPLOY_MODE}" | tr '[:upper:]' '[:lower:]')"
  if [[ "${mode}" == "docker" ]]; then
    echo "http://host.docker.internal"
    return
  fi
  if [[ "${mode}" == "host" ]]; then
    echo "http://localhost"
    return
  fi

  if command -v docker >/dev/null 2>&1 && docker ps --format '{{.Names}}' | grep -qx 'docker-api-1'; then
    echo "http://host.docker.internal"
  else
    echo "http://localhost"
  fi
}

CONNECTION_BASE_URL="$(resolve_connection_base_url)"

TS="$(date +%s)"
CONNECTION_ID="${CONNECTION_ID:-dify-local-${TS}}"
AGENT_ID="${AGENT_ID:-dify-agent-${TS}}"
TASK_ID="${TASK_ID:-dify-mcp-full-${TS}}"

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

COMMON_HEADERS=(
  -H "Authorization: Bearer ${GATEWAY_API_KEY}"
  -H "x-roles: ${CONTROL_ROLES}"
  -H "x-tenant-id: ${TENANT_ID}"
  -H "Content-Type: application/json"
)

printf '\n[1] health check: %s/actuator/health\n' "${GATEWAY_BASE_URL}"
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[1.1] deploy mode=%s, connection base url=%s\n' "${DIFY_DEPLOY_MODE}" "${CONNECTION_BASE_URL}"

printf '\n[2] upsert platform connection: %s\n' "${CONNECTION_ID}"
CONNECTION_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/platform-connections" \
  "${COMMON_HEADERS[@]}" \
  -d "{
    \"connectionId\":\"${CONNECTION_ID}\",
    \"tenantId\":\"${TENANT_ID}\",
    \"name\":\"dify-local\",
    \"platformType\":\"dify\",
    \"adapterPluginId\":\"adapter-dify\",
    \"baseUrl\":\"${CONNECTION_BASE_URL}\",
    \"authType\":\"api-key\",
    \"enabled\":true,
    \"description\":\"local dify connection for full-proxy verification\"
  }")
echo "${CONNECTION_RESP}" | print_json

printf '\n[3] upsert agent registration: %s\n' "${AGENT_ID}"
AGENT_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/agents" \
  "${COMMON_HEADERS[@]}" \
  -d "{
    \"agentId\":\"${AGENT_ID}\",
    \"tenantId\":\"${TENANT_ID}\",
    \"connectionId\":\"${CONNECTION_ID}\",
    \"externalAgentId\":\"${EXTERNAL_AGENT_ID}\",
    \"agentName\":\"dify-chatflow\",
    \"runtimeType\":\"dify-chatflow\",
    \"enabled\":true,
    \"metadata\":{
      \"source\":\"manual\",
      \"runtime\":\"dify\",
      \"notes\":\"registered by verify_control_plane_e2e.sh\",
      \"mcpTools\":[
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
          \"metadata\":{\"source\":\"verify_control_plane_e2e\"}
        }
      ],
      \"mcpRuntimeProbes\":[
        {
          \"serverName\":\"filesystem\",
          \"toolName\":\"read_file\",
          \"sampleRequest\":{
            \"path\":\"/tmp/demo.txt\",
            \"tenant\":\"${TENANT_ID}\",
            \"scope\":\"readonly\"
          },
          \"sampleResponse\":\"ok\"
        }
      ]
    }
  }")
echo "${AGENT_RESP}" | print_json

printf '\n[4] create mcp task: %s\n' "${TASK_ID}"
TASK_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/mcp/tasks" \
  "${COMMON_HEADERS[@]}" \
  -d "{
    \"taskId\":\"${TASK_ID}\",
    \"tenantId\":\"${TENANT_ID}\",
    \"name\":\"dify-mcp-full\",
    \"connectionId\":\"${CONNECTION_ID}\",
    \"agentId\":\"${AGENT_ID}\",
    \"mode\":\"FULL\",
    \"enabled\":true,
    \"intervalSeconds\":300,
    \"riskThreshold\":70,
    \"autoRemediation\":false,
    \"description\":\"full mcp scan task for local dify verification\"
  }")
echo "${TASK_RESP}" | print_json

printf '\n[5] run mcp task now\n'
RUN_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/mcp/tasks/${TASK_ID}/run" \
  "${COMMON_HEADERS[@]}" \
  -d '{"triggeredBy":"verify_control_plane_e2e.sh"}')
echo "${RUN_RESP}" | print_json

printf '\n[6] list task runs\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/mcp/tasks/${TASK_ID}/runs?limit=5" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\n[7] list tenant recent runs\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/mcp/runs?tenantId=${TENANT_ID}&limit=5" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\n[8] control overview\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/overview?tenantId=${TENANT_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\nDone.\n'
printf 'connectionId=%s\nagentId=%s\ntaskId=%s\n' "${CONNECTION_ID}" "${AGENT_ID}" "${TASK_ID}"
