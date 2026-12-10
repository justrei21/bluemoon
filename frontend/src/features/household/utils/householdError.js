import dayjs from 'dayjs';

export const HOUSEHOLD_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang cư trú (ACTIVE)' },
  ENDED: { color: 'default', label: 'Đã kết thúc (ENDED)' },
};

export const HOUSEHOLD_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang cư trú (ACTIVE)' },
  { value: 'ENDED', label: 'Đã kết thúc (ENDED)' },
];

export const GENDER_LABELS = {
  MALE: 'Nam',
  FEMALE: 'Nữ',
  OTHER: 'Khác',
};

export const GENDER_OPTIONS = [
  { value: 'MALE', label: 'Nam (MALE)' },
  { value: 'FEMALE', label: 'Nữ (FEMALE)' },
  { value: 'OTHER', label: 'Khác (OTHER)' },
];

export const RESIDENCE_TYPE_META = {
  PERMANENT: { color: 'blue', label: 'Thường trú (PERMANENT)' },
  TEMPORARY: { color: 'orange', label: 'Tạm trú (TEMPORARY)' },
};

export const RESIDENCE_TYPE_OPTIONS = [
  { value: 'PERMANENT', label: 'Thường trú (PERMANENT)' },
  { value: 'TEMPORARY', label: 'Tạm trú (TEMPORARY)' },
];

export const RESIDENT_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang cư trú' },
  MOVED_OUT: { color: 'default', label: 'Đã chuyển đi' },
  DECEASED: { color: 'red', label: 'Đã mất' },
  INACTIVE: { color: 'gold', label: 'Ngừng cư trú' },
};

export const ALLOWED_HOUSEHOLD_SORTS = new Set([
  'id',
  'code',
  'apartmentCode',
  'status',
  'startDate',
  'endDate',
  'createdAt',
  'updatedAt',
]);

export function formatIsoDateInput(value) {
  if (!value) {
    return '';
  }
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD') : '';
}

function translateHouseholdFieldError(rawMessage) {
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
  const maxMatch = rawMessage.match(/at most\s+(\d+)\s+characters/i);
  if (maxMatch) {
    return `Độ dài tối đa ${maxMatch[1]} ký tự.`;
  }
  return rawMessage;
}

export function parseHouseholdError(error) {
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
      fieldErrors[field] = translateHouseholdFieldError(msg);
    }
    return {
      code: 'VALIDATION_ERROR',
      status,
      message: 'Dữ liệu hộ gia đình chưa hợp lệ. Vui lòng kiểm tra các trường bên dưới.',
      fieldErrors,
    };
  }

  if (code === 'BUSINESS_RULE') {
    if (lower.includes('not_handed_over')) {
      const msg = 'Không thể lập hộ gia đình cho căn hộ Chưa bàn giao (NOT_HANDED_OVER).';
      return { code, status, message: msg, fieldErrors: { apartmentId: msg } };
    }
    if (lower.includes('startdate must not be after enddate')) {
      const msg = 'Ngày bắt đầu không được lớn hơn ngày kết thúc của hộ.';
      return { code, status, message: msg, fieldErrors: { startDate: msg } };
    }
    if (lower.includes('enddate must not be before startdate')) {
      const msg = 'Ngày kết thúc không được nhỏ hơn ngày bắt đầu của hộ.';
      return { code, status, message: msg, fieldErrors: { endDate: msg } };
    }
    if (lower.includes('effectivedate')) {
      const msg = 'Ngày hiệu lực đổi chủ hộ không được nhỏ hơn ngày bắt đầu của hộ.';
      return { code, status, message: msg, fieldErrors: { effectiveDate: msg } };
    }
    if (lower.includes('already the head')) {
      const msg = 'Nhân khẩu được chọn hiện đã là chủ hộ của hộ gia đình này.';
      return { code, status, message: msg, fieldErrors: { headResidentId: msg } };
    }
    if (lower.includes('belong to this household')) {
      const msg = 'Chủ hộ mới bắt buộc phải là thành viên thuộc chính hộ gia đình này.';
      return { code, status, message: msg, fieldErrors: { headResidentId: msg } };
    }
    if (lower.includes('must be active')) {
      const msg = 'Chủ hộ mới bắt buộc phải ở trạng thái Đang cư trú (ACTIVE).';
      return { code, status, message: msg, fieldErrors: { headResidentId: msg } };
    }
    if (lower.includes('sort')) {
      return { code, status, message: 'Tiêu chí sắp xếp không hợp lệ.', fieldErrors: {} };
    }
    return {
      code,
      status,
      message: 'Yêu cầu vi phạm quy tắc nghiệp vụ hộ gia đình.',
      fieldErrors: {},
    };
  }

  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('apartment')) {
      const msg = 'Không tìm thấy căn hộ đã chọn (hoặc căn hộ đã bị xóa).';
      return { code: 'NOT_FOUND', status, message: msg, fieldErrors: { apartmentId: msg } };
    }
    if (lower.includes('resident')) {
      const msg = 'Không tìm thấy nhân khẩu được chọn.';
      return { code: 'NOT_FOUND', status, message: msg, fieldErrors: { headResidentId: msg } };
    }
    return {
      code: 'NOT_FOUND',
      status,
      message: 'Không tìm thấy hộ gia đình yêu cầu.',
      fieldErrors: {},
    };
  }

  if (code === 'CONFLICT' || status === 409) {
    if (lower.includes('active household')) {
      const msg = 'Căn hộ này hiện đã có hộ gia đình đang cư trú (ACTIVE).';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { apartmentId: msg } };
    }
    if (lower.includes('household code')) {
      const msg = 'Mã hộ gia đình đã tồn tại. Vui lòng nhập mã hộ khác.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { code: 'Mã hộ gia đình đã tồn tại.' },
      };
    }
    if (lower.includes('identity number')) {
      const msg = 'Số giấy tờ / CCCD của chủ hộ đã tồn tại trên hệ thống.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { 'headResident.identityNumber': 'Số giấy tờ / CCCD đã tồn tại.' },
      };
    }
    if (lower.includes('already ended') || lower.includes('only active households')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Hộ gia đình đã kết thúc (ENDED) nên không thể thực hiện thao tác này.',
        fieldErrors: {},
      };
    }
    return {
      code: 'CONFLICT',
      status,
      message: 'Thao tác xung đột với dữ liệu hộ gia đình hiện tại.',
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
      message: 'Bạn không có quyền thực hiện thao tác quản trị hộ gia đình.',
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

export function applyHouseholdFormFieldErrors(form, fieldErrors) {
  if (!form || !fieldErrors || typeof fieldErrors !== 'object') {
    return;
  }
  const entries = Object.entries(fieldErrors);
  if (entries.length === 0) {
    return;
  }
  form.setFields(
    entries.map(([rawName, msg]) => ({
      name: rawName.includes('.') ? rawName.split('.') : rawName,
      errors: [msg],
    })),
  );
}
