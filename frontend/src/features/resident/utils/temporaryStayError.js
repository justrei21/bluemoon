import dayjs from 'dayjs';

export const TEMPORARY_STAY_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang hiệu lực (ACTIVE)' },
  ENDED: { color: 'default', label: 'Đã kết thúc (ENDED)' },
  CANCELLED: { color: 'red', label: 'Đã hủy (CANCELLED)' },
};

export const TEMPORARY_STAY_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang hiệu lực (ACTIVE)' },
  { value: 'ENDED', label: 'Đã kết thúc (ENDED)' },
  { value: 'CANCELLED', label: 'Đã hủy (CANCELLED)' },
];

export const GENDER_OPTIONS = [
  { value: 'MALE', label: 'Nam' },
  { value: 'FEMALE', label: 'Nữ' },
  { value: 'OTHER', label: 'Khác' },
];

export const ALLOWED_TEMP_RESIDENCE_SORTS = new Set([
  'id', 'fromDate', 'toDate', 'status', 'createdAt', 'updatedAt',
  'residentName', 'householdCode', 'apartmentCode',
]);

export const ALLOWED_TEMP_ABSENCE_SORTS = new Set([
  'id', 'fromDate', 'toDate', 'status', 'createdAt', 'updatedAt',
  'residentName', 'apartmentCode',
]);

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
  const start = household.startDate ? ` · từ ${household.startDate}` : '';
  return `${household.code} (${apt}${start})`;
}

export function formatResidentOptionLabel(resident) {
  if (!resident) {
    return '';
  }
  const parts = [resident.householdCode, resident.apartmentCode].filter(Boolean).join(' / ');
  return parts ? `${resident.fullName} (${parts})` : resident.fullName;
}

export function validateDateNotFuture(_, value) {
  if (value && dayjs(value).isAfter(dayjs(), 'day')) {
    return Promise.reject(new Error('Ngày sinh không được ở tương lai.'));
  }
  return Promise.resolve();
}

export function validateDateNotBefore(value, minDate, message) {
  if (value && minDate && dayjs(value).isBefore(dayjs(minDate), 'day')) {
    return Promise.reject(new Error(message));
  }
  return Promise.resolve();
}

