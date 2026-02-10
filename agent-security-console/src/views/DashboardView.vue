<template>
  <div class="dashboard-view">
    <div class="form-actions">
      <button class="primary-btn" type="button" :disabled="loading" @click="refreshAll">
        {{ loading ? '刷新中...' : '刷新总览' }}
      </button>
      <button class="secondary-btn" type="button" :disabled="runningScan" @click="runQuickScan">
        {{ runningScan ? '扫描中...' : '快速触发离线扫描' }}
      </button>
    </div>

    <div class="grid-three">
      <GlowCard title="平台接入" variant="highlight">
        <p class="metric-value">{{ overview.platformConnectionCount || 0 }}</p>
        <p class="metric-label">连接总数</p>
        <p class="mini-note">启用 {{ overview.platformConnectionEnabledCount || 0 }}</p>
      </GlowCard>

      <GlowCard title="智能体资产" variant="highlight">
        <p class="metric-value">{{ overview.agentCount || 0 }}</p>
        <p class="metric-label">智能体总数</p>
        <p class="mini-note">启用 {{ overview.agentEnabledCount || 0 }}</p>
      </GlowCard>

      <GlowCard title="MCP 任务态势" variant="highlight">
        <p class="metric-value">{{ overview.mcpTaskCount || 0 }}</p>
        <p class="metric-label">任务总数</p>
        <p class="mini-note">最近最高风险 {{ overview.recentRunMaxRisk || 0 }}</p>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="最近扫描报告">
        <div v-if="reportItems.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>Report</th>
                <th>Status</th>
                <th>Risk</th>
                <th>Target</th>
                <th>时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="report in reportItems" :key="report.reportId">
                <td>{{ report.reportId }}</td>
                <td>
                  <span class="badge" :class="statusBadge(report.status)">{{ report.status || '-' }}</span>
                </td>
                <td>{{ report.totalRiskScore }}</td>
                <td>{{ report.summary?.platformType || report.metadata?.scanMode || '-' }}</td>
                <td>{{ formatTime(report.finishedAt || report.startedAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无扫描报告</p>
      </GlowCard>

      <GlowCard title="插件与适配器">
        <div class="chip-list">
          <span v-for="plugin in plugins" :key="plugin.pluginId" class="chip">{{ plugin.pluginId }}</span>
        </div>
        <p class="mini-note">适配器数量：{{ adapters.length }}</p>
        <div v-if="adapters.length" class="table-wrap table-wrap--spaced">
          <table class="table">
            <thead>
              <tr>
                <th>插件</th>
                <th>平台</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="adapter in adapters" :key="adapter.pluginId">
                <td>{{ adapter.pluginId }}</td>
                <td>{{ (adapter.supportedPlatforms || []).join(', ') || '-' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </GlowCard>
    </div>

    <div class="grid-two">
      <GlowCard title="A2A 图谱快照">
        <div class="mini-grid">
          <div>
            <p class="metric-value metric-value--compact">{{ graph.nodes?.length || 0 }}</p>
            <p class="metric-label">节点数</p>
          </div>
          <div>
            <p class="metric-value metric-value--compact">{{ graph.edges?.length || 0 }}</p>
            <p class="metric-label">边数</p>
          </div>
        </div>
        <p class="mini-note">图 ID: {{ graph.graphId || '-' }}</p>
        <p class="mini-note">更新时间: {{ formatTime(graph.generatedAt) }}</p>
      </GlowCard>

      <GlowCard title="高风险统计">
        <div class="mini-grid">
          <div>
            <p class="metric-value metric-value--compact">{{ overview.recentRunBlockedOrFailedCount || 0 }}</p>
            <p class="metric-label">阻断/失败</p>
          </div>
          <div>
            <p class="metric-value metric-value--compact">{{ overview.recentRunCount || 0 }}</p>
            <p class="metric-label">近期执行</p>
          </div>
        </div>
        <p class="mini-note">租户：{{ overview.tenantId || '-' }}</p>
      </GlowCard>
    </div>

    <GlowCard v-if="lastAction" title="最近操作结果">
      <ResponsePanel :result="lastAction" />
    </GlowCard>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue';
import GlowCard from '../components/GlowCard.vue';
import ResponsePanel from '../components/ResponsePanel.vue';
import { overview as fetchOverview } from '../api/control';
import { getA2AGraph, listAdapters, listOfflineReports, listPlugins, runOfflineScan } from '../api/scan';

const loading = ref(false);
const runningScan = ref(false);

const overviewResult = ref({ ok: true, data: {} });
const reportsResult = ref({ ok: true, data: { reports: [] } });
const pluginsResult = ref({ ok: true, data: { plugins: [] } });
const adaptersResult = ref({ ok: true, data: { adapters: [] } });
const graphResult = ref({ ok: true, data: {} });

const lastAction = ref(null);

const overview = computed(() => overviewResult.value?.data || {});
const reportItems = computed(() => reportsResult.value?.data?.reports || []);
const plugins = computed(() => pluginsResult.value?.data?.plugins || []);
const adapters = computed(() => adaptersResult.value?.data?.adapters || []);
const graph = computed(() => graphResult.value?.data || {});

onMounted(() => {
  refreshAll();
});

async function refreshAll() {
  loading.value = true;
  const [ov, reports, pluginList, adapterList, graphSnapshot] = await Promise.all([
    fetchOverview(),
    listOfflineReports(10),
    listPlugins(),
    listAdapters(),
    getA2AGraph(false)
  ]);
  overviewResult.value = ov;
  reportsResult.value = reports;
  pluginsResult.value = pluginList;
  adaptersResult.value = adapterList;
  graphResult.value = graphSnapshot;
  loading.value = false;
}

async function runQuickScan() {
  runningScan.value = true;
  const result = await runOfflineScan({ trigger: 'console-dashboard' });
  lastAction.value = result;
  runningScan.value = false;
  await refreshAll();
}

function statusBadge(status) {
  const value = (status || '').toUpperCase();
  if (value === 'SUCCESS') {
    return 'badge--ok';
  }
  if (value === 'FAILED') {
    return 'badge--danger';
  }
  return 'badge--warn';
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
