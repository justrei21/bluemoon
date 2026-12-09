import apiClient from './client.js';

function trimText(value) {
  return typeof value === 'string' ? value.trim() : value;
}

export async function register(payload) {
  const body = {
    username: trimText(payload?.username),
    password: payload?.password,
    fullName: trimText(payload?.fullName),
    email: trimText(payload?.email),
    phone: trimText(payload?.phone),
  };
  const response = await apiClient.post('/api/auth/register', body);
  return response.data?.data;
}

export async function login(payload) {
  const body = {
    username: trimText(payload?.username),
    password: payload?.password,
  };
  const response = await apiClient.post('/api/auth/login', body);
  return response.data?.data;
}

export async function getMe() {
  const response = await apiClient.get('/api/me');
  return response.data?.data;
}

export async function updateMe(payload) {
  const body = {
    fullName: trimText(payload?.fullName),
    email: trimText(payload?.email),
    phone: trimText(payload?.phone),
  };
  const response = await apiClient.put('/api/me', body);
  return response.data?.data;
}

export async function changePassword(payload) {
  const body = {
    oldPassword: payload?.oldPassword,
    newPassword: payload?.newPassword,
  };
  const response = await apiClient.put('/api/me/password', body);
  return response.data;
}
