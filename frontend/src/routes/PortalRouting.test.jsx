import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { setAuthSession } from '../utils/authStorage.js';
import AppRoutes from './index.jsx';

function toBase64Url(obj) {
  return btoa(JSON.stringify(obj))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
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

describe('Phase 2 portal routing and UserLayout navigation', () => {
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
          dispatchEvent: () => false,
        }),
      });
    }
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
  });

  it('redirects authenticated USER from / to /portal/apartment and shows the portal nav buttons', () => {
    setAuthSession(createFakeJwt('USER'), { id: 10, username: 'cu_dan', fullName: 'Cư dân A', role: 'USER' });

    render(
      <MemoryRouter initialEntries={['/']}>
        <AppRoutes />
      </MemoryRouter>,
    );

    expect(screen.queryByRole('button', { name: /Căn hộ của tôi/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Hóa đơn & Đóng góp/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Lịch sử/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Thông báo/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Phản ánh/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Trang quản trị/i })).toBeNull();
  });

  it('blocks ADMIN from /portal/* with /forbidden and hides portal nav buttons on /profile', () => {
    setAuthSession(createFakeJwt('ADMIN'), { id: 1, username: 'admin', fullName: 'Quản trị', role: 'ADMIN' });

    const { unmount } = render(
      <MemoryRouter initialEntries={['/portal/apartment']}>
        <AppRoutes />
      </MemoryRouter>,
    );
    expect(screen.queryByText('403')).not.toBeNull();
    unmount();

    render(
      <MemoryRouter initialEntries={['/profile']}>
        <AppRoutes />
      </MemoryRouter>,
    );
    expect(screen.queryByRole('button', { name: /Trang quản trị/i })).not.toBeNull();
    expect(screen.queryByRole('button', { name: /Căn hộ của tôi/i })).toBeNull();
    expect(screen.queryByRole('button', { name: /Hóa đơn & Đóng góp/i })).toBeNull();
  });
});
