import { AxiosError } from 'axios';
import { getAccessToken, getStoredUser, setAuthSession } from '../utils/authStorage.js';
import apiClient, {
  resetUnauthorizedRedirectState,
  setUnauthorizedHandler,
} from './client.js';

function createHttpError(config, status, code) {
  return new AxiosError(
    `Request failed with status code ${status}`,
    AxiosError.ERR_BAD_REQUEST,
    config,
    null,
    {
      status,
      statusText: String(status),
      headers: {},
      config,
      data: {
        success: false,
        error: { code, message: 'Test error', fields: {} },
        timestamp: '2026-12-01T08:00:00Z',
      },
    },
  );
}

describe('apiClient interceptors', () => {
  beforeEach(() => {
    sessionStorage.clear();
    resetUnauthorizedRedirectState();
    setUnauthorizedHandler(null);
    window.history.pushState({}, '', '/admin/dashboard');
  });

  afterEach(() => {
    sessionStorage.clear();
    resetUnauthorizedRedirectState();
    setUnauthorizedHandler(null);
    window.history.pushState({}, '', '/');
    vi.restoreAllMocks();
  });

  it('attaches Bearer Authorization header when token exists and omits it otherwise', async () => {
    const seenAuthHeaders = [];
    const okAdapter = async (config) => {
      const authHeader =
        typeof config.headers?.get === 'function'
          ? config.headers.get('Authorization')
          : config.headers?.Authorization;
      seenAuthHeaders.push(authHeader ?? null);
      return { status: 200, statusText: 'OK', headers: {}, config, data: { success: true } };
    };

    await apiClient.get('/api/me', { adapter: okAdapter });
    expect(seenAuthHeaders[0]).toBeNull();

    setAuthSession('sample.jwt.token', { id: 1, role: 'ADMIN' });
    await apiClient.get('/api/me', { adapter: okAdapter });
    expect(seenAuthHeaders[1]).toBe('Bearer sample.jwt.token');
  });

  it('clears session and redirects on 401, and resets single-flight on next authenticated session', async () => {
    const redirectSpy = vi.fn();
    setUnauthorizedHandler(redirectSpy);
    setAuthSession('expired.jwt.token', { id: 1, role: 'ADMIN' });

    const fail401 = async (config) => Promise.reject(createHttpError(config, 401, 'UNAUTHORIZED'));

    await expect(apiClient.get('/api/admin/apartments', { adapter: fail401 })).rejects.toBeTruthy();
    expect(getAccessToken()).toBeNull();
    expect(getStoredUser()).toBeNull();
    expect(redirectSpy).toHaveBeenCalledTimes(1);

    setAuthSession('new.jwt.token', { id: 1, role: 'ADMIN' });
    await expect(apiClient.get('/api/admin/apartments', { adapter: fail401 })).rejects.toBeTruthy();
    expect(getAccessToken()).toBeNull();
    expect(redirectSpy).toHaveBeenCalledTimes(2);
  });

  it('triggers unauthorized redirect only once when multiple concurrent requests return 401', async () => {
    const redirectSpy = vi.fn();
    setUnauthorizedHandler(redirectSpy);
    setAuthSession('stale.jwt.token', { id: 1, role: 'ADMIN' });

    const fail401 = async (config) => Promise.reject(createHttpError(config, 401, 'UNAUTHORIZED'));

    const results = await Promise.allSettled([
      apiClient.get('/api/admin/apartments', { adapter: fail401 }),
      apiClient.get('/api/admin/households', { adapter: fail401 }),
    ]);

    expect(results[0].status).toBe('rejected');
    expect(results[1].status).toBe('rejected');
    expect(getAccessToken()).toBeNull();
    expect(redirectSpy).toHaveBeenCalledTimes(1);
  });

  it('does not clear session or redirect when POST /api/auth/login returns 401', async () => {
    const redirectSpy = vi.fn();
    setUnauthorizedHandler(redirectSpy);
    setAuthSession('existing.jwt.token', { id: 2, role: 'USER' });

    const fail401 = async (config) => Promise.reject(createHttpError(config, 401, 'UNAUTHORIZED'));

    await expect(
      apiClient.post('/api/auth/login?source=web', { username: 'u', password: 'bad' }, { adapter: fail401 }),
    ).rejects.toBeTruthy();

    expect(getAccessToken()).toBe('existing.jwt.token');
    expect(redirectSpy).toHaveBeenCalledTimes(0);
  });

  it('clears token without redirecting when already on /login', async () => {
    const redirectSpy = vi.fn();
    setUnauthorizedHandler(redirectSpy);
    window.history.pushState({}, '', '/login');
    setAuthSession('stale.jwt.token', { id: 1, role: 'ADMIN' });

    const fail401 = async (config) => Promise.reject(createHttpError(config, 401, 'UNAUTHORIZED'));

    await expect(apiClient.get('/api/me', { adapter: fail401 })).rejects.toBeTruthy();

    expect(getAccessToken()).toBeNull();
    expect(redirectSpy).toHaveBeenCalledTimes(0);
  });

  it('preserves session and does not redirect on 403 or 500 errors', async () => {
    const redirectSpy = vi.fn();
    setUnauthorizedHandler(redirectSpy);
    setAuthSession('valid.jwt.token', { id: 10, role: 'USER' });

    const fail403 = async (config) => Promise.reject(createHttpError(config, 403, 'FORBIDDEN'));
    const fail500 = async (config) => Promise.reject(createHttpError(config, 500, 'INTERNAL_ERROR'));

    await expect(apiClient.get('/api/admin/users', { adapter: fail403 })).rejects.toBeTruthy();
    await expect(apiClient.get('/api/me', { adapter: fail500 })).rejects.toBeTruthy();

    expect(getAccessToken()).toBe('valid.jwt.token');
    expect(redirectSpy).toHaveBeenCalledTimes(0);
  });
});
