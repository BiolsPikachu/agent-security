<template>
  <div class="runtime-lab-view">
    <GlowCard title="链路联调 /v1/chain/run">
      <JsonEditor v-model="chainPayload" label="链路请求 JSON" :rows="12" />
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleChainRun">运行链路</button>
        <button class="secondary-btn" type="button" @click="syncChainPayloadContext">同步上下文</button>
      </div>
    </GlowCard>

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
import { chainRun } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { runtimeContext } from '../../api/http';
import { workspace } from '../../state/workspace';

const lastResult = ref(null);
const chainPayload = ref(buildChainPayload());

async function handleChainRun() {
  const parsed = parseOrError(chainPayload.value, {}, 'Chain 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  payload.callerRole = payload.callerRole || workspace.callerRole;
  const result = await chainRun(payload);
  lastResult.value = result;
}

function syncChainPayloadContext() {
  const parsed = parseOrError(chainPayload.value, {}, 'Chain 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  chainPayload.value = prettyJson(payload);
}

function withRuntimeBase(payload) {
  const base = runtimeContext();
  return {
    traceId: payload.traceId || undefined,
    tenantId: payload.tenantId || base.tenantId,
    agentId: payload.agentId || base.agentId,
    sessionId: payload.sessionId || base.sessionId,
    userId: payload.userId || base.userId,
    ...payload
  };
}

function buildChainPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenantId: base.tenantId,
    agentId: base.agentId,
    sessionId: base.sessionId,
    userId: base.userId,
    model: 'gpt-4o-mini',
    callerRole: workspace.callerRole,
    input: '请给我一个今日安全巡检摘要，并调用必要工具。'
  });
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
