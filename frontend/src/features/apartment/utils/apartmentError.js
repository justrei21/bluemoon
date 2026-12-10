const areaNumberFormatter = new Intl.NumberFormat('vi-VN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

export const FLOOR_TYPE_LABELS = {
  KIOT: 'Kiot thương mại (KIOT)',
  PODIUM: 'Khối đế kỹ thuật (PODIUM)',
  RESIDENTIAL: 'Tầng căn hộ (RESIDENTIAL)',
  PENTHOUSE: 'Tầng Penthouse (PENTHOUSE)',
};

export const FLOOR_TYPE_TO_APARTMENT_TYPE = {
  KIOT: 'KIOT',
  RESIDENTIAL: 'STANDARD',
  PENTHOUSE: 'PENTHOUSE',
};

export const APARTMENT_TYPE_META = {
  KIOT: { color: 'purple', label: 'Kiot (KIOT)' },
  STANDARD: { color: 'geekblue', label: 'Tiêu chuẩn (STANDARD)' },
  PENTHOUSE: { color: 'gold', label: 'Penthouse (PENTHOUSE)' },
};

export const APARTMENT_TYPE_OPTIONS = [
  { value: 'KIOT', label: 'Kiot (KIOT)' },
  { value: 'STANDARD', label: 'Tiêu chuẩn (STANDARD)' },
  { value: 'PENTHOUSE', label: 'Penthouse (PENTHOUSE)' },
];

export const APARTMENT_STATUS_META = {
  NOT_HANDED_OVER: { color: 'default', label: 'Chưa bàn giao (NOT_HANDED_OVER)' },
  VACANT: { color: 'cyan', label: 'Đang trống (VACANT)' },
  OCCUPIED: { color: 'green', label: 'Đang có hộ ở (OCCUPIED)' },
};

export const APARTMENT_STATUS_OPTIONS = [
  { value: 'NOT_HANDED_OVER', label: 'Chưa bàn giao (NOT_HANDED_OVER)' },
  { value: 'VACANT', label: 'Đang trống (VACANT)' },
  { value: 'OCCUPIED', label: 'Đang có hộ ở (OCCUPIED)' },
];

export const ALLOWED_APARTMENT_SORTS = new Set([
  'id',
  'floorNumber',
  'code',
  'area',
  'type',
  'status',
  'createdAt',
  'updatedAt',
]);

export function formatAreaM2(value) {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  const numeric = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(numeric) ? `${areaNumberFormatter.format(numeric)} m²` : '—';
}

function translateApartmentFieldError(rawMessage) {
  if (typeof rawMessage !== 'string' || !rawMessage.trim()) {
    return 'Giá trị không hợp lệ.';
  }
  const lower = rawMessage.toLowerCase();
  if (lower.includes('required') || lower.includes('must not be blank')) {
    return 'Trường này không được để trống.';
  }
  if (lower.includes('greater than 0')) {
    return 'Diện tích phải lớn hơn 0 m².';
  }
  if (lower.includes('integer digits')) {
    return 'Diện tích tối đa 13 chữ số nguyên và 2 chữ số thập phân.';
  }
  const maxMatch = rawMessage.match(/at most\s+(\d+)\s+characters/i);
  if (maxMatch) {
    return `Độ dài tối đa ${maxMatch[1]} ký tự.`;
  }
  return rawMessage;
}

export function parseApartmentError(error) {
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
      fieldErrors[field] = translateApartmentFieldError(msg);
    }
    return {
      code: 'VALIDATION_ERROR',
      status,
      message: 'Dữ liệu căn hộ chưa hợp lệ. Vui lòng kiểm tra lại các trường bên dưới.',
      fieldErrors,
    };
  }

  if (code === 'BUSINESS_RULE') {
    if (lower.includes('podium')) {
      const msg = 'Tầng khối đế (PODIUM) không được phép chứa căn hộ.';
      return { code, status, message: msg, fieldErrors: { floorId: msg } };
    }
    if (lower.includes('not compatible') || lower.includes('floor type')) {
      const msg = 'Loại căn hộ không tương thích với loại tầng đã chọn.';
      return { code, status, message: msg, fieldErrors: { type: msg } };
    }
    if (lower.includes('area')) {
      const msg = 'Diện tích căn hộ phải lớn hơn 0 m².';
      return { code, status, message: msg, fieldErrors: { area: msg } };
    }
    if (lower.includes('not deleted')) {
      return {
        code,
        status,
        message: 'Căn hộ hiện chưa ở trạng thái đã xóa nên không thể khôi phục.',
        fieldErrors: {},
      };
    }
    if (lower.includes('sort')) {
      return { code, status, message: 'Tiêu chí sắp xếp không hợp lệ.', fieldErrors: {} };
    }
    return {
      code,
      status,
      message: 'Yêu cầu vi phạm quy tắc nghiệp vụ căn hộ. Vui lòng kiểm tra lại.',
      fieldErrors: {},
    };
  }

  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('floor')) {
      const msg = 'Không tìm thấy tầng đã chọn.';
      return { code: 'NOT_FOUND', status, message: msg, fieldErrors: { floorId: msg } };
    }
    if (lower.includes('apartment')) {
      return {
        code: 'NOT_FOUND',
        status,
        message: 'Không tìm thấy căn hộ yêu cầu (hoặc căn hộ đã bị xóa).',
        fieldErrors: {},
      };
    }
    return { code: 'NOT_FOUND', status, message: 'Không tìm thấy dữ liệu yêu cầu.', fieldErrors: {} };
  }

  if (code === 'CONFLICT' || status === 409) {
    if (lower.includes('code')) {
      const msg = 'Mã căn hộ đã tồn tại (kể cả căn hộ đã xóa mềm). Vui lòng dùng mã khác hoặc khôi phục căn cũ.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { code: 'Mã căn hộ đã tồn tại.' },
      };
    }
    if (lower.includes('change status') || (lower.includes('status') && lower.includes('active household'))) {
      const msg = 'Không thể đổi trạng thái sang Trống hoặc Chưa bàn giao khi căn hộ đang có hộ cư trú (ACTIVE).';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { status: msg } };
    }
    if (lower.includes('delete') && lower.includes('active household')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Không thể xóa mềm căn hộ đang có hộ gia đình cư trú (ACTIVE).',
        fieldErrors: {},
      };
    }
    return {
      code: 'CONFLICT',
      status,
      message: 'Thao tác xung đột với trạng thái căn hộ hiện tại.',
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
      message: 'Bạn không có quyền thực hiện thao tác quản trị căn hộ.',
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

export function applyApartmentFormFieldErrors(form, fieldErrors) {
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
