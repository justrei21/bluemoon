import apiClient from './client.js';

function cleanOptionalText(value) {
  if (typeof value !== 'string') {
    return null;
  }
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

export async function listAdminNotifications({ page = 0, size = 20, type } = {}) {
  const params = { page, size };
  if (type) {
    params.type = type;
  }
  const response = await apiClient.get('/api/admin/notifications', { params });
  return response.data?.data ?? { items: [], page: 0, size, totalItems: 0, totalPages: 0 };
}

export async function createAdminNotification({ title, content, targetUserIds = null }) {
  const payload = {
    title: String(title ?? '').trim(),
    content: String(content ?? '').trim(),
    targetUserIds: Array.isArray(targetUserIds) && targetUserIds.length > 0 ? targetUserIds : null,
  };
  const response = await apiClient.post('/api/admin/notifications', payload);
  return response.data?.data;
}

export async function sendBillingMonthlyNotification({ year, month, title, content }) {
  const payload = {
    year: Number(year),
    month: Number(month),
    title: cleanOptionalText(title),
    content: cleanOptionalText(content),
  };
  const response = await apiClient.post('/api/admin/notifications/billing-monthly', payload);
  return response.data?.data;
}

export async function listMyPortalNotifications({ page = 0, size = 20, unreadOnly = false } = {}) {
  const response = await apiClient.get('/api/portal/notifications', {
    params: { page, size, unreadOnly: Boolean(unreadOnly) },
  });
  return response.data?.data ?? { items: [], page: 0, size, totalItems: 0, totalPages: 0 };
}

export async function markMyPortalNotificationRead(id) {
  const response = await apiClient.patch(`/api/portal/notifications/${id}/read`);
  return response.data?.data;
}
