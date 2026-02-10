<template>
  <div class="scan-center-view">
    <div class="grid-two">
      <GlowCard title="离线扫描触发">
        <JsonEditor v-model="offlineScanPayload" label="/v1/scan/run 请求" :rows="7" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleRunOfflineScan">执行离线扫描</button>
          <button class="secondary-btn" type="button" @click="loadReports">刷新报告</button>
        </div>
      </GlowCard>

      <GlowCard title="A2A 图谱查询">
        <p class="mini-note">当前图 ID：{{ graphSnapshot.graphId || '-' }}</p>
        <p class="mini-note">节点：{{ graphSnapshot.nodes?.length || 0 }} | 边：{{ graphSnapshot.edges?.length || 0 }}</p>
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleLoadGraph(false)">查询最新图谱</button>
          <button class="secondary-btn" type="button" @click="handleLoadGraph(true)">重建图谱</button>
        </div>
      </GlowCard>
    </div>

    <GlowCard title="离线扫描报告">
      <div class="form-grid">
        <label>
          <span>报告条数</span>
          <input v-model.number="reportLimit" type="number" min="1" max="200" />
        </label>
        <label>
          <span>查询 reportId</span>
          <input v-model="selectedReportId" type="text" placeholder="可选" />
        </label>
      </div>
      <div class="form-actions">
        <button class="secondary-btn" type="button" @click="loadReports">加载报告列表</button>
        <button class="secondary-btn" type="button" @click="handleLoadReportDetail">加载报告详情</button>
      </div>

      <div v-if="reports.length" class="table-wrap table-wrap--spaced">
        <table class="table">
          <thead>
            <tr>
              <th>ReportId</th>
              <th>Status</th>
              <th>Risk</th>
              <th>Findings</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="report in reports" :key="report.reportId">
              <td>{{ report.reportId }}</td>
              <td>
                <span class="badge" :class="statusBadge(report.status)">{{ report.status }}</span>
              </td>
              <td>{{ report.totalRiskScore }}</td>
              <td>{{ report.findingCount }}</td>
              <td>
                <button class="inline-btn" type="button" @click="pickReport(report.reportId)">选中</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-note">暂无离线报告</p>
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
  defaultOfflineScanPayload,
  getA2AGraph,
  getOfflineReport,
  listOfflineReports,
  runOfflineScan
} from '../../api/scan';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const lastResult = ref(null);
const reportLimit = ref(20);
const selectedReportId = ref('');
const reports = ref([]);
const graphSnapshot = ref({});
const offlineScanPayload = ref(prettyJson(defaultOfflineScanPayload()));

onMounted(async () => {
  await Promise.all([loadReports(), handleLoadGraph(false)]);
});

async function loadReports() {
  const result = await listOfflineReports(reportLimit.value);
  if (result.ok) {
    reports.value = result.data?.reports || [];
  }
  lastResult.value = result;
}

async function handleLoadReportDetail() {
  if (!selectedReportId.value) {
    lastResult.value = clientError('请先输入 reportId');
    return;
  }
  const result = await getOfflineReport(selectedReportId.value);
  lastResult.value = result;
}

async function handleRunOfflineScan() {
  const payload = parseOrError(offlineScanPayload.value, {}, '离线扫描 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await runOfflineScan(payload);
  lastResult.value = result;
  if (result.ok) {
    if (result.data?.reportId) {
      selectedReportId.value = result.data.reportId;
    }
    await loadReports();
  }
}

async function handleLoadGraph(rebuild) {
  const result = await getA2AGraph(rebuild);
  if (result.ok) {
    graphSnapshot.value = result.data || {};
  }
  lastResult.value = result;
}

function pickReport(reportId) {
  selectedReportId.value = reportId;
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
