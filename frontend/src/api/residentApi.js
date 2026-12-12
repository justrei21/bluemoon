import apiClient from './client.js';
import { listApartments } from './apartmentApi.js';
import { listHouseholds } from './householdApi.js';

const RESIDENT_LIST_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'keyword',
  'identityNumber',
  'householdId',
  'apartmentCode',
  'residenceType',
  'status',
];

const RESIDENCY_CHANGE_LIST_PARAM_KEYS = [
  'page',
  'size',
  'sort',
  'residentId',
  'householdId',
  'apartmentId',
  'type',
  'fromDate',
  'toDate',
];

const POSITIVE_INT_PARAM_KEYS = new Set(['householdId', 'residentId', 'apartmentId']);
const TYPES_REQUIRING_TO_HOUSEHOLD = new Set(['MOVE_IN', 'TRANSFER']);
const MAX_FETCH_PAGES = 10;
const BATCH_SIZE = 100;

function trimText(val) {
  return typeof val === 'string' ? val.trim() : val;
}

function trimToNull(val) {
  if (val === null || val === undefined) {
    return null;
  }
  const trimmed = String(val).trim();
  return trimmed ? trimmed : null;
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
    if (POSITIVE_INT_PARAM_KEYS.has(key)) {
      const parsedId = toPositiveIntegerOrUndefined(value);
      if (parsedId !== undefined) {
        cleaned[key] = parsedId;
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

export async function listResidents(params = {}) {
  const cleaned = cleanQueryParams(params, RESIDENT_LIST_PARAM_KEYS);
  const response = await apiClient.get('/api/admin/residents', { params: cleaned });
  return response.data?.data;
}

export async function getResidentById(id) {
  const response = await apiClient.get(`/api/admin/residents/${id}`);
  return response.data?.data;
}

export async function createResident(payload) {
  const body = {
    householdId: toPositiveIntegerOrUndefined(payload?.householdId),
    fullName: trimText(payload?.fullName),
    dateOfBirth: trimText(payload?.dateOfBirth),
    gender: payload?.gender,
    identityNumber: trimToNull(payload?.identityNumber),
    phone: trimToNull(payload?.phone),
    relationshipToHead: trimText(payload?.relationshipToHead),
    residenceType: payload?.residenceType,
    effectiveDate: trimText(payload?.effectiveDate),
    reason: trimToNull(payload?.reason),
  };
  const response = await apiClient.post('/api/admin/residents', body);
  return response.data?.data;
}

export async function updateResident(id, payload) {
  const body = {
    fullName: trimText(payload?.fullName),
    dateOfBirth: trimText(payload?.dateOfBirth),
    gender: payload?.gender,
    identityNumber: trimToNull(payload?.identityNumber),
    phone: trimToNull(payload?.phone),
    relationshipToHead: trimText(payload?.relationshipToHead),
    residenceType: payload?.residenceType,
  };
  const response = await apiClient.put(`/api/admin/residents/${id}`, body);
  return response.data?.data;
}

export async function deleteResident(id) {
  const response = await apiClient.delete(`/api/admin/residents/${id}`);
  return response.data?.data ?? null;
}

export async function listResidencyChanges(params = {}) {
  const cleaned = cleanQueryParams(params, RESIDENCY_CHANGE_LIST_PARAM_KEYS);
  const response = await apiClient.get('/api/admin/residency-changes', { params: cleaned });
  return response.data?.data;
}

export async function recordResidencyChange(payload) {
  const type = payload?.type;
  const toHouseholdId = TYPES_REQUIRING_TO_HOUSEHOLD.has(type)
    ? (toPositiveIntegerOrUndefined(payload?.toHouseholdId) ?? null)
    : null;
  const body = {
    residentId: toPositiveIntegerOrUndefined(payload?.residentId),
    type,
    toHouseholdId,
    relationshipToHead: trimToNull(payload?.relationshipToHead),
    effectiveDate: trimText(payload?.effectiveDate),
    reason: trimToNull(payload?.reason),
  };
  const response = await apiClient.post('/api/admin/residency-changes', body);
  return response.data?.data;
}

async function fetchAllPages(fetchPage, extraParams = {}) {
  const allItems = [];
  for (let currentPage = 0; currentPage < MAX_FETCH_PAGES; currentPage += 1) {
    const pageData = await fetchPage({
      ...extraParams,
      page: currentPage,
      size: BATCH_SIZE,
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

export function listAllHouseholds() {
  return fetchAllPages(listHouseholds, { sort: 'code,asc' });
}

export function listAllApartments() {
  return fetchAllPages(listApartments, { includeDeleted: false, sort: 'code,asc' });
}

export function listAllResidents() {
  return fetchAllPages(listResidents, { sort: 'fullName,asc' });
}
