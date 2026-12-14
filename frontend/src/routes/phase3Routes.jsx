import { MessageOutlined } from '@ant-design/icons';
import ForgotPasswordPage from '../features/auth/pages/ForgotPasswordPage.jsx';
import ResetPasswordPage from '../features/auth/pages/ResetPasswordPage.jsx';
import AdminComplaintsPage from '../features/complaint/pages/AdminComplaintsPage.jsx';
import UserComplaintsPage from '../features/complaint/pages/UserComplaintsPage.jsx';

/**
 * Route & menu Phase 3. P3-01: Phản ánh cư dân. P3-02: Quên / đặt lại mật khẩu (public, trong AuthLayout).
 */
export const phase3PublicRoutes = [
  {
    path: '/forgot-password',
    element: <ForgotPasswordPage />,
  },
  {
    path: '/reset-password',
    element: <ResetPasswordPage />,
  },
];

export const phase3AdminMenuItems = [
  {
    key: '/admin/complaints',
    icon: <MessageOutlined />,
    label: 'Phản ánh cư dân',
  },
];

export const phase3AdminRoutes = [
  {
    path: 'complaints',
    element: <AdminComplaintsPage />,
  },
];

export const phase3PortalRoutes = [
  {
    path: '/portal/complaints',
    element: <UserComplaintsPage />,
  },
];
