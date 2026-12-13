import { Card, Typography } from 'antd';

const { Title, Paragraph } = Typography;

/**
 * Temporary Phase 2 integration stubs owned by Group 1 (feat/P2-group1-residence-notify).
 * Replace both stubs with real pages before merging Phase 2 back into dev.
 */
function PortalResidenceStub({ title, description }) {
  return (
    <Card>
      <Title level={4} style={{ marginTop: 0 }}>
        {title}
      </Title>
      <Paragraph type="secondary" style={{ marginBottom: 0 }}>
        {description}
      </Paragraph>
    </Card>
  );
}

export const portalResidenceRoutes = [
  {
    path: '/portal/apartment',
    element: (
      <PortalResidenceStub
        title="Căn hộ của tôi"
        description="Màn hình cổng cư dân (Nhóm 1 — Portal Residence) sẽ thay thế stub này."
      />
    ),
  },
  {
    path: '/portal/notifications',
    element: (
      <PortalResidenceStub
        title="Thông báo"
        description="Hộp thư thông báo cư dân (Nhóm 1 — Notifications) sẽ thay thế stub này."
      />
    ),
  },
];
