import apiClient from './client.js';

const APARTMENT_LIST_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'floorNumber',
  'type',
  'status',
  'keyword',
  'includeDeleted',
];

const MAX_APARTMENT_FETCH_PAGES = 10;
const APARTMENT_BATCH_SIZE = 100;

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

function cleanApartmentQueryParams(raw) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of APARTMENT_LIST_PARAM_KEYS) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    if (key === 'includeDeleted') {
      if (typeof value === 'boolean') {
        cleaned.includeDeleted = value;
      } else if (value === 'true' || value === 'false') {
        cleaned.includeDeleted = value === 'true';
      }
      continue;
    }
    if (key === 'floorNumber') {
      const floorNum = toPositiveNumberOrUndefined(value);
      if (floorNum !== undefined) {
        cleaned.floorNumber = floorNum;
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

export async function listFloors() {
  const response = await apiClient.get('/api/admin/floors');
  return response.data?.data;
}

export async function listApartments(params = {}) {
  const cleaned = cleanApartmentQueryParams(params);
  const response = await apiClient.get('/api/admin/apartments', { params: cleaned });
  return response.data?.data;
}

export async function listAllActiveApartments() {
  const allItems = [];
  let currentPage = 0;
  let totalPages = 1;

  while (currentPage < totalPages && currentPage < MAX_APARTMENT_FETCH_PAGES) {
    const pageData = await listApartments({
      page: currentPage,
      size: APARTMENT_BATCH_SIZE,
      includeDeleted: false,
      sort: 'code,asc',
    });
    const items = Array.isArray(pageData?.items) ? pageData.items : [];
    allItems.push(...items);
    const reportedTotalPages = Number(pageData?.totalPages);
    totalPages = Number.isFinite(reportedTotalPages) ? reportedTotalPages : 0;
    currentPage += 1;
  }

  return allItems;
}

export async function getApartmentById(id) {
  const response = await apiClient.get(`/api/admin/apartments/${id}`);
  return response.data?.data;
}

export async function createApartment(payload) {
  const body = {
    floorId: toPositiveNumberOrUndefined(payload?.floorId),
    code: String(payload?.code ?? '').trim(),
    area: toPositiveNumberOrUndefined(payload?.area),
    type: payload?.type,
    status: payload?.status,
  };
  const response = await apiClient.post('/api/admin/apartments', body);
  return response.data?.data;
}

export async function updateApartment(id, payload) {
  const body = {
    area: toPositiveNumberOrUndefined(payload?.area),
    type: payload?.type,
    status: payload?.status,
  };
  const response = await apiClient.put(`/api/admin/apartments/${id}`, body);
  return response.data?.data;
}

export async function deleteApartment(id) {
  const response = await apiClient.delete(`/api/admin/apartments/${id}`);
  return response.data?.data;
}

export async function restoreApartment(id) {
  const response = await apiClient.put(`/api/admin/apartments/${id}/restore`);
  return response.data?.data;
}
