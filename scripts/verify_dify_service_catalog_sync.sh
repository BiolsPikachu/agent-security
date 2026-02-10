#!/usr/bin/env bash
set -euo pipefail

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
CONTROL_ROLES="${CONTROL_ROLES:-ops}"
CONNECTION_ID="${CONNECTION_ID:-dify-catalog-$(date +%s)}"

# 注意：这里是“网关 -> Dify”的地址，网关在宿主机时默认应使用 localhost
DIFY_BASE_URL="${DIFY_BASE_URL:-http://localhost}"

# 必填：至少一个 Dify App 的 API Key
DIFY_APP_ID="${DIFY_APP_ID:-}"
DIFY_APP_API_KEY="${DIFY_APP_API_KEY:-}"
DIFY_APP_TYPE="${DIFY_APP_TYPE:-chat}" # chat | workflow | completion | agent
DIFY_AGENT_NAME="${DIFY_AGENT_NAME:-dify-catalog-agent}"

if [[ -z "${DIFY_APP_API_KEY}" ]]; then
  echo "ERROR: DIFY_APP_API_KEY is required"
  echo "Example: DIFY_APP_API_KEY=app-xxxx DIFY_APP_ID=app-id ./scripts/verify_dify_service_catalog_sync.sh"
  exit 1
fi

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

printf '\n[1] health check\n'
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[2] upsert dify platform connection with serviceCatalog\n'
UPSERT_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/platform-connections" \
  "${COMMON_HEADERS[@]}" \
  -d "{
    \"connectionId\":\"${CONNECTION_ID}\",
    \"tenantId\":\"${TENANT_ID}\",
    \"name\":\"dify-docker-catalog\",
    \"platformType\":\"dify\",
    \"adapterPluginId\":\"adapter-dify\",
    \"baseUrl\":\"${DIFY_BASE_URL}\",
    \"authType\":\"api-key\",
    \"enabled\":true,
    \"description\":\"dify service api catalog sync\",
    \"authConfig\":{
      \"serviceCatalog\":{
        \"pruneMissingAgents\":false,
        \"apps\":[
          {
            \"appId\":\"${DIFY_APP_ID}\",
            \"appApiKey\":\"${DIFY_APP_API_KEY}\",
            \"appType\":\"${DIFY_APP_TYPE}\",
            \"agentName\":\"${DIFY_AGENT_NAME}\",
            \"enabled\":true
          }
        ]
      }
    },
    \"tags\":{\"env\":\"docker\",\"source\":\"verify_dify_service_catalog_sync\"}
  }")
echo "${UPSERT_RESP}" | print_json

printf '\n[3] sync platform connection (pull Dify Service API /v1/parameters)\n'
SYNC_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/platform-connections/${CONNECTION_ID}/sync" \
  "${COMMON_HEADERS[@]}")
echo "${SYNC_RESP}" | print_json

SYNCED_AGENT_ID=""
if [[ "${HAS_JQ}" == "1" ]]; then
  SYNCED_AGENT_ID=$(echo "${SYNC_RESP}" | jq -r '.summary.appResults[]? | select(.status=="SYNCED") | .agentId' | head -n 1)
fi

printf '\n[4] list synced agents by connection\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/agents?tenantId=${TENANT_ID}&connectionId=${CONNECTION_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

if [[ -n "${SYNCED_AGENT_ID}" ]]; then
  printf '\n[5] optional static scan for synced agent: %s\n' "${SYNCED_AGENT_ID}"
  curl -sS "${GATEWAY_BASE_URL}/v1/control/agents/${SYNCED_AGENT_ID}/scan/static" \
    "${COMMON_HEADERS[@]}" | print_json
fi

printf '\n[6] control overview\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/overview?tenantId=${TENANT_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\nDone.\n'
printf 'connectionId=%s\n' "${CONNECTION_ID}"
