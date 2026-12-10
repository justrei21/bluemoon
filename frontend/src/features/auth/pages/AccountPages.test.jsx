import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as authApi from '../../../api/authApi.js';
import UserLayout from '../../../layouts/UserLayout.jsx';
import {
  AUTH_UPDATED_EVENT,
  getAccessToken,
  getStoredUser,
  setAuthSession,
} from '../../../utils/authStorage.js';
import ChangePasswordPage from './ChangePasswordPage.jsx';
import ProfilePage from './ProfilePage.jsx';

function toBase64Url(obj) {
  return btoa(JSON.stringify(obj)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function createFakeJwt(role = 'USER') {
  const header = toBase64Url({ alg: 'HS256', typ: 'JWT' });
  const body = toBase64Url({
    sub: '10',
    role,
    tv: 0,
    exp: Math.floor(Date.now() / 1000) + 3600,
  });
  return `${header}.${body}.sig`;
}

function LoginDestination() {
  const location = useLocation();
  return <div>{`LOGIN_PAGE:${location.state?.notice || ''}`}</div>;
}

describe('ProfilePage and ChangePasswordPage', () => {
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

  it('loads GET /api/me for both unlinked and linked resident profiles', async () => {
    vi.spyOn(authApi, 'getMe').mockResolvedValueOnce({
      id: 10,
      username: 'cu_dan_unlinked',
      fullName: 'Nguyễn Chưa Liên Kết',
      email: 'unlinked@example.com',
      phone: '0912345678',
      role: 'USER',
      status: 'ACTIVE',
      residentId: null,
      householdId: null,
      apartmentCode: null,
      createdAt: '2026-12-01T08:00:00Z',
      updatedAt: '2026-12-01T08:00:00Z',
    });

    render(
      <MemoryRouter initialEntries={['/profile']}>
        <Routes>
          <Route path="/profile" element={<ProfilePage />} />
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.queryByText('Chưa liên kết căn hộ / nhân khẩu')).not.toBeNull();
    });
    expect(screen.getByLabelText('Họ và tên').value).toBe('Nguyễn Chưa Liên Kết');

    cleanup();

    vi.spyOn(authApi, 'getMe').mockResolvedValueOnce({
      id: 11,
      username: 'cu_dan_linked',
      fullName: 'Nguyễn Đã Liên Kết',
      email: 'linked@example.com',
      phone: '0987654321',
      role: 'USER',
      status: 'ACTIVE',
      residentId: 12,
      householdId: 3,
      apartmentCode: 'T06-01',
      createdAt: '2026-12-01T08:00:00Z',
      updatedAt: '2026-12-01T09:00:00Z',
    });

    render(
      <MemoryRouter initialEntries={['/profile']}>
        <Routes>
          <Route path="/profile" element={<ProfilePage />} />
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.queryByText('Căn hộ: T06-01')).not.toBeNull();
    });
    expect(screen.queryByText('Hộ #3')).not.toBeNull();
    expect(screen.queryByText('Nhân khẩu #12')).not.toBeNull();
  });

  it('updates profile via PUT /api/me, syncs UserLayout header via event, and shows 409 conflict', async () => {
    const token = createFakeJwt('USER');
    setAuthSession(token, { id: 10, username: 'cu_dan_01', fullName: 'Tên Cũ', role: 'USER' });

    vi.spyOn(authApi, 'getMe').mockResolvedValue({
      id: 10,
      username: 'cu_dan_01',
      fullName: 'Tên Cũ',
      email: 'old@example.com',
      phone: '0912345678',
      role: 'USER',
      status: 'ACTIVE',
      residentId: null,
      householdId: null,
      apartmentCode: null,
      createdAt: '2026-12-01T08:00:00Z',
      updatedAt: '2026-12-01T08:00:00Z',
    });

    const updateSpy = vi
      .spyOn(authApi, 'updateMe')
      .mockResolvedValueOnce({
        id: 10,
        username: 'cu_dan_01',
        fullName: 'Tên Mới Đã Đổi',
        email: 'new@example.com',
        phone: '0988777666',
        role: 'USER',
        status: 'ACTIVE',
        residentId: null,
        householdId: null,
        apartmentCode: null,
        createdAt: '2026-12-01T08:00:00Z',
        updatedAt: '2026-12-02T08:00:00Z',
      })
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: { error: { code: 'CONFLICT', message: 'Email already exists' } },
        },
      });

    const authEventSpy = vi.fn();
    window.addEventListener(AUTH_UPDATED_EVENT, authEventSpy);

    render(
      <MemoryRouter initialEntries={['/profile']}>
        <Routes>
          <Route element={<UserLayout />}>
            <Route path="/profile" element={<ProfilePage />} />
          </Route>
        </Routes>
      </MemoryRouter>,
    );

    await waitFor(() => {
      expect(screen.queryByText('Tên Cũ')).not.toBeNull();
    });

    fireEvent.change(screen.getByLabelText('Họ và tên'), { target: { value: 'Tên Mới Đã Đổi' } });
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'new@example.com' } });
    fireEvent.change(screen.getByLabelText('Số điện thoại'), { target: { value: '0988777666' } });
    fireEvent.click(screen.getByRole('button', { name: /Lưu thay đổi/i }));

    await waitFor(() => {
      expect(screen.queryByText('Cập nhật hồ sơ cá nhân thành công.')).not.toBeNull();
    });
    expect(updateSpy).toHaveBeenCalledWith({
      fullName: 'Tên Mới Đã Đổi',
      email: 'new@example.com',
      phone: '0988777666',
    });
    expect(getStoredUser()?.fullName).toBe('Tên Mới Đã Đổi');
    expect(authEventSpy).toHaveBeenCalled();
    expect(screen.queryByText('Tên Mới Đã Đổi')).not.toBeNull();

    fireEvent.click(screen.getByRole('button', { name: /Lưu thay đổi/i }));
    await waitFor(() => {
      expect(screen.getAllByText('Email đã được sử dụng bởi tài khoản khác.').length).toBeGreaterThan(0);
    });

    window.removeEventListener(AUTH_UPDATED_EVENT, authEventSpy);
  });

  it('clears session and redirects to /login with notice after successful password change', async () => {
    const token = createFakeJwt('USER');
    setAuthSession(token, { id: 10, username: 'cu_dan_01', role: 'USER' });

    const changeSpy = vi.spyOn(authApi, 'changePassword').mockResolvedValue({
      success: true,
      data: null,
      message: 'Password changed',
    });

    render(
      <MemoryRouter initialEntries={['/change-password']}>
        <Routes>
          <Route path="/change-password" element={<ChangePasswordPage />} />
          <Route path="/login" element={<LoginDestination />} />
        </Routes>
      </MemoryRouter>,
    );

    fireEvent.change(screen.getByLabelText('Mật khẩu hiện tại'), { target: { value: ' OldPass123! ' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu mới'), { target: { value: ' NewPass456! ' } });
    fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu mới'), {
      target: { value: ' NewPass456! ' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Cập nhật mật khẩu/i }));

    await waitFor(() => {
      expect(screen.queryByText(/LOGIN_PAGE:Đổi mật khẩu thành công/i)).not.toBeNull();
    });

    expect(changeSpy).toHaveBeenCalledTimes(1);
    const submitted = changeSpy.mock.calls[0][0];
    expect(submitted).toEqual({
      oldPassword: ' OldPass123! ',
      newPassword: ' NewPass456! ',
    });
    expect('confirmNewPassword' in submitted).toBe(false);
    expect(getAccessToken()).toBeNull();
  });

  it('keeps active session intact when PUT /api/me/password returns 400 BUSINESS_RULE', async () => {
    const token = createFakeJwt('USER');
    setAuthSession(token, { id: 10, username: 'cu_dan_01', role: 'USER' });

    vi.spyOn(authApi, 'changePassword').mockRejectedValue({
      response: {
        status: 400,
        data: { error: { code: 'BUSINESS_RULE', message: 'Current password is incorrect' } },
      },
    });

    render(
      <MemoryRouter initialEntries={['/change-password']}>
        <Routes>
          <Route path="/change-password" element={<ChangePasswordPage />} />
          <Route path="/login" element={<LoginDestination />} />
        </Routes>
      </MemoryRouter>,
    );

    fireEvent.change(screen.getByLabelText('Mật khẩu hiện tại'), { target: { value: 'WrongPass1!' } });
    fireEvent.change(screen.getByLabelText('Mật khẩu mới'), { target: { value: 'NewPass456!' } });
    fireEvent.change(screen.getByLabelText('Xác nhận mật khẩu mới'), {
      target: { value: 'NewPass456!' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Cập nhật mật khẩu/i }));

    await waitFor(() => {
      expect(screen.getAllByText('Mật khẩu hiện tại không chính xác.').length).toBeGreaterThan(0);
    });
    expect(getAccessToken()).toBe(token);
    expect(screen.queryByText(/LOGIN_PAGE:/i)).toBeNull();
  });
});
