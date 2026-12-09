import axios from 'axios';
import { clearAuthSession, getAccessToken } from '../utils/authStorage.js';

const DEFAULT_API_BASE_URL = 'http://localhost:8080';
const LOGIN_API_PATH = '/api/auth/login';
const LOGIN_PAGE_PATH = '/login';

let unauthorizedHandler = null;
let isHandlingUnauthorized = false;

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === 'function' ? handler : null;
}

export function resetUnauthorizedRedirectState() {
  isHandlingUnauthorized = false;
}

function extractRequestPathname(rawUrl, baseURL) {
  if (typeof rawUrl !== 'string' || !rawUrl.trim()) {
    return '';
  }
  try {
    const resolved = new URL(rawUrl, baseURL || DEFAULT_API_BASE_URL);
    return resolved.pathname.replace(/\/+$/, '');
  } catch {
    return rawUrl.split('?')[0].replace(/\/+$/, '');
  }
}

function isLoginApiRequest(config) {
  if (!config) {
    return false;
  }
  const pathname = extractRequestPathname(config.url, config.baseURL);
  return pathname === LOGIN_API_PATH;
}

function isCurrentlyOnLoginPage() {
  if (typeof window === 'undefined' || !window.location) {
    return false;
  }
  const currentPath = (window.location.pathname || '').replace(/\/+$/, '');
  return currentPath === LOGIN_PAGE_PATH;
}

function triggerUnauthorizedRedirect() {
  if (isCurrentlyOnLoginPage() || isHandlingUnauthorized) {
    return;
  }
  isHandlingUnauthorized = true;
  if (unauthorizedHandler) {
    unauthorizedHandler();
    return;
  }
  if (typeof window !== 'undefined' && window.location) {
    window.location.assign(LOGIN_PAGE_PATH);
  }
}

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || DEFAULT_API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use(
  (config) => {
    const token = getAccessToken();
    if (token) {
      isHandlingUnauthorized = false;
      config.headers = config.headers ?? {};
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error),
);

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status;
    if (status === 401 && !isLoginApiRequest(error?.config)) {
      clearAuthSession();
      triggerUnauthorizedRedirect();
    }
    return Promise.reject(error);
  },
);

export default apiClient;
