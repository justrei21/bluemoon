export const COMPLAINT_STATUS_META = {
  OPEN: { color: 'orange', label: 'Mới gửi' },
  IN_PROGRESS: { color: 'blue', label: 'Đang xử lý' },
  RESOLVED: { color: 'green', label: 'Đã giải quyết' },
  CLOSED: { color: 'default', label: 'Đã đóng' },
};

export const COMPLAINT_CATEGORY_META = {
  FACILITY: 'Cơ sở vật chất',
  SECURITY: 'An ninh',
  HYGIENE: 'Vệ sinh',
  NOISE: 'Tiếng ồn',
  FEE: 'Phí dịch vụ',
  OTHER: 'Khác',
};

export const STATUS_OPTIONS = Object.entries(COMPLAINT_STATUS_META).map(([value, meta]) => ({
  value,
  label: meta.label,
}));

export const CATEGORY_OPTIONS = Object.entries(COMPLAINT_CATEGORY_META).map(([value, label]) => ({
  value,
  label,
}));

export function complaintErrorMessage(error, fallback) {
  return error?.response?.data?.error?.message || fallback;
}
