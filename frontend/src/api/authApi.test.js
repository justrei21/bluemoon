import { afterEach, describe, expect, it, vi } from 'vitest';
import { changePassword, getMe, login, register, updateMe } from './authApi.js';
import apiClient from './client.js';

describe('authApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('register sends POST /api/auth/register with 5 whitelisted fields and never trims password', async () => {
    const created = { id: 10, username: 'cu_dan_01', role: 'USER', status: 'PENDING' };
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { success: true, data: created, message: 'OK' },
    });

    const result = await register({
      username: '  cu_dan_01  ',
      password: '  Secret123!  ',
      confirmPassword: '  Secret123!  ',
      fullName: '  Nguyễn Văn An  ',
      email: '  an@example.com  ',
      phone: '  0912345678  ',
      role: 'ADMIN',
      status: 'ACTIVE',
    });

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith('/api/auth/register', {
      username: 'cu_dan_01',
      password: '  Secret123!  ',
      fullName: 'Nguyễn Văn An',
      email: 'an@example.com',
      phone: '0912345678',
    });
    expect(result).toEqual(created);
  });

  it('login sends POST /api/auth/login with whitelisted username/password and preserves password spaces', async () => {
    const loginData = {
      accessToken: 'jwt.token.value',
      tokenType: 'Bearer',
      expiresIn: 86400,
      user: { id: 1, username: 'admin', role: 'ADMIN' },
    };
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({
      data: { success: true, data: loginData, message: 'OK' },
    });

    const result = await login({
      username: '  admin  ',
      password: ' MyPass 123! ',
      rememberMe: true,
    });

    expect(postSpy).toHaveBeenCalledWith('/api/auth/login', {
      username: 'admin',
      password: ' MyPass 123! ',
    });
    expect(result).toEqual(loginData);
  });

  it('getMe sends GET /api/me and unwraps ApiResponse data', async () => {
    const profile = { id: 2, username: 'cu_dan_01', role: 'USER', apartmentCode: 'T06-01' };
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { success: true, data: profile, message: null },
    });

    const result = await getMe();

    expect(getSpy).toHaveBeenCalledWith('/api/me');
    expect(result).toEqual(profile);
  });

  it('updateMe sends PUT /api/me with only fullName, email, phone', async () => {
    const updated = { id: 2, fullName: 'Trần Thị B', email: 'b@example.com', phone: '0987654321' };
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({
      data: { success: true, data: updated, message: 'OK' },
    });

    const result = await updateMe({
      fullName: '  Trần Thị B  ',
      email: '  b@example.com  ',
      phone: '  0987654321  ',
      username: 'hacked',
      role: 'ADMIN',
      residentId: 99,
    });

    expect(putSpy).toHaveBeenCalledWith('/api/me', {
      fullName: 'Trần Thị B',
      email: 'b@example.com',
      phone: '0987654321',
    });
    expect(result).toEqual(updated);
  });

  it('changePassword sends PUT /api/me/password without confirmNewPassword and without trimming passwords', async () => {
    const payload = { success: true, data: null, message: 'Password changed' };
    const putSpy = vi.spyOn(apiClient, 'put').mockResolvedValue({ data: payload });

    const result = await changePassword({
      oldPassword: ' OldPass 123! ',
      newPassword: ' NewPass 456! ',
      confirmNewPassword: ' NewPass 456! ',
      tokenVersion: 0,
    });

    expect(putSpy).toHaveBeenCalledWith('/api/me/password', {
      oldPassword: ' OldPass 123! ',
      newPassword: ' NewPass 456! ',
    });
    expect(result).toEqual(payload);
  });
});
