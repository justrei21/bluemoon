import {
  ApartmentOutlined,
  AuditOutlined,
  CarOutlined,
  HomeOutlined,
  IdcardOutlined,
  ScheduleOutlined,
  TeamOutlined,
} from '@ant-design/icons';
import PlaceholderPage from '../components/PlaceholderPage.jsx';
import ApartmentManagementPage from '../features/apartment/pages/ApartmentManagementPage.jsx';
import AuditLogPage from '../features/audit/pages/AuditLogPage.jsx';
import ChangePasswordPage from '../features/auth/pages/ChangePasswordPage.jsx';
import LoginPage from '../features/auth/pages/LoginPage.jsx';
import ProfilePage from '../features/auth/pages/ProfilePage.jsx';
import RegisterPage from '../features/auth/pages/RegisterPage.jsx';
import HouseholdManagementPage from '../features/household/pages/HouseholdManagementPage.jsx';
import UserManagementPage from '../features/user/pages/UserManagementPage.jsx';

export const residenceMenuItems = [
  {
    key: '/admin/users',
    icon: <TeamOutlined />,
    label: 'Tài khoản',
  },
  {
    key: '/admin/apartments',
    icon: <ApartmentOutlined />,
    label: 'Căn hộ',
  },
  {
    key: '/admin/households',
    icon: <HomeOutlined />,
    label: 'Hộ gia đình',
  },
  {
    key: '/admin/residents',
    icon: <IdcardOutlined />,
    label: 'Nhân khẩu & Biến đổi',
  },
  {
    key: '/admin/temporary-stays',
    icon: <ScheduleOutlined />,
    label: 'Tạm trú & Tạm vắng',
  },
  {
    key: '/admin/vehicles',
    icon: <CarOutlined />,
    label: 'Phương tiện',
  },
  {
    key: '/admin/audit-logs',
    icon: <AuditOutlined />,
    label: 'Nhật ký hệ thống',
  },
];

export const authPublicRoutes = [
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/register',
    element: <RegisterPage />,
  },
];

export const accountRoutes = [
  {
    path: '/profile',
    element: <ProfilePage />,
  },
  {
    path: '/change-password',
    element: <ChangePasswordPage />,
  },
];

export const residenceAdminRoutes = [
  {
    path: 'users',
    element: <UserManagementPage />,
  },
  {
    path: 'apartments',
    element: <ApartmentManagementPage />,
  },
  {
    path: 'households',
    element: <HouseholdManagementPage />,
  },
  {
    path: 'residents',
    element: (
      <PlaceholderPage
        title="Nhân khẩu & Biến đổi nhân khẩu"
        taskCode="B2-01"
        description="Tra cứu đa tiêu chí nhân khẩu và ghi nhận lịch sử biến đổi."
      />
    ),
  },
  {
    path: 'temporary-stays',
    element: (
      <PlaceholderPage
        title="Tạm trú & Tạm vắng"
        taskCode="B2-02"
        description="Quản lý đăng ký, kết thúc và tra cứu tạm trú, tạm vắng."
      />
    ),
  },
  {
    path: 'vehicles',
    element: (
      <PlaceholderPage
        title="Quản lý Phương tiện"
        taskCode="B2-03"
        description="Đăng ký và hủy phương tiện xe máy, ô tô theo hộ gia đình."
      />
    ),
  },
  {
    path: 'audit-logs',
    element: <AuditLogPage />,
  },
];
