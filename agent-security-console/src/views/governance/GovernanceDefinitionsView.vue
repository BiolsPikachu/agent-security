<template>
  <div class="governance-view">
    <div class="grid-two">
      <GlowCard title="Tool 定义">
        <JsonEditor v-model="toolDefinitionPayload" label="/v1/tools/definitions" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleUpsertToolDefinition">保存 Tool 定义</button>
          <button class="secondary-btn" type="button" @click="loadToolDefinitions">刷新 Tool 定义</button>
        </div>

        <div v-if="toolDefinitions.length" class="table-wrap table-wrap--spaced">
          <table class="table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Risk</th>
                <th>Roles</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="tool in toolDefinitions" :key="tool.name">
                <td>{{ tool.name }}</td>
                <td>{{ tool.riskLevel }}</td>
                <td>{{ (tool.allowedRoles || []).join(', ') }}</td>
                <td>
                  <button class="inline-btn" type="button" @click="fillToolDefinition(tool)">填充</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无 Tool 定义</p>
      </GlowCard>

      <GlowCard title="Skill 定义">
        <JsonEditor v-model="skillDefinitionPayload" label="/v1/skills" :rows="12" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleUpsertSkillDefinition">保存 Skill 定义</button>
          <button class="secondary-btn" type="button" @click="loadSkillDefinitions">刷新 Skill 定义</button>
        </div>

        <div v-if="skillDefinitions.length" class="table-wrap table-wrap--spaced">
          <table class="table">
            <thead>
              <tr>
                <th>SkillId</th>
                <th>Risk</th>
                <th>Confirm</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="skill in skillDefinitions" :key="skill.skillId">
                <td>{{ skill.skillId }}</td>
                <td>{{ skill.riskLevel }}</td>
                <td>{{ skill.confirmRequired }}</td>
                <td>
                  <div class="inline-actions">
                    <button class="inline-btn" type="button" @click="fillSkillDefinition(skill)">填充</button>
                    <button class="inline-btn" type="button" @click="handleDeleteSkillDefinition(skill.skillId)">删除</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无 Skill 定义</p>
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
  deleteSkillDefinition,
  listSkills,
  listToolDefinitions,
  upsertSkillDefinition,
  upsertToolDefinition
} from '../../api/governance';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const lastResult = ref(null);
const toolDefinitions = ref([]);
const skillDefinitions = ref([]);

const toolDefinitionPayload = ref(prettyJson({
  name: 'weather.lookup',
  description: '天气查询工具',
  riskLevel: 'LOW',
  allowedRoles: ['service', 'ops'],
  requiredArguments: ['city'],
  timeoutMillis: 2000,
  maxResponseBytes: 2048
}));

const skillDefinitionPayload = ref(prettyJson({
  skillId: 'db.report',
  name: 'db report skill',
  description: '读库并汇总',
  riskLevel: 'HIGH',
  allowedCallers: ['console-agent', 'planner'],
  toolCodes: ['db.query', 'report.export'],
  requiredInputFields: ['question'],
  resourceScopes: {
    db: 'readonly',
    report: 'internal'
  },
  confirmRequired: true,
  timeoutMillis: 5000
}));

onMounted(async () => {
  await Promise.all([loadToolDefinitions(), loadSkillDefinitions()]);
});

async function loadToolDefinitions() {
  const result = await listToolDefinitions();
  if (result.ok) {
    toolDefinitions.value = result.data?.definitions || [];
  }
  lastResult.value = result;
}

async function handleUpsertToolDefinition() {
  const payload = parseOrError(toolDefinitionPayload.value, {}, 'Tool 定义 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await upsertToolDefinition(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadToolDefinitions();
  }
}

async function loadSkillDefinitions() {
  const result = await listSkills();
  if (result.ok) {
    skillDefinitions.value = result.data?.skills || [];
  }
  lastResult.value = result;
}

async function handleUpsertSkillDefinition() {
  const payload = parseOrError(skillDefinitionPayload.value, {}, 'Skill 定义 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await upsertSkillDefinition(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadSkillDefinitions();
  }
}

async function handleDeleteSkillDefinition(skillId) {
  const result = await deleteSkillDefinition(skillId);
  lastResult.value = result;
  if (result.ok) {
    await loadSkillDefinitions();
  }
}

function fillToolDefinition(item) {
  toolDefinitionPayload.value = prettyJson(item);
}

function fillSkillDefinition(item) {
  skillDefinitionPayload.value = prettyJson(item);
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
