import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { clearAuthSession } from '../utils/authStorage.js';
import AppRoutes from './index.jsx';

const WAIT_OPTS = { timeout: 5000 };

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  );
}

describe('Phase 3 password reset public routes', () => {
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

  beforeEach(() => {
    clearAuthSession();
  });

  afterEach(() => {
    cleanup();
  });

  it('links from the login page to the forgot password form without requiring a session', async () => {
    renderAt('/login');
    fireEvent.click(screen.getByText('Quên mật khẩu?'));

    await waitFor(() => expect(screen.getByText('Gửi mã OTP')).toBeTruthy(), WAIT_OPTS);
    expect(screen.getByPlaceholderText('Nhập tên đăng nhập')).toBeTruthy();
  });

  it('serves the reset password form publicly', async () => {
    renderAt('/reset-password');

    await waitFor(() => expect(screen.getByPlaceholderText('Nhập lại mật khẩu mới')).toBeTruthy(), WAIT_OPTS);
  });
});
