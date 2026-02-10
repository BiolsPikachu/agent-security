<template>
  <div class="governance-view">
    <GlowCard title="审计查询与回放">
      <div class="form-grid">
        <label>
          <span>TraceId</span>
          <input v-model="traceId" type="text" placeholder="输入 traceId" />
        </label>
      </div>
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleQueryTrace">查询 Trace</button>
        <button class="secondary-btn" type="button" @click="handleReplayTrace">回放 Trace</button>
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
import ResponsePanel from '../../components/ResponsePanel.vue';
import { queryAuditTrace, replayAuditTrace } from '../../api/governance';

const lastResult = ref(null);
const traceId = ref('');

async function handleQueryTrace() {
  const normalizedTraceId = traceId.value.trim();
  if (!normalizedTraceId) {
    lastResult.value = clientError('请先输入 traceId');
    return;
  }
  traceId.value = normalizedTraceId;
  const result = await queryAuditTrace(normalizedTraceId);
  lastResult.value = result;
}

async function handleReplayTrace() {
  const normalizedTraceId = traceId.value.trim();
  if (!normalizedTraceId) {
    lastResult.value = clientError('请先输入 traceId');
    return;
  }
  traceId.value = normalizedTraceId;
  const result = await replayAuditTrace(normalizedTraceId);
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
</script>
