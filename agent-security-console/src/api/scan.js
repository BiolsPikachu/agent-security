import { apiRequest, tenantParam } from './http';

export function runOfflineScan(payload = {}) {
  return apiRequest({ method: 'post', url: '/v1/scan/run', data: payload });
}

export function listOfflineReports(limit = 20) {
  return apiRequest({ method: 'get', url: '/v1/scan/reports', params: { limit } });
}

export function getOfflineReport(reportId) {
  return apiRequest({ method: 'get', url: `/v1/scan/reports/${encodeURIComponent(reportId)}` });
}

export function getA2AGraph(rebuild = false) {
  return apiRequest({ method: 'get', url: '/v1/scan/a2a/graph', params: { rebuild } });
}

export function listPlugins(type = '') {
  return apiRequest({
    method: 'get',
    url: '/v1/platform/plugins',
    params: { type: type || undefined }
  });
}

export function listAdapters(platform = '') {
  return apiRequest({
    method: 'get',
    url: '/v1/platform/adapters',
    params: { platform: platform || undefined }
  });
}

export function platformStaticScan(payload) {
  return apiRequest({ method: 'post', url: '/v1/platform/scan/static', data: payload });
}

export function platformDynamicScan(payload) {
  return apiRequest({ method: 'post', url: '/v1/platform/scan/dynamic', data: payload });
}

export function pluginScan(pluginId, payload) {
  return apiRequest({ method: 'post', url: `/v1/platform/scan/${encodeURIComponent(pluginId)}`, data: payload });
}

export function remediationSuggest(payload) {
  return apiRequest({ method: 'post', url: '/v1/platform/remediation/suggest', data: payload });
}

export function mcpSchemaScan(payload) {
  return apiRequest({ method: 'post', url: '/v1/mcp/scan/schema', data: payload });
}

export function mcpRuntimeScan(payload) {
  return apiRequest({ method: 'post', url: '/v1/mcp/scan/runtime', data: payload });
}

export function defaultOfflineScanPayload() {
  return {
    tenantId: tenantParam(),
    trigger: 'console-manual'
  };
}
