/**
 * AdminLayout: layout chính cho các trang admin.
 * Sidebar đọc menu từ financeRoutes và residenceRoutes để 2 nhóm không conflict.
 */
import { Layout, Menu, Typography } from 'antd';
import {
  FileTextOutlined,
  DollarOutlined,
} from '@ant-design/icons';
import { Link, Outlet, useLocation } from 'react-router-dom';
import { clearToken } from '../api/client';

const { Sider, Content, Header } = Layout;
const { Text } = Typography;

const financeMenuItems = [
  {
    key: '/admin/billing/invoices',
    icon: <FileTextOutlined />,
    label: <Link to="/admin/billing/invoices">Khoản thu & Hóa đơn</Link>,
  },
  {
    key: '/admin/payment',
    icon: <DollarOutlined />,
    label: <Link to="/admin/payment">Thu phí</Link>,
  },
];

export default function AdminLayout() {
  const location = useLocation();
  const selectedKey = financeMenuItems
    .map((i) => i.key)
    .find((k) => location.pathname.startsWith(k)) || '';

  function handleLogout() {
    clearToken();
    window.location.href = '/login';
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider width={220} theme="dark">
        <div style={{ padding: '16px', textAlign: 'center' }}>
          <Text strong style={{ color: '#fff', fontSize: 16 }}>
            BlueMoon
          </Text>
        </div>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[selectedKey]}
          items={financeMenuItems}
        />
      </Sider>

      <Layout>
        <Header
          style={{
            background: '#fff',
            padding: '0 24px',
            display: 'flex',
            justifyContent: 'flex-end',
            alignItems: 'center',
          }}
        >
          <Text
            style={{ cursor: 'pointer', color: '#1677ff' }}
            onClick={handleLogout}
          >
            Đăng xuất
          </Text>
        </Header>

        <Content style={{ margin: 24 }}>
          <Outlet />
        </Content>
      </Layout>
    </Layout>
  );
}
