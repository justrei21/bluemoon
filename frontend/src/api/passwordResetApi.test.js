import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import { requestPasswordReset, resetPassword } from './passwordResetApi.js';

describe('passwordResetApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('posts trimmed username and optional email to forgot-password', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, message: 'sent' } });

    expect(await requestPasswordReset({ username: ' cu_dan ', email: '  ' })).toBe('sent');
    await requestPasswordReset({ username: 'cu_dan', email: ' a@b.vn ' });

    expect(postSpy).toHaveBeenNthCalledWith(1, '/api/auth/forgot-password', { username: 'cu_dan' });
    expect(postSpy).toHaveBeenNthCalledWith(2, '/api/auth/forgot-password', { username: 'cu_dan', email: 'a@b.vn' });
  });

  it('posts username, otp and the untrimmed new password to reset-password', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, message: 'done' } });

    await resetPassword({ username: ' cu_dan ', otp: ' 123456 ', newPassword: ' Secret 123 ' });

    expect(postSpy).toHaveBeenCalledWith('/api/auth/reset-password', {
      username: 'cu_dan',
      otp: '123456',
      newPassword: ' Secret 123 ',
    });
  });
});
