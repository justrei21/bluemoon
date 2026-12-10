import dayjs from 'dayjs';

export const ALLOWED_AUDIT_SORTS = new Set([
  'id',
  'action',
  'entityType',
  'entityId',
  'createdAt',
]);

export const SUGGESTED_AUDIT_ACTIONS = [
  { value: 'USER_CREATE_ADMIN' },
  { value: 'USER_APPROVE' },
  { value: 'USER_REJECT' },
  { value: 'USER_LINK_RESIDENT' },
  { value: 'USER_LOCK' },
  { value: 'USER_UNLOCK' },
];

export const SUGGESTED_ENTITY_TYPES = [
  { value: 'USER' },
  { value: 'SYSTEM' },
];

export function createOptionalPositiveIntRule(label) {
  return {
    validator(_, value) {
      if (value === null || value === undefined || String(value).trim() === '') {
        return Promise.resolve();
      }
      const numeric = Number(value);
      if (!Number.isInteger(numeric) || numeric < 1) {
        return Promise.reject(new Error(`${label} phải là số nguyên dương (>= 1).`));
      }
      return Promise.resolve();
    },
  };
}

export function normalizeDayjsDate(raw) {
  if (!raw) {
    return null;
  }
  const parsed = dayjs.isDayjs(raw) ? raw : dayjs(raw, 'YYYY-MM-DD', true);
  return parsed.isValid() ? parsed : null;
}

export function parseAuditSortState(sortParam) {
  if (typeof sortParam !== 'string' || !sortParam.includes(',')) {
    return { field: 'createdAt', order: 'descend' };
  }
  const [field, dir] = sortParam.split(',');
  return { field, order: dir === 'asc' ? 'ascend' : 'descend' };
}

export function parseAuditApiError(error) {
  const response = error?.response;
  if (!response) {
    return 'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng và thử lại.';
  }

  const status = response.status ?? null;
  const apiError = response.data?.error;
  const code = apiError?.code ?? null;
  const rawMessage = typeof apiError?.message === 'string' ? apiError.message : '';
  const lower = rawMessage.toLowerCase();

  if (code === 'BUSINESS_RULE') {
    if (lower.includes('todate') || lower.includes('before')) {
      return 'Ngày kết thúc không được nhỏ hơn ngày bắt đầu.';
    }
    if (lower.includes('sort')) {
      return 'Tiêu chí sắp xếp không hợp lệ.';
    }
    return 'Bộ lọc tra cứu không hợp lệ. Vui lòng kiểm tra lại.';
  }

  if (code === 'VALIDATION_ERROR' || code === 'BAD_REQUEST' || status === 400) {
    return 'Tham số tra cứu không hợp lệ. Vui lòng kiểm tra lại.';
  }

  if (code === 'FORBIDDEN' || status === 403) {
    return 'Bạn không có quyền truy cập nhật ký hệ thống.';
  }

  return 'Hệ thống đang gặp sự cố. Vui lòng thử lại sau.';
}
