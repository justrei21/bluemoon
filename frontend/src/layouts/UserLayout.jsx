import {
  BellOutlined,
  DashboardOutlined,
  FileTextOutlined,
  HistoryOutlined,
  HomeOutlined,
  KeyOutlined,
  LogoutOutlined,
  MessageOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { Button, Layout, Space, Tag, Typography } from 'antd';
import { useEffect, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  AUTH_UPDATED_EVENT,
  clearAuthSession,
  getAuthSession,
} from '../utils/authStorage.js';

const { Header, Content } = Layout;
const { Title, Text } = Typography;

const PORTAL_NAV_ITEMS = [
  { path: '/portal/apartment', label: 'Căn hộ của tôi', icon: <HomeOutlined /> },
  { path: '/portal/bills', label: 'Hóa đơn & Đóng góp', icon: <FileTextOutlined /> },
  { path: '/portal/history', label: 'Lịch sử', icon: <HistoryOutlined /> },
  { path: '/portal/notifications', label: 'Thông báo', icon: <BellOutlined /> },
  { path: '/portal/complaints', label: 'Phản ánh', icon: <MessageOutlined /> },
];

export default function UserLayout() {
  const navigate = useNavigate();
  const location = useLocation();
  const [session, setSession] = useState(() => getAuthSession());

  useEffect(() => {
    const syncSession = () => setSession(getAuthSession());
    syncSession();
    window.addEventListener(AUTH_UPDATED_EVENT, syncSession);
    return () => {
      window.removeEventListener(AUTH_UPDATED_EVENT, syncSession);
    };
  }, []);

  const displayName =
    session?.user?.fullName || session?.user?.username || 'Tài khoản';

  const handleLogout = () => {
    clearAuthSession();
    navigate('/login', { replace: true });
  };

  return (
    <Layout style={{ minHeight: '100vh', background: '#f5f5f5' }}>
      <Header
        style={{
          background: '#fff',
          padding: '0 24px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 12,
          flexWrap: 'wrap',
          height: 'auto',
          minHeight: 64,
          lineHeight: 'normal',
          borderBottom: '1px solid #f0f0f0',
        }}
      >
        <Space wrap>
          <Title level={4} style={{ margin: 0 }}>
            BlueMoon
          </Title>
          <Text type="secondary">{displayName}</Text>
          {session?.role ? <Tag>{session.role}</Tag> : null}
        </Space>
        <Space wrap size="small">
          {session?.role === 'USER'
            ? PORTAL_NAV_ITEMS.map((item) => (
                <Button
                  key={item.path}
                  type={location.pathname === item.path ? 'primary' : 'text'}
                  ghost={location.pathname === item.path}
                  icon={item.icon}
                  onClick={() => navigate(item.path)}
                >
                  {item.label}
                </Button>
              ))
            : null}
          {session?.role === 'ADMIN' ? (
            <Button
              type="primary"
              ghost
              icon={<DashboardOutlined />}
              onClick={() => navigate('/admin/dashboard')}
            >
              Trang quản trị
            </Button>
          ) : null}
          <Button
            type="text"
            icon={<UserOutlined />}
            onClick={() => navigate('/profile')}
          >
            Hồ sơ
          </Button>
          <Button
            type="text"
            icon={<KeyOutlined />}
            onClick={() => navigate('/change-password')}
          >
            Đổi mật khẩu
          </Button>
          <Button
            type="text"
            danger
            icon={<LogoutOutlined />}
            onClick={handleLogout}
          >
            Đăng xuất
          </Button>
        </Space>
      </Header>
      <Content style={{ maxWidth: 1120, width: '100%', margin: '24px auto', padding: '0 16px' }}>
        <Outlet />
      </Content>
    </Layout>
  );
}
