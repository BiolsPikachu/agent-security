<template>
  <div class="governance-view">
    <div class="grid-two">
      <GlowCard title="策略规则列表">
        <div class="form-actions">
          <button class="secondary-btn" type="button" @click="loadPolicyRules">刷新规则</button>
        </div>

        <div v-if="policyRules.length" class="table-wrap table-wrap--spaced">
          <table class="table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Phase</th>
                <th>Action</th>
                <th>Priority</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="rule in policyRules" :key="rule.name">
                <td>{{ rule.name }}</td>
                <td>{{ (rule.phases || []).join(', ') }}</td>
                <td>{{ rule.action }}</td>
                <td>{{ rule.priority }}</td>
                <td>
                  <button class="inline-btn" type="button" @click="handleDeletePolicyRule(rule.name)">删除</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="empty-note">暂无策略规则</p>
      </GlowCard>

      <GlowCard title="动态策略创建">
        <JsonEditor v-model="keywordRulePayload" label="关键词阻断规则 /v1/policy/rules/keyword-block" :rows="8" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleCreateKeywordRule">创建关键词规则</button>
        </div>

        <JsonEditor v-model="regexRulePayload" label="正则脱敏规则 /v1/policy/rules/regex-mask" :rows="8" />
        <div class="form-actions">
          <button class="primary-btn" type="button" @click="handleCreateRegexRule">创建脱敏规则</button>
        </div>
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
  createKeywordRule,
  createRegexMaskRule,
  deletePolicyRule,
  listPolicyRules
} from '../../api/governance';
import { parseJsonSafe, prettyJson } from '../../utils/json';

const lastResult = ref(null);
const policyRules = ref([]);

const keywordRulePayload = ref(prettyJson({
  name: 'block-secret-exposure',
  priority: 100,
  riskScore: 90,
  reason: '命中密钥泄露关键词',
  phases: ['INPUT', 'MODEL_RESPONSE', 'TOOL_RESPONSE'],
  keywords: ['api_key', 'secret', 'private_key']
}));

const regexRulePayload = ref(prettyJson({
  name: 'mask-credential-pattern',
  priority: 110,
  riskScore: 60,
  reason: '命中敏感正则',
  phases: ['MODEL_RESPONSE', 'TOOL_RESPONSE', 'OUTPUT'],
  regexList: ['(?i)(api[_-]?key\\s*[:=]\\s*[A-Za-z0-9_-]{8,})']
}));

onMounted(async () => {
  await loadPolicyRules();
});

async function loadPolicyRules() {
  const result = await listPolicyRules();
  if (result.ok) {
    policyRules.value = result.data?.rules || [];
  }
  lastResult.value = result;
}

async function handleCreateKeywordRule() {
  const payload = parseOrError(keywordRulePayload.value, {}, '关键词规则 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await createKeywordRule(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadPolicyRules();
  }
}

async function handleCreateRegexRule() {
  const payload = parseOrError(regexRulePayload.value, {}, '正则规则 JSON 非法');
  if (!payload) {
    return;
  }
  const result = await createRegexMaskRule(payload);
  lastResult.value = result;
  if (result.ok) {
    await loadPolicyRules();
  }
}

async function handleDeletePolicyRule(ruleName) {
  const result = await deletePolicyRule(ruleName);
  lastResult.value = result;
  if (result.ok) {
    await loadPolicyRules();
  }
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
