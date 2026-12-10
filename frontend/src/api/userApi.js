import apiClient from './client.js';

const USER_LIST_PARAM_KEYS = ['page', 'size', 'sort', 'status', 'role', 'keyword'];

function trimText(value) {
  return typeof value === 'string' ? value.trim() : value;
}

function hasNonEmptyValue(value) {
  return value !== null && value !== undefined && String(value).trim() !== '';
}

function cleanQueryParams(raw, allowedKeys) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of allowedKeys) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    if (typeof value === 'string') {
      const trimmed = value.trim();
      if (!trimmed) {
        continue;
      }
      cleaned[key] = trimmed;
    } else {
      cleaned[key] = value;
    }
  }
  return cleaned;
}

export async function listUsers(params = {}) {
  const cleaned = cleanQueryParams(params, USER_LIST_PARAM_KEYS);
  const response = await apiClient.get('/api/admin/users', { params: cleaned });
  return response.data?.data;
}

export async function getUserById(id) {
  const response = await apiClient.get(`/api/admin/users/${id}`);
  return response.data?.data;
}

export async function createAdmin(payload) {
  const body = {
    username: trimText(payload?.username),
    password: payload?.password,
    fullName: trimText(payload?.fullName),
    email: trimText(payload?.email),
    phone: trimText(payload?.phone),
  };
  const response = await apiClient.post('/api/admin/users/admins', body);
  return response.data?.data;
}

export async function approveUser(id, residentId) {
  const body = hasNonEmptyValue(residentId) ? { residentId: Number(residentId) } : {};
  const response = await apiClient.put(`/api/admin/users/${id}/approve`, body);
  return response.data?.data;
}

export async function rejectUser(id, reason) {
  const trimmed = typeof reason === 'string' ? reason.trim() : '';
  const body = trimmed ? { reason: trimmed } : {};
  const response = await apiClient.put(`/api/admin/users/${id}/reject`, body);
  return response.data?.data;
}

export async function linkResident(id, residentId) {
  const body = { residentId: Number(residentId) };
  const response = await apiClient.put(`/api/admin/users/${id}/link-resident`, body);
  return response.data?.data;
}

export async function lockUser(id, reason) {
  const trimmed = typeof reason === 'string' ? reason.trim() : '';
  const body = trimmed ? { reason: trimmed } : {};
  const response = await apiClient.put(`/api/admin/users/${id}/lock`, body);
  return response.data?.data;
}

export async function unlockUser(id) {
  const response = await apiClient.put(`/api/admin/users/${id}/unlock`);
  return response.data?.data;
}
