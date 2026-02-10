<template>
  <div class="control-mcp-view">
    <GlowCard title="MCP 扫描任务管理">
      <div class="form-grid">
        <label>
          <span>Tenant</span>
          <input v-model="taskTenant" type="text" />
        </label>
        <label>
          <span>Agent 过滤</span>
          <input v-model="taskAgentFilter" type="text" placeholder="可选" />
        </label>
        <label>
          <span>任务运行日志 TaskId</span>
          <input v-model="selectedTaskIdForRuns" type="text" placeholder="留空时不查询任务历史" />
        </label>
      </div>
      <JsonEditor v-model="taskPayload" label="任务定义 JSON" :rows="12" />
      <JsonEditor v-model="taskRunPayload" label="任务执行 JSON" :rows="4" />
      <div class="form-actions">
        <button class="primary-btn" type="button" @click="handleUpsertTask">保存任务</button>
        <button class="secondary-btn" type="button" @click="loadTasks">刷新任务</button>
        <button class="secondary-btn" type="button" @click="loadRecentRuns">刷新租户运行</button>
        <button class="secondary-btn" type="button" @click="loadTaskRuns">查询任务运行</button>
      </div>

      <div v-if="tasks.length" class="table-wrap table-wrap--spaced">
        <table class="table">
          <thead>
            <tr>
              <th>Task</th>
              <th>Mode</th>
              <th>Enabled</th>
              <th>RiskThreshold</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="task in tasks" :key="task.taskId">
              <td>{{ task.name || task.taskId }}</td>
              <td>{{ task.mode }}</td>
              <td>{{ task.enabled }}</td>
              <td>{{ task.riskThreshold }}</td>
              <td>
                <div class="inline-actions">
                  <button class="inline-btn" type="button" @click="fillTaskPayload(task)">填充</button>
                  <button class="inline-btn" type="button" @click="handleRunTask(task.taskId)">执行</button>
                  <button class="inline-btn" type="button" @click="handleEnableTask(task.taskId, !task.enabled)">
                    {{ task.enabled ? '禁用' : '启用' }}
                  </button>
                  <button class="inline-btn" type="button" @click="handleDeleteTask(task.taskId)">删除</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="empty-note">暂无任务</p>
    </GlowCard>

    <div class="grid-two">
      <GlowCard title="任务运行历史">
        <div v-if="taskRuns.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>RunId</th>
                <th>Status</th>
                <th>Decision</th>
                <th>Risk</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="run in taskRuns" :key="run.runId">
                <td>{{ run.runId }}</td>
                <td>{{ run.status }}</td>
                <td>{{ run.decision }}</td>
                <td>{{ run.totalRiskScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无任务运行历史</p>
      </GlowCard>

      <GlowCard title="租户最近运行">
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
              <tr v-for="run in recentRuns" :key="run.runId">
                <td>{{ run.taskId }}</td>
                <td>{{ run.status }}</td>
                <td>{{ run.decision }}</td>
                <td>{{ run.totalRiskScore }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无租户运行</p>
      </GlowCard>
    </div>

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
  deleteMcpTask,
  enableMcpTask,
  listMcpTasks,
  listRecentMcpRuns,
  listTaskRuns,
  runMcpTask,
  upsertMcpTask
} from '../../api/control';
import { tenantParam } from '../../api/http';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const taskTenant = ref(tenantParam());
const taskAgentFilter = ref('');
const selectedTaskIdForRuns = ref('');
const tasks = ref([]);
const taskRuns = ref([]);
const recentRuns = ref([]);
const lastResult = ref(null);

const taskPayload = ref(prettyJson({
  tenantId: tenantParam(),
  name: 'nightly-mcp-scan',
  connectionId: '',
  agentId: '',
  mode: 'FULL',
  enabled: true,
  intervalSeconds: 300,
  riskThreshold: 70,
  autoRemediation: false,
  description: '夜间 MCP 扫描任务',
  tags: {
    env: 'local'
  },
  schemaTools: [],
  runtimeProbes: []
}));

const taskRunPayload = ref(prettyJson({ triggeredBy: 'console-operator' }));

onMounted(() => {
  refreshAll();
});

async function refreshAll() {
  await Promise.all([loadTasks(), loadRecentRuns()]);
}

async function loadTasks() {
  const result = await listMcpTasks({
    tenantId: taskTenant.value,
    agentId: taskAgentFilter.value
  });
  if (result.ok) {
    tasks.value = result.data?.items || [];
  }
  lastResult.value = result;
}

async function loadTaskRuns() {
  if (!selectedTaskIdForRuns.value) {
    lastResult.value = {
      ok: false,
      status: 0,
      data: null,
      headers: {},
      message: '请先填写 taskId'
    };
    return;
  }
  const result = await listTaskRuns(selectedTaskIdForRuns.value, 20);
  if (result.ok) {
    taskRuns.value = result.data?.items || [];
  }
  lastResult.value = result;
}

async function loadRecentRuns() {
  const result = await listRecentMcpRuns({ tenantId: taskTenant.value, limit: 20 });
  if (result.ok) {
    recentRuns.value = result.data?.items || [];
  }
  lastResult.value = result;
}

async function handleUpsertTask() {
  const payload = parseOrError(taskPayload.value, {}, '任务 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await upsertMcpTask(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadTasks();
  }
}

async function handleEnableTask(taskId, enabled) {
  const result = await enableMcpTask(taskId, enabled);
  lastResult.value = result;
  if (result.ok) {
    await loadTasks();
  }
}

async function handleDeleteTask(taskId) {
  const result = await deleteMcpTask(taskId);
  lastResult.value = result;
  if (result.ok) {
    await Promise.all([loadTasks(), loadRecentRuns()]);
  }
}

async function handleRunTask(taskId) {
  const payload = parseOrError(taskRunPayload.value, {}, '任务执行 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await runMcpTask(taskId, payload);
  lastResult.value = result;
  selectedTaskIdForRuns.value = taskId;
  if (result.ok) {
    await Promise.all([loadTaskRuns(), loadRecentRuns(), loadTasks()]);
  }
}

function fillTaskPayload(item) {
  taskPayload.value = prettyJson(item);
  selectedTaskIdForRuns.value = item.taskId;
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
