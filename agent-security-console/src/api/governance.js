import { apiRequest } from './http';

export function queryAuditTrace(traceId) {
  return apiRequest({
    method: 'get',
    url: `/v1/audit/${encodeURIComponent(normalizeId(traceId))}`,
    headers: { 'x-roles': 'security' }
  });
}

export function replayAuditTrace(traceId) {
  return apiRequest({
    method: 'post',
    url: `/v1/audit/${encodeURIComponent(normalizeId(traceId))}/replay`,
    headers: { 'x-roles': 'security' }
  });
}

export function listPolicyRules() {
  return apiRequest({ method: 'get', url: '/v1/policy/rules' });
}

export function createKeywordRule(payload) {
  return apiRequest({ method: 'post', url: '/v1/policy/rules/keyword-block', data: payload });
}

export function createRegexMaskRule(payload) {
  return apiRequest({ method: 'post', url: '/v1/policy/rules/regex-mask', data: payload });
}

export function deletePolicyRule(ruleName) {
  return apiRequest({ method: 'delete', url: `/v1/policy/rules/${encodeURIComponent(ruleName)}` });
}

export function listToolDefinitions() {
  return apiRequest({ method: 'get', url: '/v1/tools/definitions' });
}

export function upsertToolDefinition(payload) {
  return apiRequest({ method: 'post', url: '/v1/tools/definitions', data: payload });
}

export function listSkills() {
  return apiRequest({ method: 'get', url: '/v1/skills' });
}

export function upsertSkillDefinition(payload) {
  return apiRequest({ method: 'post', url: '/v1/skills', data: payload });
}

export function deleteSkillDefinition(skillId) {
  return apiRequest({ method: 'delete', url: `/v1/skills/${encodeURIComponent(skillId)}` });
}

function normalizeId(value) {
  return typeof value === 'string' ? value.trim() : '';
}
