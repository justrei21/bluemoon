import { Button, Result } from 'antd';
import { Navigate, Route, Routes, useNavigate } from 'react-router-dom';
import AuthGuard from '../guards/AuthGuard.jsx';
import AdminLayout from '../layouts/AdminLayout.jsx';
import AuthLayout from '../layouts/AuthLayout.jsx';
import UserLayout from '../layouts/UserLayout.jsx';
import { getAuthSession } from '../utils/authStorage.js';
import { financeAdminRoutes } from './financeRoutes.jsx';
import { phase3AdminRoutes, phase3PortalRoutes, phase3PublicRoutes } from './phase3Routes.jsx';
import { portalFinanceRoutes } from './portalFinanceRoutes.jsx';
import { portalResidenceRoutes } from './portalResidenceRoutes.jsx';
import {
  accountRoutes,
  authPublicRoutes,
  residenceAdminRoutes,
} from './residenceRoutes.jsx';

function HomeRedirect() {
  const session = getAuthSession();
  if (!session) {
    return <Navigate to="/login" replace />;
  }
  if (session.role === 'ADMIN') {
    return <Navigate to="/admin/dashboard" replace />;
  }
  return <Navigate to="/portal/apartment" replace />;
}

function ForbiddenPage() {
  const navigate = useNavigate();
  return (
    <Result
      status="403"
      title="403"
      subTitle="Bạn không có quyền truy cập trang này."
      extra={
        <Button type="primary" onClick={() => navigate('/', { replace: true })}>
          Về trang chính
        </Button>
      }
    />
  );
}

function NotFoundPage() {
  const navigate = useNavigate();
  return (
    <Result
      status="404"
      title="404"
      subTitle="Không tìm thấy trang yêu cầu."
      extra={
        <Button type="primary" onClick={() => navigate('/', { replace: true })}>
          Về trang chính
        </Button>
      }
    />
  );
}

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<HomeRedirect />} />

      <Route element={<AuthLayout />}>
        {authPublicRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
        {phase3PublicRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
      </Route>

      <Route
        path="/admin"
        element={
          <AuthGuard allowedRoles={['ADMIN']}>
            <AdminLayout />
          </AuthGuard>
        }
      >
        <Route index element={<Navigate to="/admin/dashboard" replace />} />
        {financeAdminRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
        {residenceAdminRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
        {phase3AdminRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
      </Route>

      <Route
        element={
          <AuthGuard allowedRoles={['USER']}>
            <UserLayout />
          </AuthGuard>
        }
      >
        {portalResidenceRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
        {portalFinanceRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
        {phase3PortalRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
      </Route>

      <Route
        element={
          <AuthGuard allowedRoles={['USER', 'ADMIN']}>
            <UserLayout />
          </AuthGuard>
        }
      >
        {accountRoutes.map((route) => (
          <Route key={route.path} path={route.path} element={route.element} />
        ))}
      </Route>

      <Route path="/forbidden" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
