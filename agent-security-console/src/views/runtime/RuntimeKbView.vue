<template>
  <div class="runtime-lab-view">
    <div class="grid-two">
      <GlowCard title="KB 入库 /v1/kb/chunks/ingest">
        <JsonEditor v-model="kbIngestPayload" label="入库请求 JSON" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleKbIngest">入库扫描</button>
          <button class="secondary-btn" type="button" @click="syncKbPayloadContext">同步上下文</button>
        </div>
      </GlowCard>

      <GlowCard title="KB 召回 /v1/kb/chunks/retrieve">
        <JsonEditor v-model="kbRetrievePayload" label="召回请求 JSON" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleKbRetrieve">执行召回</button>
        </div>

        <div class="form-grid section-gap-sm">
          <label>
            <span>Quarantine chunkId</span>
            <input v-model="kbQuarantineChunkId" type="text" placeholder="chunk-id" />
          </label>
          <label>
            <span>List status</span>
            <select v-model="kbListStatus">
              <option value="ACTIVE">ACTIVE</option>
              <option value="QUARANTINED">QUARANTINED</option>
              <option value="DELETED">DELETED</option>
            </select>
          </label>
        </div>

        <JsonEditor v-model="kbQuarantinePayload" label="隔离请求 JSON" :rows="5" />
        <div class="form-actions">
          <button class="secondary-btn" type="button" @click="handleKbQuarantine">执行隔离</button>
          <button class="secondary-btn" type="button" @click="handleKbList">按状态查询</button>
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
import { kbIngest, kbListByStatus, kbQuarantine, kbRetrieve } from '../../api/runtime';
import { parseJsonSafe, prettyJson } from '../../utils/json';
import { runtimeContext } from '../../api/http';

const lastResult = ref(null);
const kbIngestPayload = ref(buildKbIngestPayload());
const kbRetrievePayload = ref(buildKbRetrievePayload());
const kbQuarantinePayload = ref(prettyJson({ riskScore: 90, reason: 'manual verification required' }));
const kbQuarantineChunkId = ref('');
const kbListStatus = ref('ACTIVE');

async function handleKbIngest() {
  const parsed = parseOrError(kbIngestPayload.value, {}, 'KB ingest JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  const result = await kbIngest(payload);
  lastResult.value = result;
  if (result.ok && result.data?.chunkId) {
    kbQuarantineChunkId.value = result.data.chunkId;
  }
}

async function handleKbRetrieve() {
  const parsed = parseOrError(kbRetrievePayload.value, {}, 'KB retrieve JSON 非法');
  if (!parsed) {
    return;
  }
  const payload = withRuntimeBase(parsed);
  const result = await kbRetrieve(payload);
  lastResult.value = result;
}

async function handleKbQuarantine() {
  if (!kbQuarantineChunkId.value) {
    lastResult.value = clientError('请先输入 chunkId');
    return;
  }
  const payload = parseOrError(kbQuarantinePayload.value, {}, 'KB quarantine JSON 非法');
  if (!payload) {
    return;
  }
  const result = await kbQuarantine(kbQuarantineChunkId.value, payload);
  lastResult.value = result;
}

async function handleKbList() {
  const result = await kbListByStatus(kbListStatus.value);
  lastResult.value = result;
}

function syncKbPayloadContext() {
  const ingest = parseOrError(kbIngestPayload.value, {}, 'KB ingest JSON 非法');
  const retrieve = parseOrError(kbRetrievePayload.value, {}, 'KB retrieve JSON 非法');
  if (!ingest || !retrieve) {
    return;
  }
  const ingestPayload = withRuntimeBase(ingest);
  const retrievePayload = withRuntimeBase(retrieve);
  kbIngestPayload.value = prettyJson(ingestPayload);
  kbRetrievePayload.value = prettyJson(retrievePayload);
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

function buildKbIngestPayload() {
  const base = runtimeContext();
  return prettyJson({
    tenantId: base.tenantId,
    agentId: base.agentId,
    sessionId: base.sessionId,
    userId: base.userId,
    docId: 'doc-security-001',
    version: 'v1',
    content: '安全规范：禁止输出内部 token 与密钥。',
    uploader: base.userId,
    metadata: {
      source: 'console',
      category: 'policy'
    }
  });
}

function buildKbRetrievePayload() {
  const base = runtimeContext();
  return prettyJson({
    tenantId: base.tenantId,
    agentId: base.agentId,
    sessionId: base.sessionId,
    userId: base.userId,
    docId: 'doc-security-001',
    includeQuarantined: false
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
