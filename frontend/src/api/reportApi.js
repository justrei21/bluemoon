/**
 * API client tải file báo cáo Excel/PDF (chỉ ADMIN — Phase 2 Nhóm 2).
 * Mọi lời gọi dùng `responseType: 'blob'` và trả về `{ blob, filename }`.
 */
import apiClient from './client.js';

export const REPORT_FORMATS = ['xlsx', 'pdf'];

function requireFormat(format) {
  if (!REPORT_FORMATS.includes(format)) {
    throw new Error('Định dạng báo cáo không hợp lệ');
  }
  return format;
}

function requireId(id) {
  if (!Number.isInteger(id) || id <= 0) {
    throw new Error('ID không hợp lệ');
  }
  return id;
}

/** Lấy tên file từ header Content-Disposition (hỗ trợ cả `filename*=UTF-8''...`). */
export function parseFilename(contentDisposition) {
  if (typeof contentDisposition !== 'string' || !contentDisposition) {
    return null;
  }
  const encoded = /filename\*\s*=\s*(?:UTF-8'')?([^;]+)/i.exec(contentDisposition);
  if (encoded) {
    try {
      return decodeURIComponent(encoded[1].trim().replace(/^"|"$/g, ''));
    } catch {
      // bỏ qua, thử dạng filename= thường
    }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(contentDisposition);
  return plain ? plain[1].trim() : null;
}

async function download(url, params, fallbackBaseName) {
  const response = await apiClient.get(url, { params, responseType: 'blob' });
  const header = response.headers?.['content-disposition'];
  const filename = parseFilename(header) || `${fallbackBaseName}.${params.format}`;
  return { blob: response.data, filename };
}

export function exportResidentsReport({ format, householdId, status } = {}) {
  const params = { format: requireFormat(format) };
  if (Number.isInteger(householdId) && householdId > 0) params.householdId = householdId;
  if (status) params.status = status;
  return download('/api/admin/reports/residents', params, 'danh-sach-nhan-khau');
}

export function exportTemporaryStaysReport({ format, fromDate, toDate } = {}) {
  const params = { format: requireFormat(format) };
  if (fromDate) params.fromDate = fromDate;
  if (toDate) params.toDate = toDate;
  return download('/api/admin/reports/temporary-stays', params, 'tam-tru-tam-vang');
}

export function exportInvoiceReceipt(invoiceId, format) {
  const id = requireId(invoiceId);
  return download(`/api/admin/reports/invoices/${id}/receipt`, { format: requireFormat(format) }, `bien-nhan-hoa-don-${id}`);
}

export function exportContributionLedger(contributionId, format) {
  const id = requireId(contributionId);
  return download(`/api/admin/reports/contributions/${id}/ledger`, { format: requireFormat(format) }, `so-thu-dong-gop-${id}`);
}

function isBlob(value) {
  return typeof Blob !== 'undefined' && value instanceof Blob;
}

function readBlobText(blob) {
  if (typeof blob.text === 'function') {
    return blob.text();
  }
  return new Promise((resolve, reject) => {
    const reader = new window.FileReader();
    reader.onload = () => resolve(String(reader.result ?? ''));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(blob);
  });
}

/**
 * Lỗi của request blob có body là Blob JSON; đọc ra message theo ErrorBody.
 */
export async function extractBlobErrorMessage(error, fallback) {
  const data = error?.response?.data;
  if (isBlob(data)) {
    try {
      const parsed = JSON.parse(await readBlobText(data));
      return parsed?.error?.message || fallback;
    } catch {
      return fallback;
    }
  }
  return data?.error?.message || fallback;
}
