/**
 * Axios instance dùng chung cho toàn bộ frontend.
 * - Đọc base URL từ VITE_API_BASE_URL
 * - Tự gắn header Authorization từ sessionStorage
 * - Khi nhận 401 → xoá token và chuyển về /login
 * - Tuyệt đối không log token hay header Authorization (SEC-FE)
 */
import axios from 'axios';

const TOKEN_KEY = 'bm_token';

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  headers: { 'Content-Type': 'application/json' },
});

// Request interceptor: gắn token
client.interceptors.request.use((config) => {
  const token = sessionStorage.getItem(TOKEN_KEY);
  if (token) {
    config.headers['Authorization'] = `Bearer ${token}`;
  }
  return config;
});

// Response interceptor: xử lý 401
client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      sessionStorage.removeItem(TOKEN_KEY);
      window.location.href = '/login';
    }
    return Promise.reject(error);
  },
);

export const setToken = (token) => sessionStorage.setItem(TOKEN_KEY, token);
export const clearToken = () => sessionStorage.removeItem(TOKEN_KEY);
export const getToken = () => sessionStorage.getItem(TOKEN_KEY);

export default client;
