import { MessageOutlined } from '@ant-design/icons';
import AdminComplaintsPage from '../features/complaint/pages/AdminComplaintsPage.jsx';
import UserComplaintsPage from '../features/complaint/pages/UserComplaintsPage.jsx';

/**
 * Route & menu Phase 3. P3-01: Phản ánh cư dân.
 */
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
