/**
 * API client Phản ánh cư dân (Phase 3 — P3-01). Chỉ gọi endpoint có trong docs/openapi.yaml qua apiClient.
 * Hộ gia đình do server xác định qua PortalContextService; FE không gửi householdId/userId/status khi tạo.
 */
import apiClient from './client.js';

const EMPTY_PAGE = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };

function requireId(id) {
  if (!Number.isInteger(id) || id <= 0) {
    throw new Error('ID phản ánh không hợp lệ');
  }
  return id;
}

function pageParams({ page = 0, size = 20, status, keyword } = {}) {
  const params = { page, size };
  if (status) params.status = status;
  if (typeof keyword === 'string' && keyword.trim()) params.keyword = keyword.trim();
  return params;
}

export async function listMyComplaints({ page, size, status } = {}) {
  const response = await apiClient.get('/api/portal/complaints', { params: pageParams({ page, size, status }) });
  return response.data?.data ?? EMPTY_PAGE;
}

export async function getMyComplaint(id) {
  const response = await apiClient.get(`/api/portal/complaints/${requireId(id)}`);
  return response.data?.data ?? null;
}

export async function createMyComplaint({ title, content, category }) {
  const payload = {
    title: String(title ?? '').trim(),
    content: String(content ?? '').trim(),
    category,
  };
  const response = await apiClient.post('/api/portal/complaints', payload);
  return response.data?.data ?? null;
}

export async function listAdminComplaints(filters = {}) {
  const response = await apiClient.get('/api/admin/complaints', { params: pageParams(filters) });
  return response.data?.data ?? EMPTY_PAGE;
}

export async function getAdminComplaint(id) {
  const response = await apiClient.get(`/api/admin/complaints/${requireId(id)}`);
  return response.data?.data ?? null;
}

export async function updateAdminComplaint(id, { status, adminResponse }) {
  const payload = { status };
  if (typeof adminResponse === 'string' && adminResponse.trim()) {
    payload.adminResponse = adminResponse.trim();
  }
  const response = await apiClient.patch(`/api/admin/complaints/${requireId(id)}`, payload);
  return response.data?.data ?? null;
}
