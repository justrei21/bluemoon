import dayjs from 'dayjs';

export const GENDER_META = {
  MALE: { color: 'blue', label: 'Nam' },
  FEMALE: { color: 'magenta', label: 'Nữ' },
  OTHER: { color: 'default', label: 'Khác' },
};

export const GENDER_OPTIONS = [
  { value: 'MALE', label: 'Nam' },
  { value: 'FEMALE', label: 'Nữ' },
  { value: 'OTHER', label: 'Khác' },
];

export const RESIDENCE_TYPE_META = {
  PERMANENT: { color: 'geekblue', label: 'Thường trú' },
  TEMPORARY: { color: 'gold', label: 'Tạm trú' },
};

export const RESIDENCE_TYPE_OPTIONS = [
  { value: 'PERMANENT', label: 'Thường trú (PERMANENT)' },
  { value: 'TEMPORARY', label: 'Tạm trú (TEMPORARY)' },
];

export const RESIDENT_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang cư trú (ACTIVE)' },
  MOVED_OUT: { color: 'orange', label: 'Đã chuyển đi (MOVED_OUT)' },
  DECEASED: { color: 'red', label: 'Đã qua đời (DECEASED)' },
  INACTIVE: { color: 'default', label: 'Ngừng hoạt động (INACTIVE)' },
};

export const RESIDENT_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang cư trú (ACTIVE)' },
  { value: 'MOVED_OUT', label: 'Đã chuyển đi (MOVED_OUT)' },
  { value: 'DECEASED', label: 'Đã qua đời (DECEASED)' },
  { value: 'INACTIVE', label: 'Ngừng hoạt động (INACTIVE)' },
];

export const RESIDENCY_CHANGE_TYPE_META = {
  MOVE_IN: { color: 'green', label: 'Chuyển đến (MOVE_IN)' },
  MOVE_OUT: { color: 'orange', label: 'Chuyển đi (MOVE_OUT)' },
  TRANSFER: { color: 'blue', label: 'Chuyển hộ (TRANSFER)' },
  BIRTH: { color: 'cyan', label: 'Khai sinh (BIRTH)' },
  DEATH: { color: 'red', label: 'Khai tử (DEATH)' },
  HEAD_CHANGE: { color: 'purple', label: 'Đổi chủ hộ (HEAD_CHANGE)' },
  CORRECTION: { color: 'default', label: 'Hiệu đính (CORRECTION)' },
};

export const RESIDENCY_CHANGE_TYPE_OPTIONS = Object.entries(RESIDENCY_CHANGE_TYPE_META).map(
  ([value, meta]) => ({ value, label: meta.label }),
);

export const ALLOWED_RESIDENT_SORTS = new Set([
  'id', 'fullName', 'dateOfBirth', 'gender', 'identityNumber', 'residenceType',
  'status', 'createdAt', 'updatedAt', 'householdCode', 'apartmentCode',
]);

export const ALLOWED_CHANGE_SORTS = new Set(['id', 'effectiveDate', 'type', 'createdAt', 'residentName']);

export function formatIsoDateInput(value) {
  if (!value) {
    return '';
  }
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD') : '';
}

export function filterSelectOptionByLabel(input, option) {
  const query = String(input ?? '').trim().toLowerCase();
  if (!query) {
    return true;
  }
  return String(option?.label ?? '').toLowerCase().includes(query);
}

export function formatHouseholdOptionLabel(household) {
  if (!household) {
    return '';
  }
  const apt = household.apartmentCode || '—';
  const head = household.headResidentName ? ` - ${household.headResidentName}` : '';
  return `${household.code} (${apt}${head})`;
}

export function formatResidentOptionLabel(resident) {
  if (!resident) {
    return '';
  }
  const parts = [resident.householdCode, resident.apartmentCode].filter(Boolean).join(' / ');
  return parts ? `${resident.fullName} (${parts})` : resident.fullName;
}

