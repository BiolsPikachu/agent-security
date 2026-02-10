<template>
  <div class="response-panel">
    <div class="response-meta">
      <span class="status-pill" :class="result.ok ? 'status-pill--ok' : 'status-pill--bad'">
        {{ result.ok ? 'SUCCESS' : 'FAILED' }}
      </span>
      <span v-if="result.status">HTTP {{ result.status }}</span>
      <span v-if="traceId">trace: {{ traceId }}</span>
      <span v-if="result.message" class="error-message">{{ result.message }}</span>
    </div>
    <pre class="response-json">{{ payload }}</pre>
  </div>
</template>

<script setup>
import { computed } from 'vue';
import { prettyJson } from '../utils/json';

const props = defineProps({
  result: {
    type: Object,
    default: () => ({ ok: true, status: 0, data: null, headers: {}, message: '' })
  }
});

const traceId = computed(() => props.result?.headers?.['x-trace-id'] || props.result?.data?.traceId || props.result?.data?.trace_id || '');
const payload = computed(() => prettyJson(props.result?.data || {}));
</script>
