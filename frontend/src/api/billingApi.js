import apiClient from './client.js';

export async function listCollectionPeriods(params = {}) {
  const response = await apiClient.get('/api/admin/collection-periods', { params });
  return response.data?.data;
}

export async function generateBillingPeriod(payload) {
  const response = await apiClient.post('/api/admin/collection-periods/generate', payload);
  return response.data?.data;
}

export async function listBills(params = {}) {
  const response = await apiClient.get('/api/admin/bills', { params });
  return response.data?.data;
}

export async function getBill(id) {
  const response = await apiClient.get(`/api/admin/bills/${id}`);
  return response.data?.data;
}

export async function cancelBill(id, reason) {
  const response = await apiClient.put(`/api/admin/bills/${id}/cancel`, { reason });
  return response.data?.data;
}
