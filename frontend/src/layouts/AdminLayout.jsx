import { KeyOutlined, LogoutOutlined, UserOutlined } from '@ant-design/icons';
import { Button, Layout, Menu, Space, Tag, Typography } from 'antd';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { financeMenuItems } from '../routes/financeRoutes.jsx';
import { phase3AdminMenuItems } from '../routes/phase3Routes.jsx';
import { residenceMenuItems } from '../routes/residenceRoutes.jsx';
import { clearAuthSession, getAuthSession } from '../utils/authStorage.js';

const { Header, Sider, Content } = Layout;
const { Title, Text } = Typography;

const sidebarMenuItems = [
  {
    key: 'group-finance',
    type: 'group',
    label: 'Tài chính & Thu phí',
    children: financeMenuItems,
  },
  {
    key: 'group-residence',
    type: 'group',
    label: 'Cư dân & Hệ thống',
    children: residenceMenuItems,
  },
  {
    key: 'group-support',
    type: 'group',
    label: 'Hỗ trợ cư dân',
    children: phase3AdminMenuItems,
  },
];

export default function AdminLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const session = getAuthSession();
  const displayName =
    session?.user?.fullName || session?.user?.username || 'Ban quản trị';

  const handleLogout = () => {
    clearAuthSession();
    navigate('/login', { replace: true });
  };

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={256} theme="light" breakpoint="lg" collapsedWidth={64}>
        <div
          style={{
            height: 64,
            display: 'flex',
            alignItems: 'center',
            padding: '0 20px',
            borderBottom: '1px solid #f0f0f0',
          }}
        >
          <Title level={4} style={{ margin: 0 }}>
            BlueMoon
          </Title>
        </div>
        <Menu
          mode="inline"
          selectedKeys={[location.pathname]}
          items={sidebarMenuItems}
          onClick={({ key }) => navigate(key)}
          style={{ borderInlineEnd: 0 }}
        />
      </Sider>
      <Layout>
        <Header
          style={{
            background: '#fff',
            padding: '0 24px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            borderBottom: '1px solid #f0f0f0',
          }}
        >
          <Space>
            <Text strong>{displayName}</Text>
            <Tag color="blue">{session?.role || 'ADMIN'}</Tag>
          </Space>
          <Space>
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
        <Content style={{ margin: 24 }}>
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  );
}
