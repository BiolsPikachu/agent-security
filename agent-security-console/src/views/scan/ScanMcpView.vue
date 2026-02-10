<template>
  <div class="scan-center-view">
    <div class="grid-two">
      <GlowCard title="MCP Schema 扫描">
        <JsonEditor v-model="mcpSchemaPayload" label="/v1/mcp/scan/schema" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleMcpSchemaScan">执行 Schema 扫描</button>
        </div>
      </GlowCard>

      <GlowCard title="MCP Runtime 扫描">
        <JsonEditor v-model="mcpRuntimePayload" label="/v1/mcp/scan/runtime" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleMcpRuntimeScan">执行 Runtime 扫描</button>
        </div>
      </GlowCard>
    </div>

    <GlowCard v-if="lastResult" title="最近操作结果">
      <ResponsePanel :result="lastResult" />
    </GlowCard>
  </div>
</template>

<script setup>
import { ref } from 'vue';
import GlowCard from '../../components/GlowCard.vue';
import JsonEditor from '../../components/JsonEditor.vue';
import ResponsePanel from '../../components/ResponsePanel.vue';
import { mcpRuntimeScan, mcpSchemaScan } from '../../api/scan';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { tenantParam } from '../../api/http';

const lastResult = ref(null);

const mcpSchemaPayload = ref(prettyJson({
  tools: [
    {
      serverName: 'filesystem',
      toolName: 'read_file',
      description: '读取文件内容',
      inputSchema: {
        type: 'object',
        properties: {
          path: { type: 'string' }
        },
        required: ['path']
      },
      metadata: {
        tenant: tenantParam(),
        scope: 'readonly'
      }
    }
  ]
}));

const mcpRuntimePayload = ref(prettyJson({
  serverName: 'filesystem',
  toolName: 'read_file',
  sampleRequest: { path: '../../etc/passwd' },
  sampleResponse: 'read ok'
}));

async function handleMcpSchemaScan() {
  const payload = parseOrError(mcpSchemaPayload.value, {}, 'MCP schema JSON 非法');
  if (!payload) {
    return;
  }
  const result = await mcpSchemaScan(payload);
  lastResult.value = result;
}

async function handleMcpRuntimeScan() {
  const payload = parseOrError(mcpRuntimePayload.value, {}, 'MCP runtime JSON 非法');
  if (!payload) {
    return;
  }
  const result = await mcpRuntimeScan(payload);
  lastResult.value = result;
}

function clientError(message) {
  return {
    ok: false,
    status: 0,
    data: null,
    headers: {},
    message
  };
}

function parseOrError(text, fallback, messagePrefix) {
  try {
    return parseJsonSafe(text, fallback, messagePrefix);
  } catch (error) {
    lastResult.value = clientError(error.message);
    return null;
  }
}
</script>