function translateFieldError(rawMessage) {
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

const BUSINESS_RULE_TRANSLATIONS = [
  ['dateofbirth must not be in the future', 'Ngày sinh không được ở tương lai.', 'dateOfBirth'],
  ['dateofbirth must not be after effectivedate', 'Ngày sinh không được sau ngày hiệu lực.', 'dateOfBirth'],
  ['dateofbirth must not be after existing residency change', 'Ngày sinh không được sau ngày hiệu lực của các biến đổi đã ghi nhận.', 'dateOfBirth'],
  ['effectivedate must not be before resident dateofbirth', 'Ngày hiệu lực không được trước ngày sinh của nhân khẩu.', 'effectiveDate'],
  ['effectivedate must not be before target household startdate', 'Ngày hiệu lực không được trước ngày bắt đầu của hộ đích.', 'effectiveDate'],
  ['effectivedate must not be before household startdate', 'Ngày hiệu lực không được trước ngày bắt đầu của hộ gia đình.', 'effectiveDate'],
  ['todate must not be before fromdate', 'Đến ngày không được trước từ ngày.', 'toDate'],
  ['tohouseholdid is required', 'Vui lòng chọn hộ gia đình đích.', 'toHouseholdId'],
  ['tohouseholdid must not be provided', 'Loại biến đổi này không sử dụng trường hộ đích.', 'toHouseholdId'],
  ['cannot transfer resident to the same household', 'Hộ đích phải khác hộ gia đình hiện tại của nhân khẩu.', 'toHouseholdId'],
  ['cannot target a different household', 'Hộ đích không khớp hộ hiện tại.', 'toHouseholdId'],
  ['resident is already the head of this household', 'Nhân khẩu này hiện đã là chủ hộ của hộ gia đình.', 'residentId'],
  ['new head resident must be active', 'Chủ hộ mới phải đang ở trạng thái cư trú (ACTIVE).', 'residentId'],
  ['sort', 'Tiêu chí sắp xếp không hợp lệ.', null],
];

const CONFLICT_TRANSLATIONS = [
  ['identity number already exists', 'Số CCCD/CMND này đã tồn tại trong hệ thống.', 'identityNumber'],
  ['only active households can add residents', 'Chỉ hộ gia đình đang cư trú (ACTIVE) mới được thêm nhân khẩu.', 'householdId'],
  ['only active households can change head resident', 'Chỉ hộ gia đình đang cư trú (ACTIVE) mới được đổi chủ hộ.', null],
  ['target household must be active', 'Hộ gia đình đích phải đang ở trạng thái cư trú (ACTIVE).', 'toHouseholdId'],
  ['household must be active to record birth', 'Hộ gia đình phải đang cư trú (ACTIVE) để ghi nhận khai sinh.', null],
  ['cannot delete the head resident of an active household', 'Không thể xóa chủ hộ của hộ gia đình đang cư trú (ACTIVE). Hãy đổi chủ hộ hoặc kết thúc hộ trước.', null],
  ['head resident of an active household', 'Không thể thực hiện biến đổi này với chủ hộ của hộ đang cư trú (ACTIVE). Hãy đổi chủ hộ hoặc kết thúc hộ trước.', null],
  ['deceased resident cannot move in', 'Nhân khẩu đã qua đời (DECEASED) không thể chuyển đến.', null],
  ['cannot transfer a deceased resident', 'Không thể chuyển hộ đối với nhân khẩu đã qua đời (DECEASED).', null],
  ['already recorded as deceased', 'Nhân khẩu này đã được ghi nhận khai tử (DECEASED) trước đó.', null],
  ['already active; use transfer', 'Nhân khẩu đang cư trú (ACTIVE); hãy dùng biến đổi Chuyển hộ (TRANSFER).', 'type'],
  ['only active residents can be transferred', 'Chỉ nhân khẩu đang cư trú (ACTIVE) mới được chuyển hộ.', null],
  ['only active residents can move out', 'Chỉ nhân khẩu đang cư trú (ACTIVE) mới được ghi nhận chuyển đi.', null],
  ['only active residents can record birth', 'Chỉ nhân khẩu đang cư trú (ACTIVE) mới được ghi nhận khai sinh.', null],
  ['changed concurrently', 'Dữ liệu hộ gia đình của nhân khẩu vừa thay đổi đồng thời. Vui lòng thử lại.', null],
];

function matchTranslation(lower, rules, code, status, fallbackMessage) {
  for (const [needle, message, field] of rules) {
    if (lower.includes(needle)) {
      return { code, status, message, fieldErrors: field ? { [field]: message } : {} };
    }
  }
  return { code, status, message: fallbackMessage, fieldErrors: {} };
}

export function parseResidentError(error) {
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
      fieldErrors[field] = translateFieldError(msg);
    }
    return {
      code: 'VALIDATION_ERROR',
      status,
      message: 'Dữ liệu nhân khẩu chưa hợp lệ. Vui lòng kiểm tra các trường bên dưới.',
      fieldErrors,
    };
  }

  if (code === 'BUSINESS_RULE') {
    return matchTranslation(
      lower,
      BUSINESS_RULE_TRANSLATIONS,
      code,
      status,
      'Yêu cầu vi phạm quy tắc nghiệp vụ nhân khẩu.',
    );
  }

  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('household')) {
      const message = 'Không tìm thấy hộ gia đình đã chọn.';
      return { code: 'NOT_FOUND', status, message, fieldErrors: { householdId: message } };
    }
    return { code: 'NOT_FOUND', status, message: 'Không tìm thấy nhân khẩu yêu cầu.', fieldErrors: {} };
  }

  if (code === 'CONFLICT' || status === 409) {
    return matchTranslation(
      lower,
      CONFLICT_TRANSLATIONS,
      'CONFLICT',
      status,
      'Thao tác xung đột với dữ liệu nhân khẩu hiện tại.',
    );
  }

  if (code === 'BAD_REQUEST' || status === 400) {
    return { code: 'BAD_REQUEST', status, message: 'Dữ liệu gửi lên không hợp lệ.', fieldErrors: {} };
  }
  if (code === 'FORBIDDEN' || status === 403) {
    return {
      code: 'FORBIDDEN',
      status,
      message: 'Bạn không có quyền thực hiện thao tác quản trị nhân khẩu.',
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

export function applyResidentFormFieldErrors(form, fieldErrors) {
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
