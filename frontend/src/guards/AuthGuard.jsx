import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { clearAuthSession, getAuthSession } from '../utils/authStorage.js';

export default function AuthGuard({ allowedRoles, children }) {
  const location = useLocation();
  const session = getAuthSession();

  if (!session) {
    clearAuthSession();
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (
    Array.isArray(allowedRoles) &&
    allowedRoles.length > 0 &&
    !allowedRoles.includes(session.role)
  ) {
    return <Navigate to="/forbidden" replace />;
  }

  return children ?? <Outlet />;
}
