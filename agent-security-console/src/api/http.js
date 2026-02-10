import axios from 'axios';
import { workspace } from '../state/workspace';

function normalizeBaseUrl(baseUrl) {
  if (!baseUrl || typeof baseUrl !== 'string') {
    return '';
  }
  const trimmed = baseUrl.trim();
  if (!trimmed) {
    return '';
  }
  return trimmed.endsWith('/') ? trimmed.slice(0, -1) : trimmed;
}

export async function apiRequest(config) {
  const method = (config.method || 'get').toLowerCase();
  const requestId = createRequestId();
  const headers = {
    'x-request-id': requestId,
    ...(config.headers || {})
  };

  const token = normalizeToken(workspace.token);
  ensureHeader(headers, 'Authorization', token ? `Bearer ${token}` : '');
  ensureHeader(headers, 'x-api-key', token);
  ensureHeader(headers, 'x-roles', normalizeRoles(workspace.callerRole) || 'admin');
  ensureHeader(headers, 'x-tenant-id', workspace.tenantId);
  ensureHeader(headers, 'x-agent-id', workspace.agentId);
  ensureHeader(headers, 'x-user-id', workspace.userId);
  ensureHeader(headers, 'x-session-id', workspace.sessionId);

  if (!headers['Content-Type'] && config.data !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const maxAttempts = config.retry ?? (isSafeMethod(method) ? 2 : 1);
  let lastError = null;
  for (let attempt = 1; attempt <= maxAttempts; attempt += 1) {
    try {
      const response = await axios({
        method,
        url: config.url,
        baseURL: normalizeBaseUrl(workspace.baseUrl),
        params: config.params,
        data: config.data,
        headers,
        timeout: config.timeout || 30000
      });
      return {
        ok: true,
        status: response.status,
        data: response.data,
        headers: response.headers,
        requestId
      };
    } catch (error) {
      lastError = error;
      if (attempt >= maxAttempts || !shouldRetry(error)) {
        break;
      }
      await delay(120 * attempt);
    }
  }

  const status = lastError?.response?.status || 0;
  const payload = lastError?.response?.data;
  const message = payload?.message || payload?.error || lastError?.message || '请求失败';
  return {
    ok: false,
    status,
    data: payload,
    headers: lastError?.response?.headers || {},
    message,
    requestId
  };
}

export function tenantParam() {
  return workspace.tenantId || 'default-tenant';
}

export function runtimeContext(overrides = {}) {
  return {
    tenantId: workspace.tenantId,
    agentId: workspace.agentId,
    sessionId: workspace.sessionId,
    userId: workspace.userId,
    callerRole: workspace.callerRole,
    ...overrides
  };
}

function createRequestId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `req-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
}

function shouldRetry(error) {
  if (!error) {
    return false;
  }
  if (!error.response) {
    return true;
  }
  const status = error.response.status || 0;
  return status >= 500 || status === 429;
}

function isSafeMethod(method) {
  return method === 'get' || method === 'head' || method === 'options';
}

function delay(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function normalizeToken(value) {
  if (!value || typeof value !== 'string') {
    return '';
  }
  const trimmed = value.trim();
  if (!trimmed) {
    return '';
  }
  if (trimmed.toLowerCase().startsWith('bearer ')) {
    return trimmed.slice(7).trim();
  }
  return trimmed;
}

function normalizeRoles(value) {
  if (!value || typeof value !== 'string') {
    return '';
  }
  const normalized = value
    .split(/[\s,]+/)
    .map((role) => role.trim().toLowerCase())
    .filter(Boolean);
  if (!normalized.length) {
    return '';
  }
  return Array.from(new Set(normalized)).join(',');
}

function ensureHeader(headers, name, value) {
  if (!value) {
    return;
  }
  const key = findHeaderKey(headers, name);
  if (key) {
    if (!String(headers[key] ?? '').trim()) {
      headers[key] = value;
    }
    return;
  }
  headers[name] = value;
}

function findHeaderKey(headers, name) {
  const expected = name.toLowerCase();
  return Object.keys(headers).find((headerName) => headerName.toLowerCase() === expected);
}