export function validateRangeOrder(fromDate, toDate) {
  if (fromDate && toDate && dayjs(toDate).isBefore(dayjs(fromDate), 'day')) {
    return Promise.reject(new Error('Đến ngày không được trước từ ngày.'));
  }
  return Promise.resolve();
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

const BUSINESS_RULE_RULES = [
  ['todate must not be before fromdate', 'Đến ngày không được trước từ ngày.', 'toDate'],
  ['fullname is required', 'Vui lòng nhập họ và tên khi tạo nhân khẩu tạm trú mới.', 'fullName'],
  ['dateofbirth is required', 'Vui lòng chọn ngày sinh khi tạo nhân khẩu tạm trú mới.', 'dateOfBirth'],
  ['gender is required', 'Vui lòng chọn giới tính khi tạo nhân khẩu tạm trú mới.', 'gender'],
  ['dateofbirth must not be in the future', 'Ngày sinh không được ở tương lai.', 'dateOfBirth'],
  ['fromdate must not be before resident dateofbirth', 'Từ ngày không được trước ngày sinh của nhân khẩu.', 'fromDate'],
  ['fromdate must not be before household startdate', 'Từ ngày không được trước ngày bắt đầu của hộ gia đình.', 'fromDate'],
  ['effectivedate must not be before resident dateofbirth', 'Ngày hiệu lực không được trước ngày sinh của nhân khẩu.', 'effectiveDate'],
  ['effectivedate must not be before household startdate', 'Ngày hiệu lực không được trước ngày bắt đầu của hộ gia đình.', 'effectiveDate'],
  ['sort', 'Tiêu chí sắp xếp không hợp lệ.', null],
];

const CONFLICT_RULES = [
  ['identity number already exists', 'Số CCCD/CMND này đã tồn tại trong hệ thống.', 'identityNumber'],
  ['overlapping active temporary residence', 'Nhân khẩu này đã có đợt tạm trú đang hiệu lực (ACTIVE) bị chồng khoảng thời gian.', 'fromDate'],
  ['overlapping active temporary absence', 'Nhân khẩu này đã có đợt tạm vắng đang hiệu lực (ACTIVE) bị chồng khoảng thời gian.', 'fromDate'],
  ['only active households can register temporary residence', 'Chỉ hộ gia đình đang cư trú (ACTIVE) mới được đăng ký tạm trú.', 'householdId'],
  ['household must be active to convert resident to permanent', 'Hộ gia đình phải đang cư trú (ACTIVE) để chuyển sang thường trú.', null],
  ['resident household must be active to register temporary absence', 'Hộ gia đình của nhân khẩu phải đang cư trú (ACTIVE) mới được đăng ký tạm vắng.', 'residentId'],
  ['only temporary residents can register temporary residence', 'Chỉ nhân khẩu tạm trú (TEMPORARY) mới được đăng ký đợt tạm trú tiếp theo.', 'residentId'],
  ['only permanent residents can register temporary absence', 'Chỉ nhân khẩu thường trú (PERMANENT) mới được đăng ký tạm vắng.', 'residentId'],
  ['only active residents can register temporary absence', 'Chỉ nhân khẩu đang cư trú (ACTIVE) mới được đăng ký tạm vắng.', 'residentId'],
  ['cannot register temporary residence for a deceased resident', 'Không thể đăng ký tạm trú cho nhân khẩu đã qua đời (DECEASED).', 'residentId'],
  ['cannot convert a deceased resident', 'Không thể chuyển sang thường trú cho nhân khẩu đã qua đời (DECEASED).', null],
  ['cannot convert a deleted resident', 'Không thể chuyển sang thường trú vì hồ sơ nhân khẩu đã bị xóa mềm.', null],
  ['resident is already permanent', 'Nhân khẩu này hiện đã là thường trú (PERMANENT).', null],
  ['head resident of an active household', 'Không thể thực hiện thao tác này với chủ hộ của hộ đang cư trú (ACTIVE). Hãy đổi chủ hộ hoặc kết thúc hộ trước.', null],
  ['only active temporary residence can be ended', 'Chỉ đợt tạm trú đang hiệu lực (ACTIVE) mới có thể kết thúc.', null],
  ['only active temporary residence can be cancelled', 'Chỉ đợt tạm trú đang hiệu lực (ACTIVE) mới có thể hủy.', null],
  ['only active temporary residence can be converted', 'Chỉ đợt tạm trú đang hiệu lực (ACTIVE) mới có thể chuyển thường trú.', null],
  ['only active temporary absence can be ended', 'Chỉ đợt tạm vắng đang hiệu lực (ACTIVE) mới có thể kết thúc.', null],
  ['only active temporary absence can be cancelled', 'Chỉ đợt tạm vắng đang hiệu lực (ACTIVE) mới có thể hủy.', null],
  ['changed concurrently', 'Dữ liệu hộ gia đình của nhân khẩu vừa thay đổi đồng thời. Vui lòng thử lại.', null],
];

function matchRule(lower, rules, code, status, fallbackMessage) {
  for (const [needle, message, field] of rules) {
    if (lower.includes(needle)) {
      return { code, status, message, fieldErrors: field ? { [field]: message } : {} };
    }
  }
  return { code, status, message: fallbackMessage, fieldErrors: {} };
}

export function parseTemporaryStayError(error) {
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
      message: 'Dữ liệu chưa hợp lệ. Vui lòng kiểm tra các trường bên dưới.',
      fieldErrors,
    };
  }
  if (code === 'BUSINESS_RULE') {
    return matchRule(lower, BUSINESS_RULE_RULES, code, status, 'Yêu cầu vi phạm quy tắc nghiệp vụ tạm trú / tạm vắng.');
  }
  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('temporary residence')) {
      return { code: 'NOT_FOUND', status, message: 'Không tìm thấy đăng ký tạm trú yêu cầu.', fieldErrors: {} };
    }
    if (lower.includes('temporary absence')) {
      return { code: 'NOT_FOUND', status, message: 'Không tìm thấy đăng ký tạm vắng yêu cầu.', fieldErrors: {} };
    }
    if (lower.includes('household')) {
      const message = 'Không tìm thấy hộ gia đình đã chọn.';
      return { code: 'NOT_FOUND', status, message, fieldErrors: { householdId: message } };
    }
    return { code: 'NOT_FOUND', status, message: 'Không tìm thấy nhân khẩu đã chọn.', fieldErrors: { residentId: 'Không tìm thấy nhân khẩu đã chọn.' } };
  }
  if (code === 'CONFLICT' || status === 409) {
    return matchRule(lower, CONFLICT_RULES, 'CONFLICT', status, 'Thao tác xung đột với dữ liệu tạm trú / tạm vắng hiện tại.');
  }
  if (code === 'BAD_REQUEST' || status === 400) {
    return { code: 'BAD_REQUEST', status, message: 'Dữ liệu gửi lên không hợp lệ.', fieldErrors: {} };
  }
  if (code === 'FORBIDDEN' || status === 403) {
    return { code: 'FORBIDDEN', status, message: 'Bạn không có quyền quản trị tạm trú / tạm vắng.', fieldErrors: {} };
  }
  return { code: code || 'INTERNAL_ERROR', status, message: 'Hệ thống đang gặp sự cố. Vui lòng thử lại sau.', fieldErrors: {} };
}

export function applyTemporaryStayFormFieldErrors(form, fieldErrors) {
  if (!form || !fieldErrors || typeof fieldErrors !== 'object') {
    return;
  }
  const entries = Object.entries(fieldErrors);
  if (entries.length === 0) {
    return;
  }
  form.setFields(entries.map(([name, msg]) => ({ name, errors: [msg] })));
}
