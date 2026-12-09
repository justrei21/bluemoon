import { Card, Space, Tag, Typography } from 'antd';

const { Title, Paragraph } = Typography;

export default function PlaceholderPage({ title, description, taskCode }) {
  return (
    <Card>
      <Space direction="vertical" size="small" style={{ width: '100%' }}>
        <Space align="center" wrap>
          <Title level={4} style={{ margin: 0 }}>
            {title}
          </Title>
          {taskCode ? <Tag color="blue">{taskCode}</Tag> : null}
        </Space>
        <Paragraph type="secondary" style={{ marginBottom: 0 }}>
          {description || 'Màn hình đang trong lộ trình triển khai Phase 1.'}
        </Paragraph>
      </Space>
    </Card>
  );
}
