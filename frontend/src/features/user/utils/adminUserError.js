export const USER_STATUS_META = {
  PENDING: { color: 'gold', label: 'Chờ duyệt (PENDING)' },
  ACTIVE: { color: 'green', label: 'Đang hoạt động (ACTIVE)' },
  LOCKED: { color: 'red', label: 'Đã khóa (LOCKED)' },
  REJECTED: { color: 'default', label: 'Đã từ chối (REJECTED)' },
};

export const USER_STATUS_OPTIONS = [
  { value: 'PENDING', label: 'Chờ duyệt (PENDING)' },
  { value: 'ACTIVE', label: 'Đang hoạt động (ACTIVE)' },
  { value: 'LOCKED', label: 'Đã khóa (LOCKED)' },
  { value: 'REJECTED', label: 'Đã từ chối (REJECTED)' },
];

export const USER_ROLE_META = {
  ADMIN: { color: 'blue', label: 'Ban quản trị (ADMIN)' },
  USER: { color: 'cyan', label: 'Cư dân (USER)' },
};

export const USER_ROLE_OPTIONS = [
  { value: 'ADMIN', label: 'Ban quản trị (ADMIN)' },
  { value: 'USER', label: 'Cư dân (USER)' },
];

export const ALLOWED_USER_SORTS = new Set([
  'id',
  'username',
  'fullName',
  'email',
  'role',
  'status',
  'createdAt',
  'updatedAt',
]);

function translateFieldValidationMessage(rawMessage) {
  if (typeof rawMessage !== 'string' || !rawMessage.trim()) {
    return 'Giá trị không hợp lệ.';
  }
  const lower = rawMessage.toLowerCase();
  if (lower.includes('must not be blank') || lower.includes('must not be empty')) {
    return 'Trường này không được để trống.';
  }
  if (lower.includes('well-formed email')) {
    return 'Email không đúng định dạng.';
  }
  const sizeMatch = rawMessage.match(/between\s+(\d+)\s+and\s+(\d+)/i);
  if (sizeMatch) {
    return `Độ dài phải từ ${sizeMatch[1]} đến ${sizeMatch[2]} ký tự.`;
  }
  if (lower.includes('greater than or equal to 1') || lower.includes('must be >= 1')) {
    return 'Giá trị phải là số nguyên dương (>= 1).';
  }
  return rawMessage;
}

export function parseAdminUserError(error) {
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
  const rawFields =
    apiError?.fields && typeof apiError.fields === 'object' ? apiError.fields : {};

  if (code === 'VALIDATION_ERROR' || (status === 400 && Object.keys(rawFields).length > 0)) {
    const fieldErrors = {};
    for (const [field, msg] of Object.entries(rawFields)) {
      fieldErrors[field] = translateFieldValidationMessage(msg);
    }
    return {
      code: 'VALIDATION_ERROR',
      status,
      message: 'Dữ liệu nhập chưa hợp lệ. Vui lòng kiểm tra lại các trường bên dưới.',
      fieldErrors,
    };
  }

  if (code === 'BUSINESS_RULE') {
    if (lower.includes('cannot lock your own')) {
      return {
        code,
        status,
        message: 'Bạn không thể tự khóa tài khoản của chính mình.',
        fieldErrors: {},
      };
    }
    if (lower.includes('last active admin')) {
      return {
        code,
        status,
        message: 'Không thể khóa tài khoản Ban quản trị (ADMIN) đang hoạt động cuối cùng.',
        fieldErrors: {},
      };
    }
    if (lower.includes('resident must be active')) {
      const msg = 'Nhân khẩu phải ở trạng thái Đang cư trú (ACTIVE) mới có thể liên kết tài khoản.';
      return { code, status, message: msg, fieldErrors: { residentId: msg } };
    }
    if (lower.includes('sort')) {
      return { code, status, message: 'Tiêu chí sắp xếp không hợp lệ.', fieldErrors: {} };
    }
    return {
      code,
      status,
      message: 'Yêu cầu vi phạm quy tắc nghiệp vụ. Vui lòng kiểm tra lại.',
      fieldErrors: {},
    };
  }

  if (code === 'NOT_FOUND' || status === 404) {
    if (lower.includes('resident')) {
      const msg = 'Không tìm thấy nhân khẩu (hoặc nhân khẩu đã bị xóa).';
      return { code: 'NOT_FOUND', status, message: msg, fieldErrors: { residentId: msg } };
    }
    if (lower.includes('user')) {
      return {
        code: 'NOT_FOUND',
        status,
        message: 'Không tìm thấy tài khoản yêu cầu.',
        fieldErrors: {},
      };
    }
    return { code: 'NOT_FOUND', status, message: 'Không tìm thấy dữ liệu yêu cầu.', fieldErrors: {} };
  }

  if (code === 'CONFLICT' || status === 409) {
    if (lower.includes('username')) {
      const msg = 'Tên đăng nhập đã tồn tại. Vui lòng chọn tên đăng nhập khác.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { username: 'Tên đăng nhập đã tồn tại.' },
      };
    }
    if (lower.includes('email')) {
      const msg = 'Email đã được sử dụng bởi tài khoản khác.';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { email: msg } };
    }
    if (lower.includes('already linked') || lower.includes('resident')) {
      const msg = 'Nhân khẩu này đã được liên kết với một tài khoản khác.';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { residentId: msg } };
    }
    if (lower.includes('only pending') && lower.includes('approved')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Chỉ tài khoản ở trạng thái Chờ duyệt (PENDING) mới có thể duyệt.',
        fieldErrors: {},
      };
    }
    if (lower.includes('only pending') && lower.includes('rejected')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Chỉ tài khoản ở trạng thái Chờ duyệt (PENDING) mới có thể từ chối.',
        fieldErrors: {},
      };
    }
    if (lower.includes('only active')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Chỉ tài khoản Đang hoạt động (ACTIVE) mới có thể khóa.',
        fieldErrors: {},
      };
    }
    if (lower.includes('only locked')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Chỉ tài khoản Đã khóa (LOCKED) mới có thể mở khóa.',
        fieldErrors: {},
      };
    }
    if (lower.includes('rejected account')) {
      return {
        code: 'CONFLICT',
        status,
        message: 'Không thể liên kết nhân khẩu cho tài khoản đã bị từ chối.',
        fieldErrors: {},
      };
    }
    return {
      code: 'CONFLICT',
      status,
      message: 'Thao tác xung đột với trạng thái hoặc dữ liệu hiện tại.',
      fieldErrors: {},
    };
  }

  if (code === 'BAD_REQUEST' || status === 400) {
    return {
      code: 'BAD_REQUEST',
      status,
      message: 'Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại.',
      fieldErrors: {},
    };
  }

  if (code === 'FORBIDDEN' || status === 403) {
    return {
      code: 'FORBIDDEN',
      status,
      message: 'Bạn không có quyền thực hiện thao tác quản trị này.',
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

export function applyFormFieldErrors(form, fieldErrors) {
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
