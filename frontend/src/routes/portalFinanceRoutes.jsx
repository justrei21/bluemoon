import { Card, Typography } from 'antd';

const { Title, Paragraph } = Typography;

/**
 * Temporary Phase 2 integration stubs owned by Group 2 (feat/P2-group2-finance-sepay-report).
 * Replace both stubs with real pages before merging Phase 2 back into dev.
 */
function PortalFinanceStub({ title, description }) {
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

export const portalFinanceRoutes = [
  {
    path: '/portal/bills',
    element: (
      <PortalFinanceStub
        title="Hóa đơn & Đóng góp"
        description="Màn hình hóa đơn, thanh toán QR SePay và đóng góp (Nhóm 2) sẽ thay thế stub này."
      />
    ),
  },
  {
    path: '/portal/history',
    element: (
      <PortalFinanceStub
        title="Lịch sử thanh toán & đóng góp"
        description="Màn hình lịch sử thanh toán và đóng góp (Nhóm 2) sẽ thay thế stub này."
      />
    ),
  },
];
