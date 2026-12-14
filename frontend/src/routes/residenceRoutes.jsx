import {
  ApartmentOutlined,
  AuditOutlined,
  BellOutlined,
  CarOutlined,
  HomeOutlined,
  IdcardOutlined,
  ScheduleOutlined,
  TeamOutlined,
} from '@ant-design/icons';
import ApartmentManagementPage from '../features/apartment/pages/ApartmentManagementPage.jsx';
import AuditLogPage from '../features/audit/pages/AuditLogPage.jsx';
import ChangePasswordPage from '../features/auth/pages/ChangePasswordPage.jsx';
import LoginPage from '../features/auth/pages/LoginPage.jsx';
import ProfilePage from '../features/auth/pages/ProfilePage.jsx';
import RegisterPage from '../features/auth/pages/RegisterPage.jsx';
import HouseholdManagementPage from '../features/household/pages/HouseholdManagementPage.jsx';
import AdminNotificationsPage from '../features/notification/pages/AdminNotificationsPage.jsx';
import ResidentManagementPage from '../features/resident/pages/ResidentManagementPage.jsx';
import TemporaryStayPage from '../features/resident/pages/TemporaryStayPage.jsx';
import UserManagementPage from '../features/user/pages/UserManagementPage.jsx';
import VehicleManagementPage from '../features/vehicle/pages/VehicleManagementPage.jsx';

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
    key: '/admin/notifications',
    icon: <BellOutlined />,
    label: 'Thông báo',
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
    element: <ResidentManagementPage />,
  },
  {
    path: 'temporary-stays',
    element: <TemporaryStayPage />,
  },
  {
    path: 'vehicles',
    element: <VehicleManagementPage />,
  },
  {
    path: 'notifications',
    element: <AdminNotificationsPage />,
  },
  {
    path: 'audit-logs',
    element: <AuditLogPage />,
  },
];
