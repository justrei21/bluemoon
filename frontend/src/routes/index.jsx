/**
 * routes/index.jsx — Cấu hình routing chính.
 * Kết hợp financeRoutes (Nhóm A) và residenceRoutes (Nhóm B).
 */
import { createBrowserRouter, Navigate } from 'react-router-dom';
import AdminLayout from '../layouts/AdminLayout';
import AuthGuard from '../guards/AuthGuard';
import { financeRoutes } from './financeRoutes';
import { residenceRoutes } from './residenceRoutes';

const adminChildren = [...financeRoutes, ...residenceRoutes];

const router = createBrowserRouter([
  {
    path: '/',
    element: <Navigate to="/admin/billing/invoices" replace />,
  },
  {
    path: '/login',
    lazy: () => import('../features/auth/pages/LoginPage').then((m) => ({ Component: m.default })),
  },
  {
    path: '/unauthorized',
    element: (
      <div style={{ padding: 32, textAlign: 'center' }}>
        <h2>403 — Bạn không có quyền truy cập trang này.</h2>
      </div>
    ),
  },
  {
    path: '/admin',
    element: (
      <AuthGuard requireAdmin>
        <AdminLayout />
      </AuthGuard>
    ),
    children: adminChildren,
  },
]);

export default router;
