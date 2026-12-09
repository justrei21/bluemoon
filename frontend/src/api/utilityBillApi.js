import apiClient from './client.js';

export async function previewUtilityBillBatch(payload) {
  const response = await apiClient.post('/api/utility-bills/preview', payload);
  return response.data?.data;
}

export async function createUtilityBillBatch(payload) {
  const response = await apiClient.post('/api/utility-bills/batch', payload);
  return response.data?.data ?? [];
}

export async function createUtilityBill(payload) {
  const response = await apiClient.post('/api/utility-bills', payload);
  return response.data?.data;
}
