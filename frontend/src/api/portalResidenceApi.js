import apiClient from './client.js';

export async function getMyPortalApartment() {
  const response = await apiClient.get('/api/portal/apartment');
  return response.data?.data ?? null;
}

export async function listMyPortalResidents() {
  const response = await apiClient.get('/api/portal/residents');
  return response.data?.data ?? [];
}

export async function listMyPortalVehicles() {
  const response = await apiClient.get('/api/portal/vehicles');
  return response.data?.data ?? [];
}

export async function listMyPortalTemporaryStays() {
  const response = await apiClient.get('/api/portal/temporary-stays');
  return response.data?.data ?? { temporaryResidences: [], temporaryAbsences: [] };
}
