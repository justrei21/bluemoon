import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as passwordResetApi from '../../../api/passwordResetApi.js';
import ForgotPasswordPage from './ForgotPasswordPage.jsx';
import ResetPasswordPage from './ResetPasswordPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

function LoginProbe() {
  const location = useLocation();
  return <div data-testid="login-page">{location.state?.notice}</div>;
}

function renderAt(path, state) {
  return render(
    <MemoryRouter initialEntries={[{ pathname: path, state }]}>
      <Routes>
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/login" element={<LoginProbe />} />
      </Routes>
    </MemoryRouter>,
  );
}

function submit(text) {
  const button = screen.getAllByText(text).map((el) => el.closest('button')).find(Boolean);
  fireEvent.click(button);
}

describe('ForgotPasswordPage & ResetPasswordPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false, media: query, onchange: null, addListener() {}, removeListener() {},
          addEventListener() {}, removeEventListener() {}, dispatchEvent: () => false,
        }),
      });
    }
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('requests an OTP and always shows the same neutral confirmation, then goes to the reset form', async () => {
    const requestSpy = vi.spyOn(passwordResetApi, 'requestPasswordReset').mockResolvedValue('ok');
    renderAt('/forgot-password');

    submit('Gửi mã OTP');
    await waitFor(() => expect(document.body.textContent).toContain('Vui lòng nhập tên đăng nhập.'), WAIT_OPTS);
    expect(requestSpy).not.toHaveBeenCalled();

    fireEvent.change(screen.getByPlaceholderText('Nhập tên đăng nhập'), { target: { value: ' cu_dan ' } });
    submit('Gửi mã OTP');

    await waitFor(() => expect(requestSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
    expect(requestSpy.mock.calls[0][0].username).toBe(' cu_dan ');
    await waitFor(
      () => expect(document.body.textContent).toContain('Nếu tài khoản tồn tại và đang hoạt động'),
      WAIT_OPTS,
    );

    submit('Nhập mã OTP');
    await waitFor(() => expect(screen.getByText('Đặt lại mật khẩu', { selector: 'h4' })).toBeTruthy(), WAIT_OPTS);
    expect(screen.getByPlaceholderText('Nhập tên đăng nhập').value).toBe('cu_dan');
  });

  it('shows a rate-limit message on 429', async () => {
    vi.spyOn(passwordResetApi, 'requestPasswordReset').mockRejectedValue({ response: { status: 429, data: {} } });
    renderAt('/forgot-password');

    fireEvent.change(screen.getByPlaceholderText('Nhập tên đăng nhập'), { target: { value: 'cu_dan' } });
    submit('Gửi mã OTP');

    await waitFor(() => expect(document.body.textContent).toContain('thử quá nhiều lần'), WAIT_OPTS);
  });

  it('validates OTP format and password confirmation before calling the API', async () => {
    const resetSpy = vi.spyOn(passwordResetApi, 'resetPassword').mockResolvedValue('ok');
    renderAt('/reset-password', { username: 'cu_dan' });

    fireEvent.change(screen.getByPlaceholderText('Nhập mã trong email'), { target: { value: '12ab' } });
    fireEvent.change(screen.getByPlaceholderText('Tối thiểu 8 ký tự'), { target: { value: 'NewPass123' } });
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu mới'), { target: { value: 'Different1' } });
    submit('Đặt lại mật khẩu');

    await waitFor(() => expect(document.body.textContent).toContain('Mã OTP gồm đúng 6 chữ số.'), WAIT_OPTS);
    expect(document.body.textContent).toContain('Mật khẩu xác nhận không khớp.');
    expect(resetSpy).not.toHaveBeenCalled();
  });

  it('resets the password and returns to the login page with a success notice', async () => {
    const resetSpy = vi.spyOn(passwordResetApi, 'resetPassword').mockResolvedValue('ok');
    renderAt('/reset-password', { username: 'cu_dan' });

    fireEvent.change(screen.getByPlaceholderText('Nhập mã trong email'), { target: { value: '123456' } });
    fireEvent.change(screen.getByPlaceholderText('Tối thiểu 8 ký tự'), { target: { value: 'NewPass123' } });
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu mới'), { target: { value: 'NewPass123' } });
    submit('Đặt lại mật khẩu');

    await waitFor(
      () => expect(resetSpy).toHaveBeenCalledWith({ username: 'cu_dan', otp: '123456', newPassword: 'NewPass123' }),
      WAIT_OPTS,
    );
    await waitFor(() => expect(screen.getByTestId('login-page').textContent).toContain('Đặt lại mật khẩu thành công'), WAIT_OPTS);
  });

  it('shows a generic error and clears the OTP when the server rejects it', async () => {
    vi.spyOn(passwordResetApi, 'resetPassword').mockRejectedValue({
      response: { status: 400, data: { success: false, error: { code: 'BUSINESS_RULE', message: 'Invalid or expired OTP' } } },
    });
    renderAt('/reset-password', { username: 'cu_dan' });

    fireEvent.change(screen.getByPlaceholderText('Nhập mã trong email'), { target: { value: '654321' } });
    fireEvent.change(screen.getByPlaceholderText('Tối thiểu 8 ký tự'), { target: { value: 'NewPass123' } });
    fireEvent.change(screen.getByPlaceholderText('Nhập lại mật khẩu mới'), { target: { value: 'NewPass123' } });
    submit('Đặt lại mật khẩu');

    await waitFor(() => expect(document.body.textContent).toContain('Mã OTP không đúng, đã hết hạn'), WAIT_OPTS);
    expect(screen.getByPlaceholderText('Nhập mã trong email').value).toBe('');
  });
});
