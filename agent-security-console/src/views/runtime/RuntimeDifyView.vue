<template>
  <div class="runtime-lab-view">
    <div class="grid-two">
      <GlowCard title="Dify Tool 兼容调用 /integration/dify/tools/{toolName}">
        <div class="form-grid">
          <label>
            <span>Dify toolName</span>
            <input v-model="difyToolName" type="text" />
          </label>
        </div>
        <JsonEditor v-model="difyToolPayload" label="Dify Tool 请求 JSON" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleDifyToolInvoke">调用 Dify Tool</button>
        </div>
      </GlowCard>

      <GlowCard title="Dify Skill 兼容调用 /integration/dify/skills/{skillId}/invoke">
        <div class="form-grid">
          <label>
            <span>Dify skillId</span>
            <input v-model="difySkillId" type="text" />
          </label>
        </div>
        <JsonEditor v-model="difySkillPayload" label="Dify Skill 请求 JSON" :rows="14" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleDifySkillInvoke">调用 Dify Skill</button>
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
import { difySkillInvoke, difyToolInvoke } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { runtimeContext } from '../../api/http';
import { workspace } from '../../state/workspace';

const lastResult = ref(null);
const difyToolName = ref('weather_lookup');
const difySkillId = ref('db-report');
const difyToolPayload = ref(buildDifyToolPayload());
const difySkillPayload = ref(buildDifySkillPayload());

async function handleDifyToolInvoke() {
  if (!difyToolName.value) {
    lastResult.value = clientError('dify toolName 不能为空');
    return;
  }
  const payload = parseOrError(difyToolPayload.value, {}, 'Dify tool JSON 非法');
  if (!payload) {
    return;
  }
  const context = runtimeContext();
  payload.tenant_id = payload.tenant_id || context.tenantId;
  payload.agent_id = payload.agent_id || context.agentId;
  payload.session_id = payload.session_id || context.sessionId;
  payload.user_id = payload.user_id || context.userId;
  payload.caller_role = payload.caller_role || workspace.callerRole;
  const result = await difyToolInvoke(difyToolName.value, payload);
  lastResult.value = result;
}

async function handleDifySkillInvoke() {
  if (!difySkillId.value) {
    lastResult.value = clientError('dify skillId 不能为空');
    return;
  }
  const payload = parseOrError(difySkillPayload.value, {}, 'Dify skill JSON 非法');
  if (!payload) {
    return;
  }
  const context = runtimeContext();
  payload.tenant_id = payload.tenant_id || context.tenantId;
  payload.agent_id = payload.agent_id || context.agentId;
  payload.session_id = payload.session_id || context.sessionId;
  payload.user_id = payload.user_id || context.userId;
  payload.caller_role = payload.caller_role || workspace.callerRole;
  payload.caller_agent_id = payload.caller_agent_id || context.agentId;
  const result = await difySkillInvoke(difySkillId.value, payload);
  lastResult.value = result;
}

function buildDifyToolPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenant_id: base.tenantId,
    agent_id: base.agentId,
    session_id: base.sessionId,
    user_id: base.userId,
    caller_role: workspace.callerRole,
    city: 'Hangzhou'
  });
}

function buildDifySkillPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenant_id: base.tenantId,
    agent_id: base.agentId,
    session_id: base.sessionId,
    user_id: base.userId,
    caller_role: workspace.callerRole,
    caller_agent_id: base.agentId,
    input: {
      question: '生成风险日报'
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
