const ACCESS_TOKEN_KEY = 'bluemoon_access_token';
const USER_PROFILE_KEY = 'bluemoon_user';
const VALID_ROLES = ['ADMIN', 'USER'];
export const AUTH_UPDATED_EVENT = 'bluemoon:auth-updated';

function notifyAuthUpdated() {
  if (typeof window !== 'undefined' && typeof CustomEvent === 'function') {
    window.dispatchEvent(new CustomEvent(AUTH_UPDATED_EVENT));
  }
}

export function getAccessToken() {
  try {
    const token = sessionStorage.getItem(ACCESS_TOKEN_KEY);
    return token && token.trim() ? token.trim() : null;
  } catch {
    return null;
  }
}

export function getStoredUser() {
  try {
    const raw = sessionStorage.getItem(USER_PROFILE_KEY);
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : null;
  } catch {
    return null;
  }
}

export function setAuthSession(accessToken, user = null) {
  if (typeof accessToken !== 'string' || !accessToken.trim()) {
    clearAuthSession();
    return;
  }
  sessionStorage.setItem(ACCESS_TOKEN_KEY, accessToken.trim());
  if (user && typeof user === 'object') {
    sessionStorage.setItem(USER_PROFILE_KEY, JSON.stringify(user));
  } else {
    sessionStorage.removeItem(USER_PROFILE_KEY);
  }
  notifyAuthUpdated();
}

export function clearAuthSession() {
  try {
    sessionStorage.removeItem(ACCESS_TOKEN_KEY);
    sessionStorage.removeItem(USER_PROFILE_KEY);
  } catch {
    // Ignore storage cleanup errors in restricted browser contexts.
  }
  notifyAuthUpdated();
}

export function parseJwtPayload(token) {
  if (typeof token !== 'string') {
    return null;
  }
  const parts = token.split('.');
  if (parts.length !== 3 || !parts[1]) {
    return null;
  }
  try {
    const base64 = parts[1].replace(/-/g, '+').replace(/_/g, '/');
    const padLength = (4 - (base64.length % 4)) % 4;
    const padded = base64 + '='.repeat(padLength);
    const binary = atob(padded);
    const encoded = Array.from(
      binary,
      (ch) => `%${ch.charCodeAt(0).toString(16).padStart(2, '0')}`,
    ).join('');
    const payload = JSON.parse(decodeURIComponent(encoded));
    return payload && typeof payload === 'object' ? payload : null;
  } catch {
    return null;
  }
}

export function getAuthSession() {
  const token = getAccessToken();
  if (!token) {
    return null;
  }
  const payload = parseJwtPayload(token);
  if (!payload) {
    return null;
  }
  if (typeof payload.exp !== 'number' || payload.exp * 1000 <= Date.now()) {
    return null;
  }
  if (!VALID_ROLES.includes(payload.role)) {
    return null;
  }
  return {
    userId: payload.sub ?? null,
    role: payload.role,
    exp: payload.exp,
    user: getStoredUser(),
  };
}
