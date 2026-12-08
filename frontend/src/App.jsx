import { ConfigProvider, Typography } from 'antd';

const { Title, Paragraph } = Typography;

export default function App() {
  return (
    <ConfigProvider>
      <main style={{ maxWidth: 720, margin: '48px auto', padding: '0 16px' }}>
        <Title level={2}>BlueMoon</Title>
        <Paragraph>
          Hệ thống quản lý thu phí và cư dân chung cư BlueMoon (Phase 1).
        </Paragraph>
      </main>
    </ConfigProvider>
  );
}
