import apiClient from './client.js';

const HOUSEHOLD_LIST_PARAM_KEYS = ['page', 'size', 'sort', 'apartmentId', 'status', 'keyword'];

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

function toPositiveNumberOrUndefined(val) {
  if (val === null || val === undefined) {
    return undefined;
  }
  const trimmed = String(val).trim();
  if (!trimmed) {
    return undefined;
  }
  const numeric = Number(trimmed);
  return Number.isFinite(numeric) && numeric > 0 ? numeric : undefined;
}

function cleanHouseholdQueryParams(raw) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of HOUSEHOLD_LIST_PARAM_KEYS) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    if (key === 'apartmentId') {
      const aptId = toPositiveNumberOrUndefined(value);
      if (aptId !== undefined) {
        cleaned.apartmentId = aptId;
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

export async function listHouseholds(params = {}) {
  const cleaned = cleanHouseholdQueryParams(params);
  const response = await apiClient.get('/api/admin/households', { params: cleaned });
  return response.data?.data;
}

export async function getHouseholdById(id) {
  const response = await apiClient.get(`/api/admin/households/${id}`);
  return response.data?.data;
}

export async function createHousehold(payload) {
  const head = payload?.headResident ?? {};
  const body = {
    apartmentId: toPositiveNumberOrUndefined(payload?.apartmentId),
    code: String(payload?.code ?? '').trim(),
    startDate: trimText(payload?.startDate),
    headResident: {
      fullName: String(head.fullName ?? '').trim(),
      dateOfBirth: trimText(head.dateOfBirth),
      gender: head.gender,
      identityNumber: trimOrNull(head.identityNumber),
      phone: trimOrNull(head.phone),
      relationshipToHead: trimOrNull(head.relationshipToHead),
      residenceType: head.residenceType,
    },
  };
  const response = await apiClient.post('/api/admin/households', body);
  return response.data?.data;
}

export async function updateHousehold(id, payload) {
  const body = {
    code: String(payload?.code ?? '').trim(),
    startDate: trimText(payload?.startDate),
  };
  const response = await apiClient.put(`/api/admin/households/${id}`, body);
  return response.data?.data;
}

export async function changeHouseholdHead(id, payload) {
  const body = {
    headResidentId: toPositiveNumberOrUndefined(payload?.headResidentId),
    effectiveDate: trimText(payload?.effectiveDate),
    reason: trimOrNull(payload?.reason),
  };
  const response = await apiClient.put(`/api/admin/households/${id}/head`, body);
  return response.data?.data;
}

export async function endHousehold(id, payload) {
  const body = {
    endDate: trimText(payload?.endDate),
    reason: trimOrNull(payload?.reason),
  };
  const response = await apiClient.put(`/api/admin/households/${id}/end`, body);
  return response.data?.data;
}
