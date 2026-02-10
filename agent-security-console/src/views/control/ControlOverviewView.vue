<template>
  <div class="control-overview-view">
    <GlowCard title="控制总览">
      <div class="form-grid">
        <label>
          <span>Tenant</span>
          <input v-model="tenantId" type="text" />
        </label>
      </div>
      <div class="form-actions">
        <button class="primary-btn" type="button" :disabled="loading" @click="refreshAll">
          {{ loading ? '刷新中...' : '刷新总览' }}
        </button>
      </div>
    </GlowCard>

    <div class="grid-three">
      <GlowCard title="平台连接">
        <p class="metric-value">{{ metric('platformConnectionCount') }}</p>
        <p class="metric-label">总连接数</p>
        <p class="mini-note">启用 {{ metric('platformConnectionEnabledCount') }}</p>
      </GlowCard>
      <GlowCard title="智能体资产">
        <p class="metric-value">{{ metric('agentCount') }}</p>
        <p class="metric-label">总智能体数</p>
        <p class="mini-note">启用 {{ metric('agentEnabledCount') }}</p>
      </GlowCard>
      <GlowCard title="MCP任务">
        <p class="metric-value">{{ metric('mcpTaskCount') }}</p>
        <p class="metric-label">总任务数</p>
        <p class="mini-note">启用 {{ metric('mcpTaskEnabledCount') }}</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="运行态风险">
        <div class="mini-grid">
          <div>
            <p class="metric-value">{{ metric('recentRunCount') }}</p>
            <p class="metric-label">最近运行</p>
          </div>
          <div>
            <p class="metric-value">{{ metric('recentRunMaxRisk') }}</p>
            <p class="metric-label">最高风险分</p>
          </div>
        </div>
        <p class="mini-note">阻断/失败 {{ metric('recentRunBlockedOrFailedCount') }}</p>
      </GlowCard>

      <GlowCard title="适配器能力">
        <div v-if="adapters.length" class="chip-list">
          <span v-for="item in adapters" :key="item.pluginId" class="chip">
            {{ item.displayName || item.pluginId }}
          </span>
        </div>
        <p v-else class="empty-note">暂无适配器信息</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="调用类型统计（最近窗口）">
        <div v-if="requestTypeItems.length" class="mini-grid">
          <div v-for="item in requestTypeItems" :key="item.key">
            <p class="metric-value metric-value--compact">{{ item.count }}</p>
            <p class="metric-label">{{ item.label }}</p>
          </div>
        </div>
        <p v-else class="empty-note">暂无调用统计</p>
        <p class="mini-note">
          审计事件 {{ metric('recentAuditEventCount') }}，Trace {{ metric('recentTraceCount') }}，窗口 {{ metric('recentAuditLimit') }}
        </p>
      </GlowCard>

      <GlowCard title="决策分布">
        <div v-if="decisionItems.length" class="chip-list">
          <span v-for="item in decisionItems" :key="item.key" class="chip">
            {{ item.key }}: {{ item.count }}
          </span>
        </div>
        <p v-else class="empty-note">暂无决策统计</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="事件类型分布">
        <div v-if="eventTypeItems.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>事件类型</th>
                <th>数量</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in eventTypeItems" :key="item.key">
                <td>{{ item.key }}</td>
                <td>{{ item.count }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无事件统计</p>
      </GlowCard>

      <GlowCard title="策略命中 Top 规则">
        <div v-if="policyRuleItems.length" class="chip-list">
          <span v-for="item in policyRuleItems" :key="item.value" class="chip">
            {{ item.value }}: {{ item.count }}
          </span>
        </div>
        <p v-else class="empty-note">暂无策略命中</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="最近 Trace 流程">
        <div v-if="traceFlows.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>Trace</th>
                <th>流程类型</th>
                <th>决策</th>
                <th>事件数</th>
                <th>结束时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in traceFlows" :key="item.traceId">
                <td>{{ shortTrace(item.traceId) }}</td>
                <td>{{ formatFlowTypes(item.flowTypes) }}</td>
                <td>{{ item.decision || '-' }}</td>
                <td>{{ item.eventCount || 0 }}</td>
                <td>{{ formatTime(item.finishedAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无 Trace 流程</p>
      </GlowCard>

      <GlowCard title="最近事件来源">
        <div v-if="sourceItems.length" class="chip-list">
          <span v-for="item in sourceItems" :key="item.key" class="chip">
            {{ item.key }}: {{ item.count }}
          </span>
        </div>
        <p v-else class="empty-note">暂无来源统计</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="最近平台连接">
        <div v-if="connections.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>名称</th>
                <th>类型</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in connections" :key="item.connectionId">
                <td>{{ item.name || item.connectionId }}</td>
                <td>{{ item.platformType }}</td>
                <td>
                  <span class="badge" :class="item.enabled ? 'badge--ok' : 'badge--warn'">
                    {{ item.enabled ? 'ENABLED' : 'DISABLED' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无平台连接</p>
      </GlowCard>

      <GlowCard title="最近智能体资产">
        <div v-if="agents.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>名称</th>
                <th>Runtime</th>
                <th>状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in agents" :key="item.agentId">
                <td>{{ item.agentName || item.agentId }}</td>
                <td>{{ item.runtimeType || '-' }}</td>
                <td>
                  <span class="badge" :class="item.enabled ? 'badge--ok' : 'badge--warn'">
                    {{ item.enabled ? 'ENABLED' : 'DISABLED' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无智能体资产</p>
      </GlowCard>
    </div>

    <GlowCard title="租户最近运行记录">
      <div v-if="recentRuns.length" class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>TaskId</th>
              <th>Status</th>
              <th>Decision</th>
              <th>Risk</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in recentRuns" :key="item.runId">
              <td>{{ item.taskId }}</td>
              <td>{{ item.status }}</td>
              <td>{{ item.decision }}</td>
              <td>{{ item.totalRiskScore }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-note">暂无运行记录</p>
    </GlowCard>

    <GlowCard v-if="lastResult" title="最近操作结果">
      <ResponsePanel :result="lastResult" />
    </GlowCard>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import GlowCard from '../../components/GlowCard.vue';
import ResponsePanel from '../../components/ResponsePanel.vue';
import {
  listAgents,
  listMcpTasks,
  listPlatformConnections,
  listRecentMcpRuns,
  overview
} from '../../api/control';
import { tenantParam } from '../../api/http';

const tenantId = ref(tenantParam());
const loading = ref(false);
const overviewData = ref({});
const adapters = ref([]);
const connections = ref([]);
const agents = ref([]);
const tasks = ref([]);
const recentRuns = ref([]);
const lastResult = ref(null);
const REQUEST_TYPE_LABELS = {
  model: '模型',
  tool: '工具',
  skill: '技能',
  a2a: 'A2A',
  'mcp-scan': 'MCP扫描',
  'kb-ingest': 'KB入库',
  'kb-quarantine': 'KB隔离'
};

const requestTypeItems = computed(() => normalizeCountItems(overviewData.value?.recentRequestTypeCounts, REQUEST_TYPE_LABELS, 10));
const decisionItems = computed(() => normalizeCountItems(overviewData.value?.recentDecisionCounts, {}, 10));
const eventTypeItems = computed(() => normalizeCountItems(overviewData.value?.recentEventTypeCounts, {}, 16));
const sourceItems = computed(() => normalizeCountItems(overviewData.value?.recentSourceCounts, {}, 10));
const policyRuleItems = computed(() => {
  const items = overviewData.value?.recentTopPolicyRules;
  if (!Array.isArray(items)) {
    return [];
  }
  return items
    .map((item) => ({
      value: item?.value || '-',
      count: Number.isFinite(Number(item?.count)) ? Number(item.count) : 0
    }))
    .filter((item) => item.value && item.count > 0)
    .slice(0, 10);
});
const traceFlows = computed(() => {
  const items = overviewData.value?.recentTraceFlows;
  return Array.isArray(items) ? items : [];
});

onMounted(() => {
  refreshAll();
});

async function refreshAll() {
  loading.value = true;
  await Promise.all([
    loadOverview(),
    loadConnections(),
    loadAgents(),
    loadTasks(),
    loadRecentRuns()
  ]);
  loading.value = false;
}

async function loadOverview() {
  const result = await overview(tenantId.value);
  if (result.ok) {
    overviewData.value = result.data || {};
    adapters.value = result.data?.adapters || [];
  }
  lastResult.value = result;
}

async function loadConnections() {
  const result = await listPlatformConnections(tenantId.value);
  if (result.ok) {
    connections.value = (result.data?.items || []).slice(0, 8);
  }
}

async function loadAgents() {
  const result = await listAgents({ tenantId: tenantId.value });
  if (result.ok) {
    agents.value = (result.data?.items || []).slice(0, 8);
  }
}

async function loadTasks() {
  const result = await listMcpTasks({ tenantId: tenantId.value });
  if (result.ok) {
    tasks.value = result.data?.items || [];
  }
}

async function loadRecentRuns() {
  const result = await listRecentMcpRuns({ tenantId: tenantId.value, limit: 20 });
  if (result.ok) {
    recentRuns.value = result.data?.items || [];
  }
}

function metric(key) {
  const value = overviewData.value?.[key];
  if (typeof value === 'number') {
    return value;
  }
  if (tasks.value.length && key === 'mcpTaskCount') {
    return tasks.value.length;
  }
  return 0;
}

function normalizeCountItems(raw, labels = {}, limit = 12) {
  if (!raw || typeof raw !== 'object') {
    return [];
  }
  return Object.entries(raw)
    .map(([key, value]) => ({
      key,
      label: labels[key] || key,
      count: Number.isFinite(Number(value)) ? Number(value) : 0
    }))
    .sort((left, right) => right.count - left.count || left.key.localeCompare(right.key))
    .slice(0, Math.max(1, limit));
}

function formatFlowTypes(flowTypes) {
  if (!Array.isArray(flowTypes) || !flowTypes.length) {
    return '-';
  }
  return flowTypes.join(' -> ');
}

function shortTrace(traceId) {
  if (!traceId || typeof traceId !== 'string') {
    return '-';
  }
  if (traceId.length <= 16) {
    return traceId;
  }
  return `${traceId.slice(0, 8)}...${traceId.slice(-6)}`;
}

function formatTime(value) {
  if (!value) {
    return '-';
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString();
}
</script>
