/**
 * API client cho Payment (A2-02).
 * Tất cả lời gọi đi qua client.js (không gọi axios trực tiếp).
 */
import client from './client';

/**
 * Thu phí qua Invoice.
 * @param {number} invoiceId
 * @param {{ payerName: string, method: string, note?: string }} payload
 */
export function markInvoicePaid(invoiceId, payload) {
  return client
    .post(`/api/payments/invoices/${invoiceId}/mark-paid`, payload)
    .then((r) => r.data);
}

/**
 * Thu phí trực tiếp cho Bill lẻ (không thuộc Invoice active).
 * @param {number} billId
 * @param {{ payerName: string, method: string, note?: string }} payload
 */
export function markBillPaid(billId, payload) {
  return client
    .post(`/api/payments/bills/${billId}/mark-paid`, payload)
    .then((r) => r.data);
}
