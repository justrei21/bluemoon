import apiClient from './client.js';

const AUDIT_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'actorUserId',
  'action',
  'entityType',
  'entityId',
  'fromDate',
  'toDate',
];

const NUMERIC_ID_KEYS = new Set(['actorUserId', 'entityId']);

function cleanAuditParams(raw) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of AUDIT_PARAM_KEYS) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    const str = String(value).trim();
    if (!str) {
      continue;
    }
    if (NUMERIC_ID_KEYS.has(key)) {
      cleaned[key] = Number(str);
    } else if (typeof value === 'string') {
      cleaned[key] = str;
    } else {
      cleaned[key] = value;
    }
  }
  return cleaned;
}

export async function listAuditLogs(params = {}) {
  const cleaned = cleanAuditParams(params);
  const response = await apiClient.get('/api/admin/audit-logs', { params: cleaned });
  return response.data?.data;
}
