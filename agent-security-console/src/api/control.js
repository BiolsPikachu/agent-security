import { apiRequest, tenantParam } from './http';

export function overview(tenantId = tenantParam()) {
  return apiRequest({ method: 'get', url: '/v1/control/overview', params: { tenantId } });
}

export function listPlatformConnections(tenantId = tenantParam()) {
  return apiRequest({ method: 'get', url: '/v1/control/platform-connections', params: { tenantId } });
}

export function getPlatformConnection(connectionId) {
  return apiRequest({ method: 'get', url: `/v1/control/platform-connections/${encodeURIComponent(connectionId)}` });
}

export function upsertPlatformConnection(payload) {
  return apiRequest({ method: 'post', url: '/v1/control/platform-connections', data: payload });
}

export function syncPlatformConnection(connectionId) {
  return apiRequest({ method: 'post', url: `/v1/control/platform-connections/${encodeURIComponent(connectionId)}/sync` });
}

export function deletePlatformConnection(connectionId) {
  return apiRequest({ method: 'delete', url: `/v1/control/platform-connections/${encodeURIComponent(connectionId)}` });
}

export function listAgents({ tenantId = tenantParam(), connectionId = '' } = {}) {
  return apiRequest({
    method: 'get',
    url: '/v1/control/agents',
    params: {
      tenantId,
      connectionId: connectionId || undefined
    }
  });
}

export function getAgent(agentId) {
  return apiRequest({ method: 'get', url: `/v1/control/agents/${encodeURIComponent(agentId)}` });
}

export function upsertAgent(payload) {
  return apiRequest({ method: 'post', url: '/v1/control/agents', data: payload });
}

export function deleteAgent(agentId) {
  return apiRequest({ method: 'delete', url: `/v1/control/agents/${encodeURIComponent(agentId)}` });
}

export function scanAgentStatic(agentId) {
  return apiRequest({ method: 'post', url: `/v1/control/agents/${encodeURIComponent(agentId)}/scan/static` });
}

export function listMcpTasks({ tenantId = tenantParam(), agentId = '' } = {}) {
  return apiRequest({
    method: 'get',
    url: '/v1/control/mcp/tasks',
    params: {
      tenantId,
      agentId: agentId || undefined
    }
  });
}

export function getMcpTask(taskId) {
  return apiRequest({ method: 'get', url: `/v1/control/mcp/tasks/${encodeURIComponent(taskId)}` });
}

export function upsertMcpTask(payload) {
  return apiRequest({ method: 'post', url: '/v1/control/mcp/tasks', data: payload });
}

export function enableMcpTask(taskId, enabled) {
  return apiRequest({
    method: 'post',
    url: `/v1/control/mcp/tasks/${encodeURIComponent(taskId)}/enable`,
    params: { enabled }
  });
}

export function deleteMcpTask(taskId) {
  return apiRequest({ method: 'delete', url: `/v1/control/mcp/tasks/${encodeURIComponent(taskId)}` });
}

export function runMcpTask(taskId, payload) {
  return apiRequest({
    method: 'post',
    url: `/v1/control/mcp/tasks/${encodeURIComponent(taskId)}/run`,
    data: payload || {}
  });
}

export function listTaskRuns(taskId, limit = 20) {
  return apiRequest({
    method: 'get',
    url: `/v1/control/mcp/tasks/${encodeURIComponent(taskId)}/runs`,
    params: { limit }
  });
}

export function listRecentMcpRuns({ tenantId = tenantParam(), limit = 20 } = {}) {
  return apiRequest({
    method: 'get',
    url: '/v1/control/mcp/runs',
    params: { tenantId, limit }
  });
}
