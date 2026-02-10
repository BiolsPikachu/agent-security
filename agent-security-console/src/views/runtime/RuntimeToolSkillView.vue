<template>
  <div class="runtime-lab-view">
    <div class="grid-two">
      <GlowCard title="Tool 调用 /v1/tools/{toolName}/invoke">
        <div class="form-grid">
          <label>
            <span>toolName</span>
            <input v-model="toolName" type="text" />
          </label>
        </div>
        <JsonEditor v-model="toolPayload" label="请求 JSON" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleToolInvoke">调用 Tool</button>
          <button class="secondary-btn" type="button" @click="syncToolPayloadContext">同步上下文</button>
        </div>
      </GlowCard>

      <GlowCard title="Skill 调用 /v1/skills/{skillId}/invoke">
        <div class="form-grid">
          <label>
            <span>skillId</span>
            <input v-model="skillId" type="text" />
          </label>
        </div>
        <JsonEditor v-model="skillPayload" label="请求 JSON" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleSkillInvoke">调用 Skill</button>
          <button class="secondary-btn" type="button" @click="syncSkillPayloadContext">同步上下文</button>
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
import { skillInvoke, toolInvoke } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { runtimeContext } from '../../api/http';
import { workspace } from '../../state/workspace';

const lastResult = ref(null);
const toolName = ref('weather.lookup');
const skillId = ref('db.report');
const toolPayload = ref(buildToolPayload());
const skillPayload = ref(buildSkillPayload());

async function handleToolInvoke() {
  if (!toolName.value) {
    lastResult.value = clientError('toolName 不能为空');
    return;
  }
  const parsed = parseOrError(toolPayload.value, {}, 'Tool 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  payload.callerRole = payload.callerRole || workspace.callerRole;
  const result = await toolInvoke(toolName.value, payload);
  lastResult.value = result;
}

async function handleSkillInvoke() {
  if (!skillId.value) {
    lastResult.value = clientError('skillId 不能为空');
    return;
  }
  const parsed = parseOrError(skillPayload.value, {}, 'Skill 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  payload.callerAgentId = payload.callerAgentId || workspace.agentId;
  payload.callerRole = payload.callerRole || workspace.callerRole;
  const result = await skillInvoke(skillId.value, payload);
  lastResult.value = result;
}

function syncToolPayloadContext() {
  const parsed = parseOrError(toolPayload.value, {}, 'Tool 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  toolPayload.value = prettyJson(payload);
}

function syncSkillPayloadContext() {
  const parsed = parseOrError(skillPayload.value, {}, 'Skill 请求 JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  payload.callerAgentId = payload.callerAgentId || workspace.agentId;
  skillPayload.value = prettyJson(payload);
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

function buildToolPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenantId: base.tenantId,
    agentId: base.agentId,
    sessionId: base.sessionId,
    userId: base.userId,
    callerRole: workspace.callerRole,
    confirmed: false,
    arguments: {
      city: 'Hangzhou'
    }
  });
}

function buildSkillPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenantId: base.tenantId,
    agentId: base.agentId,
    sessionId: base.sessionId,
    userId: base.userId,
    callerAgentId: base.agentId,
    callerRole: workspace.callerRole,
    confirmed: false,
    input: {
      question: '生成今日风险摘要'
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
