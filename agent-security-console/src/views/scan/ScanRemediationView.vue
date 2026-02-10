<template>
  <div class="scan-center-view">
    <GlowCard title="加固建议生成">
      <JsonEditor v-model="remediationPayload" label="/v1/platform/remediation/suggest" :rows="10" />
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleRemediationSuggest">生成建议</button>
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
import { remediationSuggest } from '../../api/scan';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const lastResult = ref(null);
const remediationPayload = ref(prettyJson({
  pluginId: 'remediation-baseline-hardening',
  reportId: ''
}));

async function handleRemediationSuggest() {
  const payload = parseOrError(remediationPayload.value, {}, '加固建议 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await remediationSuggest(payload);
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
