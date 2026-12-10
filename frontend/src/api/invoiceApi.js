/**
 * API client cho Invoice (A2-01).
 * Tất cả lời gọi đi qua client.js (không gọi axios trực tiếp).
 */
import client from './client';

/** Lấy danh sách Bill UNPAID của 1 hộ (để chọn gom Invoice) */
export function getUnpaidBills(householdId) {
  return client.get('/api/bills', { params: { householdId } }).then((r) => r.data);
}

/** Tạo Invoice từ danh sách billIds của 1 hộ */
export function createInvoice(householdId, billIds) {
  return client.post('/api/invoices', { householdId, billIds }).then((r) => r.data);
}

/** Lấy chi tiết 1 Invoice */
export function getInvoice(id) {
  return client.get(`/api/invoices/${id}`).then((r) => r.data);
}

/** Lấy danh sách Invoice của 1 hộ */
export function getInvoicesByHousehold(householdId) {
  return client.get('/api/invoices', { params: { householdId } }).then((r) => r.data);
}

/** Hủy 1 Invoice UNPAID */
export function cancelInvoice(id, cancelReason) {
  return client.post(`/api/invoices/${id}/cancel`, { cancelReason }).then((r) => r.data);
}
