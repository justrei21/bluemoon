import apiClient from './client.js';

const TEMP_STAY_LIST_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'residentId',
  'householdId',
  'apartmentId',
  'status',
  'fromDate',
  'toDate',
  'keyword',
];

const POSITIVE_INT_PARAM_KEYS = new Set(['residentId', 'householdId', 'apartmentId']);

function trimText(val) {
  return typeof val === 'string' ? val.trim() : val;
}

function trimOrNull(val) {
  if (val === null || val === undefined) {
    return null;
  }
  const trimmed = String(val).trim();
  return trimmed ? trimmed : null;
}

function toPositiveIntegerOrUndefined(val) {
  if (val === null || val === undefined) {
    return undefined;
  }
  const trimmed = String(val).trim();
  if (!trimmed) {
    return undefined;
  }
  const numeric = Number(trimmed);
  return Number.isInteger(numeric) && numeric > 0 ? numeric : undefined;
}

function cleanQueryParams(raw, allowedKeys, positiveIntKeys) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of allowedKeys) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    if (positiveIntKeys.has(key)) {
      const parsedId = toPositiveIntegerOrUndefined(value);
      if (parsedId !== undefined) {
        cleaned[key] = parsedId;
      }
      continue;
    }
    if (key === 'page' || key === 'size') {
      const str = String(value).trim();
      if (str !== '' && Number.isFinite(Number(str))) {
        cleaned[key] = Number(str);
      }
      continue;
    }
    if (typeof value === 'string') {
      const trimmed = value.trim();
      if (trimmed) {
        cleaned[key] = trimmed;
      }
    } else {
      cleaned[key] = value;
    }
  }
  return cleaned;
}

export async function listTemporaryResidences(params = {}) {
  const cleaned = cleanQueryParams(params, TEMP_STAY_LIST_PARAM_KEYS, POSITIVE_INT_PARAM_KEYS);
  const response = await apiClient.get('/api/admin/temporary-residences', { params: cleaned });
  return response.data?.data;
}

export async function createTemporaryResidence(payload) {
  const existingResidentId = toPositiveIntegerOrUndefined(payload?.residentId);
  const body =
    existingResidentId !== undefined
      ? {
          residentId: existingResidentId,
          householdId: toPositiveIntegerOrUndefined(payload?.householdId),
          fullName: null,
          dateOfBirth: null,
          gender: null,
          identityNumber: null,
          phone: null,
          relationshipToHead: trimOrNull(payload?.relationshipToHead),
          fromDate: trimText(payload?.fromDate),
          toDate: trimText(payload?.toDate),
          permanentAddress: payload?.permanentAddress?.trim() ?? '',
          reason: trimOrNull(payload?.reason),
        }
      : {
          residentId: null,
          householdId: toPositiveIntegerOrUndefined(payload?.householdId),
          fullName: payload?.fullName?.trim() ?? '',
          dateOfBirth: trimText(payload?.dateOfBirth),
          gender: payload?.gender ?? null,
          identityNumber: trimOrNull(payload?.identityNumber),
          phone: trimOrNull(payload?.phone),
          relationshipToHead: trimOrNull(payload?.relationshipToHead),
          fromDate: trimText(payload?.fromDate),
          toDate: trimText(payload?.toDate),
          permanentAddress: payload?.permanentAddress?.trim() ?? '',
          reason: trimOrNull(payload?.reason),
        };
  const response = await apiClient.post('/api/admin/temporary-residences', body);
  return response.data?.data;
}

export async function endTemporaryResidence(id) {
  const response = await apiClient.put(`/api/admin/temporary-residences/${id}/end`);
  return response.data?.data;
}

export async function cancelTemporaryResidence(id) {
  const response = await apiClient.put(`/api/admin/temporary-residences/${id}/cancel`);
  return response.data?.data;
}

export async function convertTemporaryResidenceToPermanent(id, payload) {
  const body = {
    relationshipToHead: payload?.relationshipToHead?.trim() ?? '',
    effectiveDate: trimText(payload?.effectiveDate),
    reason: trimOrNull(payload?.reason),
  };
  const response = await apiClient.post(`/api/admin/temporary-residences/${id}/convert-permanent`, body);
  return response.data?.data;
}

export async function listTemporaryAbsences(params = {}) {
  const cleaned = cleanQueryParams(params, TEMP_STAY_LIST_PARAM_KEYS, POSITIVE_INT_PARAM_KEYS);
  const response = await apiClient.get('/api/admin/temporary-absences', { params: cleaned });
  return response.data?.data;
}

export async function createTemporaryAbsence(payload) {
  const body = {
    residentId: toPositiveIntegerOrUndefined(payload?.residentId),
    fromDate: trimText(payload?.fromDate),
    toDate: trimText(payload?.toDate),
    destination: payload?.destination?.trim() ?? '',
    reason: trimOrNull(payload?.reason),
  };
  const response = await apiClient.post('/api/admin/temporary-absences', body);
  return response.data?.data;
}

export async function endTemporaryAbsence(id) {
  const response = await apiClient.put(`/api/admin/temporary-absences/${id}/end`);
  return response.data?.data;
}

export async function cancelTemporaryAbsence(id) {
  const response = await apiClient.put(`/api/admin/temporary-absences/${id}/cancel`);
  return response.data?.data;
}
