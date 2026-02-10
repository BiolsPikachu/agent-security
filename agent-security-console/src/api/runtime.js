import { apiRequest } from './http';

export function openAiChatCompletions(payload) {
  return apiRequest({ method: 'post', url: '/v1/chat/completions', data: payload });
}

export function toolInvoke(toolName, payload) {
  return apiRequest({
    method: 'post',
    url: `/v1/tools/${encodeURIComponent(toolName)}/invoke`,
    data: payload
  });
}

export function skillInvoke(skillId, payload) {
  return apiRequest({
    method: 'post',
    url: `/v1/skills/${encodeURIComponent(skillId)}/invoke`,
    data: payload
  });
}

export function a2aSign(payload) {
  return apiRequest({ method: 'post', url: '/v1/a2a/sign', data: payload });
}

export function a2aRelay(payload) {
  return apiRequest({ method: 'post', url: '/v1/a2a/messages', data: payload });
}

export function kbIngest(payload) {
  return apiRequest({ method: 'post', url: '/v1/kb/chunks/ingest', data: payload });
}

export function kbRetrieve(payload) {
  return apiRequest({ method: 'post', url: '/v1/kb/chunks/retrieve', data: payload });
}

export function kbQuarantine(chunkId, payload) {
  return apiRequest({
    method: 'post',
    url: `/v1/kb/chunks/${encodeURIComponent(chunkId)}/quarantine`,
    data: payload
  });
}

export function kbListByStatus(status = 'ACTIVE') {
  return apiRequest({ method: 'get', url: '/v1/kb/chunks', params: { status } });
}

export function chainRun(payload) {
  return apiRequest({ method: 'post', url: '/v1/chain/run', data: payload });
}

export function difyToolInvoke(toolName, payload) {
  return apiRequest({
    method: 'post',
    url: `/integration/dify/tools/${encodeURIComponent(toolName)}`,
    data: payload
  });
}

export function difySkillInvoke(skillId, payload) {
  return apiRequest({
    method: 'post',
    url: `/integration/dify/skills/${encodeURIComponent(skillId)}/invoke`,
    data: payload
  });
}
