export const STATUS_META = {
  UNPAID: { color: 'orange', label: 'Chưa thanh toán' },
  PAID: { color: 'green', label: 'Đã thanh toán' },
  CANCELLED: { color: 'default', label: 'Đã hủy' },
  PENDING: { color: 'gold', label: 'Chờ chuyển khoản' },
  ACTIVE: { color: 'blue', label: 'Đang mở' },
  CLOSED: { color: 'default', label: 'Đã đóng' },
};

export const FEE_TYPE_LABELS = {
  SERVICE: 'Phí dịch vụ',
  MANAGEMENT: 'Phí quản lý',
  PARKING_MOTORBIKE: 'Gửi xe máy',
  PARKING_CAR: 'Gửi ô tô',
  ELECTRICITY: 'Tiền điện',
  WATER: 'Tiền nước',
  INTERNET: 'Internet',
};

export const PAYMENT_METHOD_LABELS = {
  CASH: 'Tiền mặt',
  BANK_TRANSFER: 'Chuyển khoản',
  SEPAY: 'Chuyển khoản QR (SePay)',
};

export function statusMeta(status) {
  return STATUS_META[status] ?? { color: 'default', label: status ?? '—' };
}

export function feeTypeLabel(code, fallbackName) {
  return fallbackName || FEE_TYPE_LABELS[code] || code || '—';
}

export function apiErrorMessage(error, fallback) {
  return error?.response?.data?.error?.message || fallback;
}

/** Khóa idempotency cho mỗi lần mở form đóng góp, tránh tạo trùng khi bấm nhiều lần. */
export function newIdempotencyKey() {
  if (typeof globalThis.crypto?.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
}
