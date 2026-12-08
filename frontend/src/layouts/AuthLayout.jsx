import { Card, Layout, Space, Typography } from 'antd';
import { Link, Outlet } from 'react-router-dom';

const { Content } = Layout;
const { Title, Text } = Typography;

export default function AuthLayout() {
  return (
    <Layout style={{ minHeight: '100vh', background: '#f5f5f5' }}>
      <Content
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          padding: 24,
        }}
      >
        <Card style={{ width: '100%', maxWidth: 440 }}>
          <Space direction="vertical" size="middle" style={{ width: '100%' }}>
            <div style={{ textAlign: 'center' }}>
              <Title level={3} style={{ marginBottom: 4 }}>
                BlueMoon
              </Title>
              <Text type="secondary">Quản lý thu phí và cư dân chung cư</Text>
            </div>
            <Outlet />
            <div style={{ textAlign: 'center' }}>
              <Space split="|">
                <Link to="/login">Đăng nhập</Link>
                <Link to="/register">Đăng ký</Link>
              </Space>
            </div>
          </Space>
        </Card>
      </Content>
    </Layout>
  );
}
