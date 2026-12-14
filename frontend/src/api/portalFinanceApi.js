/**
 * API client cho Portal Tài chính + tạo QR SePay (Phase 2 — Nhóm 2).
 * Chỉ gọi các endpoint `/api/portal/**` có trong docs/openapi.yaml, đi qua apiClient dùng chung.
 * Danh tính hộ do server xác định qua PortalContextService; FE không gửi householdId.
 */
import apiClient from './client.js';

const EMPTY_PAGE = { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 };

function isPositiveInteger(value) {
  return Number.isInteger(value) && value > 0;
}

function requireId(id) {
  const numeric = typeof id === 'string' && id.trim() !== '' ? Number(id) : id;
  if (!isPositiveInteger(numeric)) {
    throw new Error('ID không hợp lệ');
  }
  return numeric;
}

function buildBillParams({ page, size, status, year, month } = {}) {
  const params = {};
  if (Number.isInteger(page) && page >= 0) params.page = page;
  if (isPositiveInteger(size)) params.size = size;
  if (status) params.status = status;
  if (isPositiveInteger(year)) params.year = year;
  if (isPositiveInteger(month)) params.month = month;
  return params;
}

export async function getMyBillingSummary() {
  const response = await apiClient.get('/api/portal/billing-summary');
  return response.data?.data ?? null;
}

export async function listMyBills(filters) {
  const response = await apiClient.get('/api/portal/bills', { params: buildBillParams(filters) });
  return response.data?.data ?? EMPTY_PAGE;
}

export async function getMyBill(id) {
  const response = await apiClient.get(`/api/portal/bills/${requireId(id)}`);
  return response.data?.data ?? null;
}

export async function listMyInvoices() {
  const response = await apiClient.get('/api/portal/invoices');
  return response.data?.data ?? [];
}

export async function getMyInvoice(id) {
  const response = await apiClient.get(`/api/portal/invoices/${requireId(id)}`);
  return response.data?.data ?? null;
}

export async function listMyPayments() {
  const response = await apiClient.get('/api/portal/payments');
  return response.data?.data ?? [];
}

export async function listPortalContributions() {
  const response = await apiClient.get('/api/portal/contributions');
  return response.data?.data ?? [];
}

export async function listMyContributions() {
  const response = await apiClient.get('/api/portal/my-contributions');
  return response.data?.data ?? [];
}

export async function createBillQr(billId) {
  const response = await apiClient.post(`/api/portal/bills/${requireId(billId)}/qr`);
  return response.data?.data ?? null;
}

export async function createInvoiceQr(invoiceId) {
  const response = await apiClient.post(`/api/portal/invoices/${requireId(invoiceId)}/qr`);
  return response.data?.data ?? null;
}

/**
 * Tạo khoản đóng góp PENDING + QR. Chỉ gửi các trường whitelist của PortalContributionQrRequest.
 * @param {number} contributionId
 * @param {{ amount: number, payerName?: string, idempotencyKey?: string }} payload
 */
export async function createContributionQr(contributionId, { amount, payerName, idempotencyKey } = {}) {
  const body = { amount };
  if (typeof payerName === 'string' && payerName.trim()) body.payerName = payerName.trim();
  if (typeof idempotencyKey === 'string' && idempotencyKey) body.idempotencyKey = idempotencyKey;
  const response = await apiClient.post(`/api/portal/contributions/${requireId(contributionId)}/qr`, body);
  return response.data?.data ?? null;
}
