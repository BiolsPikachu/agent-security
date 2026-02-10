<template>
  <div class="runtime-lab-view">
    <GlowCard title="OpenAI 兼容模型调用 /v1/chat/completions">
      <JsonEditor v-model="openAiPayload" label="请求 JSON" :rows="16" />
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleOpenAiCall">发送请求</button>
        <button class="secondary-btn" type="button" @click="resetOpenAiPayload">重置示例</button>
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
import { openAiChatCompletions } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { workspace } from '../../state/workspace';

const lastResult = ref(null);
const openAiPayload = ref(buildOpenAiPayload());

async function handleOpenAiCall() {
  const payload = parseOrError(openAiPayload.value, {}, 'OpenAI 请求 JSON 非法');
  if (!payload) {
    return;
  }
  payload.user = payload.user || workspace.userId;
  const result = await openAiChatCompletions(payload);
  lastResult.value = result;
}

function resetOpenAiPayload() {
  openAiPayload.value = buildOpenAiPayload();
}

function buildOpenAiPayload() {
  return prettyJson({
    model: 'gpt-4o-mini',
    messages: [
      {
        role: 'user',
        content: '请介绍一下你当前能做的安全防护能力。'
      }
    ],
    temperature: 0.2,
    max_tokens: 512,
    user: workspace.userId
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
