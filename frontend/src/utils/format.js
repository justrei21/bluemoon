/**
 * Tiện ích format tiền VND và ngày tháng.
 */
import dayjs from 'dayjs';

/** Format số tiền VND, e.g. 1.200.000 đ */
export function formatVND(amount) {
  if (amount == null) return '—';
  return new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(amount);
}

/** Format ngày YYYY-MM-DD → DD/MM/YYYY */
export function formatDate(dateStr) {
  if (!dateStr) return '—';
  return dayjs(dateStr).format('DD/MM/YYYY');
}

/** Format ISO timestamp → DD/MM/YYYY HH:mm */
export function formatDateTime(ts) {
  if (!ts) return '—';
  return dayjs(ts).format('DD/MM/YYYY HH:mm');
}

/** Kỳ thu: { year, month } → "MM/YYYY" */
export function formatPeriod(year, month) {
  if (!year || !month) return '—';
  return `${String(month).padStart(2, '0')}/${year}`;
}

/** Map PaymentMethod enum → nhãn tiếng Việt */
export const PAYMENT_METHOD_LABELS = {
  CASH: 'Tiền mặt',
  BANK_TRANSFER: 'Chuyển khoản',
  SEPAY: 'SePay',
};

/** Map InvoiceStatus / BillStatus → màu Ant Design tag */
export const STATUS_COLORS = {
  UNPAID: 'orange',
  PAID: 'green',
  CANCELLED: 'red',
};
