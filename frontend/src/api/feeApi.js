import apiClient from './client.js';

export async function listFeeTypes() {
  const response = await apiClient.get('/api/fee-units/types');
  return response.data?.data ?? [];
}

export async function listFeeRates(params = {}) {
  const response = await apiClient.get('/api/fee-units/rates', { params });
  return response.data?.data;
}

export async function createFeeRate(payload) {
  const response = await apiClient.post('/api/fee-units/rates', payload);
  return response.data?.data;
}
