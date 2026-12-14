/**
 * API client Quên & Đặt lại mật khẩu bằng OTP (Phase 3 — P3-02). Endpoint ẩn danh, có rate limit phía server.
 * Không log OTP hay mật khẩu ở bất kỳ đâu.
 */
import apiClient from './client.js';

function trimText(value) {
  return typeof value === 'string' ? value.trim() : '';
}

export async function requestPasswordReset({ username, email }) {
  const body = { username: trimText(username) };
  const normalizedEmail = trimText(email);
  if (normalizedEmail) {
    body.email = normalizedEmail;
  }
  const response = await apiClient.post('/api/auth/forgot-password', body);
  return response.data?.message ?? null;
}

export async function resetPassword({ username, otp, newPassword }) {
  const body = {
    username: trimText(username),
    otp: trimText(otp),
    newPassword,
  };
  const response = await apiClient.post('/api/auth/reset-password', body);
  return response.data?.message ?? null;
}
