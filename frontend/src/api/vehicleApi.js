import apiClient from './client.js';
import { listHouseholds } from './householdApi.js';

const VEHICLE_LIST_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'householdId',
  'apartmentCode',
  'type',
  'status',
  'plate',
];

const MAX_HOUSEHOLD_FETCH_PAGES = 10;
const HOUSEHOLD_BATCH_SIZE = 100;

function trimText(val) {
  return typeof val === 'string' ? val.trim() : val;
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

function cleanVehicleQueryParams(raw) {
  const cleaned = {};
  if (!raw || typeof raw !== 'object') {
    return cleaned;
  }
  for (const key of VEHICLE_LIST_PARAM_KEYS) {
    const value = raw[key];
    if (value === undefined || value === null) {
      continue;
    }
    if (key === 'householdId') {
      const householdId = toPositiveIntegerOrUndefined(value);
      if (householdId !== undefined) {
        cleaned.householdId = householdId;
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

export async function listVehicles(params = {}) {
  const cleaned = cleanVehicleQueryParams(params);
  const response = await apiClient.get('/api/admin/vehicles', { params: cleaned });
  return response.data?.data;
}

export async function getVehicleById(id) {
  const response = await apiClient.get(`/api/admin/vehicles/${id}`);
  return response.data?.data;
}

export async function registerVehicle(payload) {
  const body = {
    householdId: toPositiveIntegerOrUndefined(payload?.householdId),
    plate: String(payload?.plate ?? '').trim(),
    type: payload?.type,
    registeredFrom: trimText(payload?.registeredFrom),
  };
  const response = await apiClient.post('/api/admin/vehicles', body);
  return response.data?.data;
}

export async function cancelVehicle(id, payload) {
  const body = {
    registeredTo: trimText(payload?.registeredTo),
  };
  const response = await apiClient.put(`/api/admin/vehicles/${id}/cancel`, body);
  return response.data?.data;
}

export async function listAllHouseholds() {
  const allItems = [];
  for (let currentPage = 0; currentPage < MAX_HOUSEHOLD_FETCH_PAGES; currentPage += 1) {
    const pageData = await listHouseholds({
      page: currentPage,
      size: HOUSEHOLD_BATCH_SIZE,
      sort: 'code,asc',
    });
    const items = Array.isArray(pageData?.items)
      ? pageData.items
      : Array.isArray(pageData?.content)
        ? pageData.content
        : [];
    if (items.length === 0) {
      break;
    }
    allItems.push(...items);
    const reportedTotalPages = Number(pageData?.totalPages);
    if (!Number.isFinite(reportedTotalPages) || reportedTotalPages <= 1) {
      break;
    }
    if (currentPage + 1 >= reportedTotalPages) {
      break;
    }
  }
  return allItems;
}
