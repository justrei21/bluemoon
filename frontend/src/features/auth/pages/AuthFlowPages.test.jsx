import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as authApi from '../../../api/authApi.js';
import { getAccessToken, getStoredUser, setAuthSession } from '../../../utils/authStorage.js';
import LoginPage from './LoginPage.jsx';
import RegisterPage from './RegisterPage.jsx';

function toBase64Url(obj) {
  return btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function createFakeJwt(role) {
  const header = toBase64Url({ alg: 'HS256', typ: 'JWT' });
  const body = toBase64Url({
    sub: role === 'ADMIN' ? '1' : '10',
    role,
    tv: 0,
    exp: Math.floor(Date.now() / 1000) + 3600,
  });
  return `${header}.${body}.sig`;
}

function LocationEcho({ prefix }) {
  const location = useLocation();
  return <div>{`${prefix}:${location.pathname}${location.search}`}</div>;
}

function renderAuthRouter(initialEntries) {
  return render(
    <MemoryRouter initialEntries={initialEntries}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/admin/dashboard" element={<LocationEcho prefix="ADMIN_HOME" />} />
        <Route path="/admin/users" element={<LocationEcho prefix="ADMIN_USERS" />} />
        <Route path="/profile" element={<LocationEcho prefix="USER_PROFILE" />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('LoginPage and RegisterPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false,
          media: query,
          onchange: null,
          addListener() {},
          removeListener() {},
          addEventListener() {},
          removeEventListener() {},
          dispatchEvent() {
            return false;
          },
        }),
      });
    }
    if (typeof globalThis.ResizeObserver !== 'function') {
      globalThis.ResizeObserver = class ResizeObserver {
        observe() {}
        unobserve() {}
        disconnect() {}
      };
    }
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('logs in ADMIN, persists session, and navigates to /admin/dashboard or safe admin from-location', async () => {
    const adminToken = createFakeJwt('ADMIN');
    vi.spyOn(authApi, 'login').mockResolvedValue({
      accessToken: adminToken,
      tokenType: 'Bearer',
      expiresIn: 86400,
      user: { id: 1, username: 'admin', fullName: 'Admin', role: 'ADMIN' },
    });

    renderAuthRouter([
      { pathname: '/login', state: { from: { pathname: '/admin/users', search: '?page=1' } } },
    ]);

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), { target: { value: 'admin' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Admin123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng nhập/i }));

    await waitFor(() => {
      expect(screen.queryByText('ADMIN_USERS:/admin/users?page=1')).not.toBeNull();
    });
    expect(getAccessToken()).toBe(adminToken);
    expect(getStoredUser()?.username).toBe('admin');
  });

  it('redirects USER to /profile even when location.state.from points to /admin', async () => {
    const userToken = createFakeJwt('USER');
    vi.spyOn(authApi, 'login').mockResolvedValue({
      accessToken: userToken,
      tokenType: 'Bearer',
      expiresIn: 86400,
      user: { id: 10, username: 'cu_dan_01', fullName: 'Cư dân 01', role: 'USER' },
    });

    renderAuthRouter([
      { pathname: '/login', state: { from: { pathname: '/admin/users', search: '?page=1' } } },
    ]);

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), { target: { value: 'cu_dan_01' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Secret123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng nhập/i }));

    await waitFor(() => {
      expect(screen.queryByText('USER_PROFILE:/profile')).not.toBeNull();
    });
    expect(getAccessToken()).toBe(userToken);
  });

  it('shows Vietnamese errors on 401 UNAUTHORIZED and 429 RATE_LIMITED without saving session', async () => {
    const loginSpy = vi
      .spyOn(authApi, 'login')
      .mockRejectedValueOnce({
        response: { status: 401, data: { error: { code: 'UNAUTHORIZED', message: 'Bad credentials' } } },
      })
      .mockRejectedValueOnce({
        response: { status: 429, data: { error: { code: 'RATE_LIMITED', message: 'Too many attempts' } } },
      });

    renderAuthRouter(['/login']);

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), { target: { value: 'cu_dan_01' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Wrong123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng nhập/i }));

    await waitFor(() => {
      expect(screen.queryByText(/không đúng, hoặc tài khoản chưa được kích hoạt/i)).not.toBeNull();
    });
    expect(getAccessToken()).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: /Đăng nhập/i }));
    await waitFor(() => {
      expect(screen.queryByText(/quá số lần cho phép/i)).not.toBeNull();
    });
    expect(loginSpy).toHaveBeenCalledTimes(2);
    expect(getAccessToken()).toBeNull();
  });

  it('redirects already authenticated visitors away from /login to default role home', () => {
    setAuthSession(createFakeJwt('ADMIN'), { id: 1, username: 'admin', role: 'ADMIN' });
    renderAuthRouter(['/login']);
    expect(screen.queryByText('ADMIN_HOME:/admin/dashboard')).not.toBeNull();
  });

  it('registers resident without sending confirmPassword and displays PENDING approval message', async () => {
    const registerSpy = vi.spyOn(authApi, 'register').mockResolvedValue({
      id: 21,
      username: 'cu_dan_moi',
      role: 'USER',
      status: 'PENDING',
    });

    renderAuthRouter(['/register']);

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), { target: { value: 'cu_dan_moi' } });
    fireEvent.change(screen.getByLabelText('Họ và tên'), { target: { value: 'Nguyễn Văn Mới' } });
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'moi@example.com' } });
    fireEvent.change(screen.getByLabelText('Số điện thoại'), { target: { value: '0912345678' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Secret123!' } });
    fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu'), { target: { value: 'Secret123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng ký/i }));

    await waitFor(() => {
      expect(screen.queryByText(/chờ Ban quản trị duyệt \(PENDING\)/i)).not.toBeNull();
    });

    expect(registerSpy).toHaveBeenCalledTimes(1);
    const submitted = registerSpy.mock.calls[0][0];
    expect(submitted).toEqual({
      username: 'cu_dan_moi',
      password: 'Secret123!',
      fullName: 'Nguyễn Văn Mới',
      email: 'moi@example.com',
      phone: '0912345678',
    });
    expect('confirmPassword' in submitted).toBe(false);
  });

  it('displays server VALIDATION_ERROR field messages and 409 CONFLICT on register', async () => {
    vi.spyOn(authApi, 'register')
      .mockRejectedValueOnce({
        response: {
          status: 400,
          data: {
            error: {
              code: 'VALIDATION_ERROR',
              message: 'Validation failed',
              fields: { email: 'must be a well-formed email address' },
            },
          },
        },
      })
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: { error: { code: 'CONFLICT', message: 'Username already exists' } },
        },
      });

    renderAuthRouter(['/register']);

    fireEvent.change(screen.getByLabelText('Tên đăng nhập'), { target: { value: 'cu_dan_dup' } });
    fireEvent.change(screen.getByLabelText('Họ và tên'), { target: { value: 'Trùng Tên' } });
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'dup@example.com' } });
    fireEvent.change(screen.getByLabelText('Số điện thoại'), { target: { value: '0912345678' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu'), { target: { value: 'Secret123!' } });
    fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu'), { target: { value: 'Secret123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Đăng ký/i }));

    await waitFor(() => {
      expect(screen.queryByText('Email không đúng định dạng.')).not.toBeNull();
    });

    fireEvent.click(screen.getByRole('button', { name: /Đăng ký/i }));
    await waitFor(() => {
      expect(screen.getAllByText(/Tên đăng nhập đã tồn tại/i).length).toBeGreaterThan(0);
    });
  });
});
