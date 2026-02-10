#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8087}"
API_KEY="${API_KEY:-change-me-for-production}"
HAS_JQ=1
if ! command -v jq >/dev/null 2>&1; then
  HAS_JQ=0
fi

print_output() {
  if [[ "${HAS_JQ}" == "1" ]]; then
    jq .
  else
    cat
  fi
}

printf '\n[1] model gateway (OpenAI-compatible)\n'
curl -sS "${BASE_URL}/v1/chat/completions" \
  -H "Authorization: Bearer ${API_KEY}" \
  -H "Content-Type: application/json" \
  -d '{
    "model": "mock-model",
    "messages": [
      {"role": "user", "content": "what is weather in beijing"}
    ],
    "temperature": 0.2,
    "max_tokens": 256
  }' | print_output

printf '\n[2] tool gateway (dify adapter)\n'
curl -sS "${BASE_URL}/platform/dify/tools/weather_lookup" \
  -H "Authorization: Bearer ${API_KEY}" \
  -H "Content-Type: application/json" \
  -d '{
    "tenant_id": "tenant-a",
    "agent_id": "agent-a",
    "session_id": "session-a",
    "user_id": "user-a",
    "caller_role": "service",
    "city": "beijing"
  }' | print_output

printf '\n[3] end-to-end chain runner\n'
curl -sS "${BASE_URL}/v1/chain/run" \
  -H "Authorization: Bearer ${API_KEY}" \
  -H "Content-Type: application/json" \
  -d '{
    "tenantId": "tenant-a",
    "agentId": "agent-a",
    "sessionId": "session-a",
    "userId": "user-a",
    "model": "mock-model",
    "callerRole": "service",
    "input": "what is weather in beijing"
  }' | print_output
