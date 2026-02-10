<template>
  <div class="control-platforms-view">
    <GlowCard title="平台连接管理">
      <div class="form-grid">
        <label>
          <span>Tenant</span>
          <input v-model="platformTenant" type="text" />
        </label>
      </div>
      <JsonEditor v-model="platformPayload" label="平台连接 JSON" :rows="14" />
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleUpsertPlatform">保存连接</button>
        <button class="secondary-btn" type="button" @click="loadConnections">刷新连接</button>
      </div>

      <div v-if="connections.length" class="table-wrap table-wrap--spaced">
        <table class="table">
          <thead>
            <tr>
              <th>ID</th>
              <th>类型</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in connections" :key="item.connectionId">
              <td>{{ item.connectionId }}</td>
              <td>{{ item.platformType }}</td>
              <td>
                <span class="badge" :class="item.enabled ? 'badge--ok' : 'badge--warn'">
                  {{ item.enabled ? 'ENABLED' : 'DISABLED' }}
                </span>
              </td>
              <td>
                <div class="inline-actions">
                  <button class="inline-btn" type="button" @click="fillPlatformPayload(item)">填充</button>
                  <button class="inline-btn" type="button" @click="handleSyncConnection(item.connectionId)">同步</button>
                  <button class="inline-btn" type="button" @click="handleDeleteConnection(item.connectionId)">删除</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-note">暂无连接</p>
    </GlowCard>

    <GlowCard v-if="lastResult" title="最近操作结果">
      <ResponsePanel :result="lastResult" />
    </GlowCard>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue';
import GlowCard from '../../components/GlowCard.vue';
import JsonEditor from '../../components/JsonEditor.vue';
import ResponsePanel from '../../components/ResponsePanel.vue';
import {
  deletePlatformConnection,
  listPlatformConnections,
  syncPlatformConnection,
  upsertPlatformConnection
} from '../../api/control';
import { tenantParam } from '../../api/http';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const platformTenant = ref(tenantParam());
const connections = ref([]);
const lastResult = ref(null);

const platformPayload = ref(prettyJson({
  tenantId: tenantParam(),
  name: 'dify-local',
  platformType: 'dify',
  adapterPluginId: 'adapter-dify',
  baseUrl: 'http://localhost',
  authType: 'api-key',
  defaultHeaders: {},
  authConfig: {
    workspaceCatalog: {
      enabled: false,
      tenantId: '',
      includeDisabledApps: true,
      requireEnableApi: false,
      pruneMissingAgents: false,
      postgres: {
        jdbcUrl: 'jdbc:postgresql://localhost:5432/dify',
        username: 'postgres',
        password: 'replace-with-dify-postgres-password'
      }
    },
    serviceCatalog: {
      pruneMissingAgents: false,
      apps: [
        {
          appId: 'replace-with-dify-app-id',
          appApiKey: 'replace-with-dify-app-api-key',
          appType: 'chat',
          agentName: 'dify-chat-agent',
          runtimeType: 'dify-chat',
          enabled: true
        }
      ]
    }
  },
  enabled: true,
  description: '本地 Dify 接入',
  tags: {
    env: 'local'
  }
}));

onMounted(() => {
  loadConnections();
});

async function loadConnections() {
  const result = await listPlatformConnections(platformTenant.value);
  if (result.ok) {
    connections.value = result.data?.items || [];
  }
  lastResult.value = result;
}

async function handleUpsertPlatform() {
  const payload = parseOrError(platformPayload.value, {}, '平台连接 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await upsertPlatformConnection(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadConnections();
  }
}

async function handleSyncConnection(connectionId) {
  const result = await syncPlatformConnection(connectionId);
  lastResult.value = result;
  if (result.ok) {
    await loadConnections();
  }
}

async function handleDeleteConnection(connectionId) {
  const result = await deletePlatformConnection(connectionId);
  lastResult.value = result;
  if (result.ok) {
    await loadConnections();
  }
}

function fillPlatformPayload(item) {
  platformPayload.value = prettyJson(item);
}

function parseOrError(text, fallback, messagePrefix) {
  try {
    return parseJsonSafe(text, fallback, messagePrefix);
  } catch (error) {
    lastResult.value = {
      ok: false,
      status: 0,
      data: null,
      headers: {},
      message: error.message
    };
    return null;
  }
}
</script>
