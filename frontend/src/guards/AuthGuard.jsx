/**
 * AuthGuard: kiểm tra token tồn tại, hạn dùng và role.
 * /admin/* yêu cầu role ADMIN.
 * Đây chỉ là lớp UX — backend là nơi chặn thật (SEC-FE).
 */
import { Navigate, useLocation } from 'react-router-dom';
import { getToken } from '../api/client';

function parseTokenPayload(token) {
  try {
    const payload = token.split('.')[1];
    return JSON.parse(atob(payload));
  } catch {
    return null;
  }
}

function isTokenValid(token) {
  const payload = parseTokenPayload(token);
  if (!payload) return false;
  const now = Math.floor(Date.now() / 1000);
  return payload.exp && payload.exp > now;
}

function getRole(token) {
  const payload = parseTokenPayload(token);
  if (!payload) return null;
  // Role is stored as "ROLE_ADMIN" or "ROLE_USER" in JWT
  const roles = payload.roles || [];
  if (roles.includes('ROLE_ADMIN')) return 'ADMIN';
  if (roles.includes('ROLE_USER')) return 'USER';
  return null;
}

export default function AuthGuard({ children, requireAdmin = false }) {
  const location = useLocation();
  const token = getToken();

  if (!token || !isTokenValid(token)) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (requireAdmin && getRole(token) !== 'ADMIN') {
    return <Navigate to="/unauthorized" replace />;
  }

  return children;
}
