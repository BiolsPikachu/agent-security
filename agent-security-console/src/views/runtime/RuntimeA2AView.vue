<template>
  <div class="runtime-lab-view">
    <div class="grid-two">
      <GlowCard title="A2A 签名 /v1/a2a/sign">
        <JsonEditor v-model="a2aSignPayload" label="签名请求 JSON" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleA2ASign">生成签名</button>
        </div>
      </GlowCard>

      <GlowCard title="A2A 转发 /v1/a2a/messages">
        <JsonEditor v-model="a2aRelayPayload" label="转发请求 JSON" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleA2ARelay">发送消息</button>
          <button class="secondary-btn" type="button" @click="syncA2APayloadContext">同步上下文</button>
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
import { a2aRelay, a2aSign } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { workspace } from '../../state/workspace';

const lastResult = ref(null);
const a2aSignPayload = ref(buildA2ASignPayload());
const a2aRelayPayload = ref(buildA2ARelayPayload());

async function handleA2ASign() {
  const payload = parseOrError(a2aSignPayload.value, {}, 'A2A sign JSON 非法');
  if (!payload) {
    return;
  }
  const result = await a2aSign(payload);
  lastResult.value = result;

  if (result.ok) {
    const relay = parseOrError(a2aRelayPayload.value, {}, 'A2A relay JSON 非法');
    if (!relay) {
      return;
    }
    relay.traceId = relay.traceId || result.data?.traceId;
    relay.messageId = relay.messageId || result.data?.messageId;
    relay.nonce = relay.nonce || result.data?.nonce;
    relay.signature = result.data?.signature || relay.signature;
    relay.sentAt = relay.sentAt || result.data?.sentAt;
    relay.ttlMillis = relay.ttlMillis || result.data?.ttlMillis;
    a2aRelayPayload.value = prettyJson(relay);
  }
}

async function handleA2ARelay() {
  const payload = parseOrError(a2aRelayPayload.value, {}, 'A2A relay JSON 非法');
  if (!payload) {
    return;
  }
  payload.securityContext = {
    tenantId: workspace.tenantId,
    agentId: workspace.agentId,
    sessionId: workspace.sessionId,
    userId: workspace.userId,
    ...(payload.securityContext || {})
  };
  const result = await a2aRelay(payload);
  lastResult.value = result;
}

function syncA2APayloadContext() {
  const relay = parseOrError(a2aRelayPayload.value, {}, 'A2A relay JSON 非法');
  if (!relay) {
    return;
  }
  relay.securityContext = {
    tenantId: workspace.tenantId,
    agentId: workspace.agentId,
    sessionId: workspace.sessionId,
    userId: workspace.userId,
    ...(relay.securityContext || {})
  };
  a2aRelayPayload.value = prettyJson(relay);
}

function buildA2ASignPayload() {
  return prettyJson({
    fromAgentId: 'planner',
    toAgentId: 'executor',
    intent: 'execute_tool',
    payload: {
      task: 'query_user_data'
    },
    nonce: `nonce-${Date.now()}`
  });
}

function buildA2ARelayPayload() {
  return prettyJson({
    fromAgentId: 'planner',
    toAgentId: 'executor',
    intent: 'execute_tool',
    payload: {
      task: 'query_user_data'
    },
    securityContext: {
      tenantId: workspace.tenantId,
      agentId: workspace.agentId,
      sessionId: workspace.sessionId,
      userId: workspace.userId
    }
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
