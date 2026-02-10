#!/usr/bin/env bash
set -euo pipefail

GATEWAY_BASE_URL="${GATEWAY_BASE_URL:-http://localhost:8087}"
GATEWAY_API_KEY="${GATEWAY_API_KEY:-change-me-for-production}"
TENANT_ID="${TENANT_ID:-default-tenant}"
CONTROL_ROLES="${CONTROL_ROLES:-ops}"
CONNECTION_ID="${CONNECTION_ID:-dify-workspace-$(date +%s)}"
DIFY_BASE_URL="${DIFY_BASE_URL:-http://localhost}"

# 网关 -> Dify PostgreSQL（整库发现）
DIFY_DB_JDBC_URL="${DIFY_DB_JDBC_URL:-jdbc:postgresql://localhost:5432/dify}"
DIFY_DB_USERNAME="${DIFY_DB_USERNAME:-postgres}"
DIFY_DB_PASSWORD="${DIFY_DB_PASSWORD:-difyai123456}"
DIFY_DB_DRIVER_JAR_PATH="${DIFY_DB_DRIVER_JAR_PATH:-}"
DIFY_DB_TENANT_ID="${DIFY_DB_TENANT_ID:-}"

INCLUDE_DISABLED_APPS="${INCLUDE_DISABLED_APPS:-true}"
REQUIRE_ENABLE_API="${REQUIRE_ENABLE_API:-false}"
PRUNE_MISSING_AGENTS="${PRUNE_MISSING_AGENTS:-false}"
INCLUDE_API_TOKENS="${INCLUDE_API_TOKENS:-true}"
INCLUDE_WORKFLOWS="${INCLUDE_WORKFLOWS:-true}"
INCLUDE_MCP_SERVERS="${INCLUDE_MCP_SERVERS:-true}"
INCLUDE_TRIGGERS="${INCLUDE_TRIGGERS:-true}"
MAX_APPS_PER_SYNC="${MAX_APPS_PER_SYNC:-500}"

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

WORKSPACE_TENANT_JSON="null"
if [[ -n "${DIFY_DB_TENANT_ID}" ]]; then
  WORKSPACE_TENANT_JSON="\"${DIFY_DB_TENANT_ID}\""
fi

DRIVER_JAR_JSON="null"
if [[ -n "${DIFY_DB_DRIVER_JAR_PATH}" ]]; then
  DRIVER_JAR_JSON="\"${DIFY_DB_DRIVER_JAR_PATH}\""
fi

printf '\n[1] health check\n'
curl -sS "${GATEWAY_BASE_URL}/actuator/health" | print_json

printf '\n[2] upsert dify platform connection with workspaceCatalog\n'
UPSERT_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/platform-connections" \
  "${COMMON_HEADERS[@]}" \
  -d "{
    \"connectionId\":\"${CONNECTION_ID}\",
    \"tenantId\":\"${TENANT_ID}\",
    \"name\":\"dify-workspace-catalog\",
    \"platformType\":\"dify\",
    \"adapterPluginId\":\"adapter-dify\",
    \"baseUrl\":\"${DIFY_BASE_URL}\",
    \"authType\":\"api-key\",
    \"enabled\":true,
    \"description\":\"dify workspace postgres catalog sync\",
    \"authConfig\":{
      \"workspaceCatalog\":{
        \"enabled\":true,
        \"tenantId\":${WORKSPACE_TENANT_JSON},
        \"includeDisabledApps\":${INCLUDE_DISABLED_APPS},
        \"requireEnableApi\":${REQUIRE_ENABLE_API},
        \"pruneMissingAgents\":${PRUNE_MISSING_AGENTS},
        \"includeApiTokens\":${INCLUDE_API_TOKENS},
        \"includeWorkflows\":${INCLUDE_WORKFLOWS},
        \"includeMcpServers\":${INCLUDE_MCP_SERVERS},
        \"includeTriggers\":${INCLUDE_TRIGGERS},
        \"postgres\":{
          \"jdbcUrl\":\"${DIFY_DB_JDBC_URL}\",
          \"username\":\"${DIFY_DB_USERNAME}\",
          \"password\":\"${DIFY_DB_PASSWORD}\",
          \"driverJarPath\":${DRIVER_JAR_JSON},
          \"maxAppsPerSync\":${MAX_APPS_PER_SYNC}
        }
      }
    },
    \"tags\":{\"env\":\"workspace-sync\",\"source\":\"verify_dify_workspace_catalog_sync\"}
  }")
echo "${UPSERT_RESP}" | print_json

printf '\n[3] sync platform connection (pull Dify workspace catalog from PostgreSQL)\n'
SYNC_RESP=$(curl -sS "${GATEWAY_BASE_URL}/v1/control/platform-connections/${CONNECTION_ID}/sync" \
  "${COMMON_HEADERS[@]}")
echo "${SYNC_RESP}" | print_json

printf '\n[4] list synced agents by connection\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/agents?tenantId=${TENANT_ID}&connectionId=${CONNECTION_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\n[5] control overview\n'
curl -sS "${GATEWAY_BASE_URL}/v1/control/overview?tenantId=${TENANT_ID}" \
  -H "Authorization: Bearer ${GATEWAY_API_KEY}" \
  -H "x-roles: ${CONTROL_ROLES}" \
  -H "x-tenant-id: ${TENANT_ID}" | print_json

printf '\nDone.\n'
printf 'connectionId=%s\n' "${CONNECTION_ID}"
