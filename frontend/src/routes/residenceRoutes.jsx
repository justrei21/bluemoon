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
    element: (
      <PlaceholderPage
        title="Đăng nhập"
        taskCode="B1-01"
        description="Biểu mẫu đăng nhập tài khoản BlueMoon sẽ triển khai ở task B1-01."
      />
    ),
  },
  {
    path: '/register',
    element: (
      <PlaceholderPage
        title="Đăng ký tài khoản cư dân"
        taskCode="B1-01"
        description="Biểu mẫu đăng ký tài khoản chờ Ban quản trị duyệt."
      />
    ),
  },
];

export const accountRoutes = [
  {
    path: '/profile',
    element: (
      <PlaceholderPage
        title="Hồ sơ cá nhân"
        taskCode="B1-01"
        description="Xem và cập nhật thông tin liên hệ của tài khoản hiện tại."
      />
    ),
  },
  {
    path: '/change-password',
    element: (
      <PlaceholderPage
        title="Đổi mật khẩu"
        taskCode="B1-01"
        description="Thay đổi mật khẩu và vô hiệu hóa phiên đăng nhập cũ."
      />
    ),
  },
];

export const residenceAdminRoutes = [
  {
    path: 'users',
    element: (
      <PlaceholderPage
        title="Quản lý Tài khoản"
        taskCode="B1-02"
        description="Duyệt, khóa, liên kết nhân khẩu và tạo tài khoản ADMIN."
      />
    ),
  },
  {
    path: 'apartments',
    element: (
      <PlaceholderPage
        title="Quản lý Căn hộ"
        taskCode="B1-03"
        description="Danh sách 30 tầng / 150 căn hộ theo tầng, loại căn và trạng thái."
      />
    ),
  },
  {
    path: 'households',
    element: (
      <PlaceholderPage
        title="Quản lý Hộ gia đình"
        taskCode="B1-03"
        description="Tạo hộ, đổi chủ hộ và kết thúc hộ gia đình."
      />
    ),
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
    element: (
      <PlaceholderPage
        title="Nhật ký hệ thống (AuditLog)"
        taskCode="B1-02"
        description="Tra cứu nhật ký thao tác quản trị trên hệ thống."
      />
    ),
  },
];
