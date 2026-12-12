import dayjs from 'dayjs';

export const VEHICLE_TYPE_META = {
  MOTORBIKE: { color: 'blue', label: 'Xe máy' },
  CAR: { color: 'purple', label: 'Ô tô' },
};

export const VEHICLE_TYPE_OPTIONS = [
  { value: 'MOTORBIKE', label: 'Xe máy' },
  { value: 'CAR', label: 'Ô tô' },
];

export const VEHICLE_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang hoạt động (ACTIVE)' },
  CANCELLED: { color: 'default', label: 'Đã hủy (CANCELLED)' },
};

export const VEHICLE_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang hoạt động (ACTIVE)' },
  { value: 'CANCELLED', label: 'Đã hủy (CANCELLED)' },
];

export const ALLOWED_VEHICLE_SORTS = new Set([
  'id',
  'plate',
  'type',
  'status',
  'registeredFrom',
  'registeredTo',
  'createdAt',
  'updatedAt',
  'apartmentCode',
  'householdCode',
]);

export function normalizePlateInput(value) {
  if (typeof value !== 'string') {
    return '';
  }
  return value.replace(/\s+/g, '').toUpperCase();
}

export function formatIsoDateInput(value) {
  if (!value) {
    return '';
  }
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD') : '';
}

function translateVehicleFieldError(rawMessage) {
  if (typeof rawMessage !== 'string' || !rawMessage.trim()) {
    return 'Giá trị không hợp lệ.';
  }
  const lower = rawMessage.toLowerCase();
  if (lower.includes('required') || lower.includes('must not be blank')) {
    return 'Trường này không được để trống.';
  }
  if (lower.includes('>= 1')) {
    return 'Giá trị phải là số nguyên dương (>= 1).';
  }
  if (lower.includes('between 3 and 20')) {
    return 'Biển số phải có độ dài từ 3 đến 20 ký tự.';
  }
  const maxMatch = rawMessage.match(/at most\s+(\d+)\s+characters/i);
  if (maxMatch) {
    return `Độ dài tối đa ${maxMatch[1]} ký tự.`;
  }
  return rawMessage;
}

export function parseVehicleError(error) {
  const response = error?.response;
  if (!response) {
    return {
      code: 'NETWORK_ERROR',
      status: null,
      message: 'Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng và thử lại.',
      fieldErrors: {},
    };
  }

  const status = response.status ?? null;
  const apiError = response.data?.error;
  const code = apiError?.code ?? null;
  const rawMessage = typeof apiError?.message === 'string' ? apiError.message : '';
  const lower = rawMessage.toLowerCase();
  const rawFields = apiError?.fields && typeof apiError.fields === 'object' ? apiError.fields : {};

  if (code === 'VALIDATION_ERROR' || (status === 400 && Object.keys(rawFields).length > 0)) {
    const fieldErrors = {};
    for (const [field, msg] of Object.entries(rawFields)) {
      fieldErrors[field] = translateVehicleFieldError(msg);
    }
    return {
      code: 'VALIDATION_ERROR',
      status,
      message: 'Dữ liệu phương tiện chưa hợp lệ. Vui lòng kiểm tra các trường bên dưới.',
      fieldErrors,
    };
  }

  if (code === 'BUSINESS_RULE') {
    if (lower.includes('plate must not be blank')) {
      const msg = 'Biển số phương tiện không được để trống.';
      return { code, status, message: msg, fieldErrors: { plate: msg } };
    }
    if (lower.includes('between 3 and 20')) {
      const msg = 'Biển số sau khi chuẩn hóa (bỏ khoảng trắng, viết hoa) phải dài từ 3 đến 20 ký tự.';
      return { code, status, message: msg, fieldErrors: { plate: msg } };
    }
    if (lower.includes('registeredfrom') && lower.includes('startdate')) {
      const msg = 'Ngày bắt đầu gửi xe không được trước ngày bắt đầu của hộ gia đình.';
      return { code, status, message: msg, fieldErrors: { registeredFrom: msg } };
    }
    if (lower.includes('registeredto') && lower.includes('registeredfrom')) {
      const msg = 'Ngày hủy đăng ký không được trước ngày bắt đầu gửi xe.';
      return { code, status, message: msg, fieldErrors: { registeredTo: msg } };
    }
    if (lower.includes('sort')) {
      return { code, status, message: 'Tiêu chí sắp xếp không hợp lệ.', fieldErrors: {} };
    }
    return {
      code,
      status,
      message: 'Yêu cầu vi phạm quy tắc nghiệp vụ phương tiện.',
      fieldErrors: {},
    };
  }

  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('household')) {
      const msg = 'Không tìm thấy hộ gia đình đã chọn.';
      return { code: 'NOT_FOUND', status, message: msg, fieldErrors: { householdId: msg } };
    }
    return {
      code: 'NOT_FOUND',
      status,
      message: 'Không tìm thấy phương tiện yêu cầu.',
      fieldErrors: {},
    };
  }

  if (code === 'CONFLICT' || status === 409) {
    if (lower.includes('only active households')) {
      const msg = 'Chỉ hộ gia đình đang cư trú (ACTIVE) mới được đăng ký phương tiện.';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { householdId: msg } };
    }
    if (lower.includes('already registered as active')) {
      const msg = 'Biển số này hiện đã có đăng ký đang hoạt động (ACTIVE). Vui lòng kiểm tra lại hoặc hủy đăng ký cũ trước.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { plate: 'Biển số đã có đăng ký đang hoạt động.' },
      };
    }
    if (lower.includes('already cancelled')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Phương tiện này đã được hủy đăng ký trước đó.',
        fieldErrors: {},
      };
    }
    return {
      code: 'CONFLICT',
      status,
      message: 'Thao tác xung đột với dữ liệu phương tiện hiện tại.',
      fieldErrors: {},
    };
  }

  if (code === 'BAD_REQUEST' || status === 400) {
    return { code: 'BAD_REQUEST', status, message: 'Dữ liệu gửi lên không hợp lệ.', fieldErrors: {} };
  }
  if (code === 'FORBIDDEN' || status === 403) {
    return {
      code: 'FORBIDDEN',
      status,
      message: 'Bạn không có quyền thực hiện thao tác quản trị phương tiện.',
      fieldErrors: {},
    };
  }
  return {
    code: code || 'INTERNAL_ERROR',
    status,
    message: 'Hệ thống đang gặp sự cố. Vui lòng thử lại sau.',
    fieldErrors: {},
  };
}

export function applyVehicleFormFieldErrors(form, fieldErrors) {
  if (!form || !fieldErrors || typeof fieldErrors !== 'object') {
    return;
  }
  const entries = Object.entries(fieldErrors);
  if (entries.length === 0) {
    return;
  }
  form.setFields(
    entries.map(([name, msg]) => ({
      name,
      errors: [msg],
    })),
  );
}
