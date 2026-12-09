const DISALLOWED_REDIRECT_PATHS = new Set(['/', '/login', '/register', '/forbidden']);

export function getDefaultHomePath(role) {
  return role === 'ADMIN' ? '/admin/dashboard' : '/profile';
}

export function resolvePostLoginPath(from, role) {
  const rawPath =
    typeof from === 'string'
      ? from
      : from?.pathname
        ? `${from.pathname}${from.search || ''}${from.hash || ''}`
        : null;

  if (!rawPath || !rawPath.startsWith('/') || rawPath.startsWith('//') || rawPath.startsWith('/\\')) {
    return getDefaultHomePath(role);
  }

  const pathname = rawPath.split(/[?#]/)[0].replace(/\/+$/, '') || '/';
  if (DISALLOWED_REDIRECT_PATHS.has(pathname)) {
    return getDefaultHomePath(role);
  }

  if ((pathname === '/admin' || pathname.startsWith('/admin/')) && role !== 'ADMIN') {
    return getDefaultHomePath(role);
  }

  return rawPath;
}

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
  return rawMessage;
}

export function parseAuthApiError(error, context = 'default') {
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
  const lowerMessage = rawMessage.toLowerCase();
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

  if (code === 'UNAUTHORIZED' || status === 401) {
    return {
      code: 'UNAUTHORIZED',
      status,
      message:
        context === 'login'
          ? 'Tên đăng nhập hoặc mật khẩu không đúng, hoặc tài khoản chưa được kích hoạt.'
          : 'Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại.',
      fieldErrors: {},
    };
  }

  if (code === 'RATE_LIMITED' || status === 429) {
    const rateMessage =
      context === 'register'
        ? 'Bạn đã gửi quá nhiều yêu cầu đăng ký. Vui lòng thử lại sau.'
        : context === 'login'
          ? 'Bạn đã thử đăng nhập quá số lần cho phép. Vui lòng đợi ít phút rồi thử lại.'
          : 'Bạn thao tác quá nhanh. Vui lòng thử lại sau.';
    return { code: 'RATE_LIMITED', status, message: rateMessage, fieldErrors: {} };
  }

  if (code === 'CONFLICT' || status === 409) {
    if (context === 'profile' || lowerMessage.includes('email')) {
      const msg = 'Email đã được sử dụng bởi tài khoản khác.';
      return { code: 'CONFLICT', status, message: msg, fieldErrors: { email: msg } };
    }
    if (lowerMessage.includes('username')) {
      const msg = 'Tên đăng nhập đã tồn tại. Vui lòng chọn tên đăng nhập khác.';
      return {
        code: 'CONFLICT',
        status,
        message: msg,
        fieldErrors: { username: 'Tên đăng nhập đã tồn tại.' },
      };
    }
    return {
      code: 'CONFLICT',
      status,
      message: 'Dữ liệu bị trùng lặp hoặc xung đột với hệ thống. Vui lòng kiểm tra lại.',
      fieldErrors: {},
    };
  }

  if (code === 'BUSINESS_RULE') {
    if (context === 'changePassword' || lowerMessage.includes('current password')) {
      const msg = 'Mật khẩu hiện tại không chính xác.';
      return { code: 'BUSINESS_RULE', status, message: msg, fieldErrors: { oldPassword: msg } };
    }
    return {
      code: 'BUSINESS_RULE',
      status,
      message: 'Yêu cầu vi phạm quy tắc nghiệp vụ. Vui lòng kiểm tra lại.',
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
      message: 'Bạn không có quyền thực hiện thao tác này.',
      fieldErrors: {},
    };
  }

  if (code === 'NOT_FOUND' || status === 404) {
    return {
      code: 'NOT_FOUND',
      status,
      message: 'Không tìm thấy dữ liệu yêu cầu.',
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
