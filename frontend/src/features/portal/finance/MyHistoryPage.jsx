import { useEffect, useState } from 'react';
import { Alert, Card, Table, Tabs, Typography } from 'antd';
import { listMyPayments } from '../../../api/portalFinanceApi.js';
import { formatCurrencyVnd, formatDateTime } from '../../../utils/format.js';
import PortalContributionTab from './PortalContributionTab.jsx';
import { PAYMENT_METHOD_LABELS, apiErrorMessage } from './financeLabels.js';

const { Title } = Typography;

function describeTarget(payment) {
  if (payment.invoiceId) return `Hóa đơn tổng #${payment.invoiceId}`;
  if (payment.billId) return `Khoản thu #${payment.billId}`;
  return 'Đóng góp tự nguyện';
}

const PAYMENT_COLUMNS = [
  { title: 'Thời gian', dataIndex: 'paidAt', render: formatDateTime },
  { title: 'Nội dung', key: 'target', render: (_, row) => describeTarget(row) },
  { title: 'Người nộp', dataIndex: 'payerName' },
  { title: 'Hình thức', dataIndex: 'method', render: (m) => PAYMENT_METHOD_LABELS[m] ?? m },
  { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatCurrencyVnd },
  { title: 'Ghi chú', dataIndex: 'note', render: (v) => v || '—' },
];

function PaymentHistoryTab() {
  const [payments, setPayments] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    listMyPayments()
      .then((data) => {
        if (!cancelled) setPayments(data);
      })
      .catch((err) => {
        if (!cancelled) setError(apiErrorMessage(err, 'Không tải được lịch sử thanh toán.'));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <>
      {error ? <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} /> : null}
      <Table
        rowKey="paymentId"
        size="small"
        loading={loading}
        columns={PAYMENT_COLUMNS}
        dataSource={payments}
        pagination={{ pageSize: 10, showSizeChanger: false }}
      />
    </>
  );
}

export default function MyHistoryPage() {
  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        Lịch sử thanh toán & Đóng góp
      </Title>
      <Card>
        <Tabs
          destroyInactiveTabPane
          items={[
            { key: 'payments', label: 'Lịch sử thanh toán', children: <PaymentHistoryTab /> },
            { key: 'contributions', label: 'Đóng góp tự nguyện', children: <PortalContributionTab /> },
          ]}
        />
      </Card>
    </div>
  );
}
