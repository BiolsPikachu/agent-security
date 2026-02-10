import { reactive } from 'vue';

const STORAGE_KEY = 'agent-security-console.workspace.v2';

const defaults = {
  baseUrl: 'http://localhost:8087',
  token: 'change-me-for-production',
  tenantId: 'default-tenant',
  agentId: 'console-agent',
  sessionId: 'console-session',
  userId: 'console-user',
  callerRole: 'admin'
};

function loadWorkspace() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return { ...defaults };
    }
    const parsed = JSON.parse(raw);
    return sanitizeWorkspace({
      ...defaults,
      ...(parsed && typeof parsed === 'object' ? parsed : {})
    });
  } catch (error) {
    return { ...defaults };
  }
}

function sanitizeWorkspace(state) {
  const sanitized = {
    ...state
  };
  sanitized.baseUrl = migrateLegacyBaseUrl(sanitizeString(sanitized.baseUrl, defaults.baseUrl, 2048));
  sanitized.token = normalizeToken(sanitizeString(sanitized.token, defaults.token, 4096));
  sanitized.tenantId = sanitizeString(sanitized.tenantId, defaults.tenantId, 128);
  sanitized.agentId = sanitizeString(sanitized.agentId, defaults.agentId, 128);
  sanitized.sessionId = sanitizeString(sanitized.sessionId, defaults.sessionId, 128);
  sanitized.userId = sanitizeString(sanitized.userId, defaults.userId, 128);
  sanitized.callerRole = normalizeCallerRole(sanitizeString(sanitized.callerRole, defaults.callerRole, 64));
  return sanitized;
}

function sanitizeString(value, fallback, maxLength) {
  if (typeof value !== 'string') {
    return fallback;
  }
  const trimmed = value.trim();
  if (!trimmed) {
    return fallback;
  }
  if (trimmed.length > maxLength) {
    return trimmed.slice(0, maxLength);
  }
  return trimmed;
}

function migrateLegacyBaseUrl(baseUrl) {
  if (!baseUrl) {
    return defaults.baseUrl;
  }
  const normalized = baseUrl.endsWith('/') ? baseUrl.slice(0, -1) : baseUrl;

  if (normalized === 'http://localhost:8080' || normalized === 'http://localhost:8080/v1') {
    return 'http://localhost:8087';
  }
  if (normalized === 'http://localhost:8087/v1') {
    return 'http://localhost:8087';
  }
  if (normalized === 'http://host.docker.internal:8080' || normalized === 'http://host.docker.internal:8080/v1') {
    return 'http://host.docker.internal:8087';
  }
  if (normalized === 'http://host.docker.internal:8087/v1') {
    return 'http://host.docker.internal:8087';
  }
  return normalized;
}

function normalizeToken(token) {
  if (!token) {
    return defaults.token;
  }
  const trimmed = token.trim();
  if (!trimmed) {
    return defaults.token;
  }
  if (trimmed.toLowerCase().startsWith('bearer ')) {
    const normalized = trimmed.slice(7).trim();
    return normalized || defaults.token;
  }
  return trimmed;
}

function normalizeCallerRole(role) {
  if (!role) {
    return defaults.callerRole;
  }
  const normalized = role.trim().toLowerCase();
  if (!normalized) {
    return defaults.callerRole;
  }
  return normalized;
}

export const workspace = reactive(loadWorkspace());

export function persistWorkspace() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(sanitizeWorkspace({ ...workspace })));
}

export function resetWorkspace() {
  Object.assign(workspace, defaults);
  persistWorkspace();
}
