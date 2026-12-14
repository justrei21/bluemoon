/**
 * API client cho Đối soát giao dịch SePay (chỉ ADMIN — Phase 2 Nhóm 2).
 */
import apiClient from './client.js';

const EMPTY_PAGE = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };
const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

function requireId(id) {
  if (!Number.isInteger(id) || id <= 0) {
    throw new Error('ID giao dịch không hợp lệ');
  }
  return id;
}

function buildParams({ page, size, status, fromDate, toDate } = {}) {
  const params = {};
  if (Number.isInteger(page) && page >= 0) params.page = page;
  if (Number.isInteger(size) && size > 0) params.size = size;
  if (status) params.status = status;
  if (typeof fromDate === 'string' && DATE_PATTERN.test(fromDate)) params.fromDate = fromDate;
  if (typeof toDate === 'string' && DATE_PATTERN.test(toDate)) params.toDate = toDate;
  return params;
}

export async function listBankTransactions(filters) {
  const response = await apiClient.get('/api/admin/reconciliation/transactions', {
    params: buildParams(filters),
  });
  return response.data?.data ?? EMPTY_PAGE;
}

/**
 * @param {number} id
 * @param {{ targetType: 'BILL'|'INVOICE'|'CONTRIBUTION', targetId: number, reviewNote: string }} payload
 */
export async function resolveBankTransaction(id, { targetType, targetId, reviewNote }) {
  const response = await apiClient.post(
    `/api/admin/reconciliation/transactions/${requireId(id)}/resolve`,
    { targetType, targetId, reviewNote },
  );
  return response.data?.data ?? null;
}

/**
 * @param {number} id
 * @param {{ reviewNote: string }} payload
 */
export async function ignoreBankTransaction(id, { reviewNote }) {
  const response = await apiClient.post(
    `/api/admin/reconciliation/transactions/${requireId(id)}/ignore`,
    { reviewNote },
  );
  return response.data?.data ?? null;
}
