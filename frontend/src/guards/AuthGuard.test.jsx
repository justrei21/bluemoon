import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { getAccessToken, setAuthSession } from '../utils/authStorage.js';
import AuthGuard from './AuthGuard.jsx';

function toBase64Url(obj) {
  return btoa(JSON.stringify(obj))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

function createFakeJwt(payload) {
  const header = toBase64Url({ alg: 'HS256', typ: 'JWT' });
  const body = toBase64Url(payload);
  return `${header}.${body}.fake-signature`;
}

function renderWithRouter(initialPath, allowedRoles) {
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route path="/login" element={<div>LOGIN_PAGE</div>} />
        <Route path="/forbidden" element={<div>FORBIDDEN_PAGE</div>} />
        <Route
          path="/admin/dashboard"
          element={
            <AuthGuard allowedRoles={allowedRoles}>
              <div>ADMIN_DASHBOARD</div>
            </AuthGuard>
          }
        />
        <Route
          path="/profile"
          element={
            <AuthGuard allowedRoles={allowedRoles}>
              <div>USER_PROFILE</div>
            </AuthGuard>
          }
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe('AuthGuard', () => {
  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated visitors to /login', () => {
    renderWithRouter('/admin/dashboard', ['ADMIN']);

    expect(screen.queryByText('LOGIN_PAGE')).not.toBeNull();
    expect(screen.queryByText('ADMIN_DASHBOARD')).toBeNull();
  });

  it('clears expired token from sessionStorage and redirects to /login', () => {
    const expiredToken = createFakeJwt({
      sub: '1',
      role: 'ADMIN',
      tv: 0,
      exp: Math.floor(Date.now() / 1000) - 60,
    });
    setAuthSession(expiredToken, { id: 1, username: 'admin', role: 'ADMIN' });

    renderWithRouter('/admin/dashboard', ['ADMIN']);

    expect(screen.queryByText('LOGIN_PAGE')).not.toBeNull();
    expect(screen.queryByText('ADMIN_DASHBOARD')).toBeNull();
    expect(getAccessToken()).toBeNull();
  });

  it('clears malformed token and redirects to /login', () => {
    setAuthSession('malformed.token', { id: 1, role: 'ADMIN' });

    renderWithRouter('/admin/dashboard', ['ADMIN']);

    expect(screen.queryByText('LOGIN_PAGE')).not.toBeNull();
    expect(getAccessToken()).toBeNull();
  });

  it('redirects USER accessing ADMIN route to /forbidden without clearing valid session', () => {
    const userToken = createFakeJwt({
      sub: '10',
      role: 'USER',
      tv: 0,
      exp: Math.floor(Date.now() / 1000) + 3600,
    });
    setAuthSession(userToken, { id: 10, username: 'cu_dan_test', role: 'USER' });

    renderWithRouter('/admin/dashboard', ['ADMIN']);

    expect(screen.queryByText('FORBIDDEN_PAGE')).not.toBeNull();
    expect(screen.queryByText('ADMIN_DASHBOARD')).toBeNull();
    expect(getAccessToken()).toBe(userToken);
  });

  it('renders protected ADMIN content for valid unpadded Base64URL ADMIN JWT', () => {
    const adminToken = createFakeJwt({
      sub: '1',
      role: 'ADMIN',
      tv: 0,
      note: 'a?b>c~test-base64url',
      exp: Math.floor(Date.now() / 1000) + 3600,
    });
    setAuthSession(adminToken, { id: 1, username: 'admin', role: 'ADMIN' });

    renderWithRouter('/admin/dashboard', ['ADMIN']);

    expect(screen.queryByText('ADMIN_DASHBOARD')).not.toBeNull();
    expect(screen.queryByText('LOGIN_PAGE')).toBeNull();
  });

  it('renders protected account content when USER role is in allowedRoles', () => {
    const userToken = createFakeJwt({
      sub: '12',
      role: 'USER',
      tv: 1,
      exp: Math.floor(Date.now() / 1000) + 3600,
    });
    setAuthSession(userToken, { id: 12, username: 'cu_dan_test', role: 'USER' });

    renderWithRouter('/profile', ['USER', 'ADMIN']);

    expect(screen.queryByText('USER_PROFILE')).not.toBeNull();
    expect(screen.queryByText('FORBIDDEN_PAGE')).toBeNull();
  });
});
