import { Card, Col, Row, Skeleton, Statistic, Typography } from 'antd';
import { formatCurrencyVnd } from '../../../utils/format.js';

const { Text } = Typography;

/**
 * 4 thẻ tổng quan công nợ. Mọi con số lấy nguyên từ `/api/portal/billing-summary`;
 * FE chỉ định dạng hiển thị, không tự cộng/trừ.
 */
export default function BillingSummaryCards({ summary, loading }) {
  const cards = [
    {
      key: 'unpaid',
      title: 'Tổng còn nợ',
      value: summary?.totalUnpaid,
      color: '#d46b08',
      hint: summary
        ? `${summary.unpaidBillCount} khoản thu · ${summary.unpaidInvoiceCount} hóa đơn chưa thanh toán`
        : null,
    },
    { key: 'overdue', title: 'Quá hạn', value: summary?.totalOverdue, color: '#cf1322', hint: 'Đã qua hạn thanh toán' },
    { key: 'paid', title: 'Đã nộp năm nay', value: summary?.totalPaidThisYear, color: '#389e0d', hint: 'Phí đã thanh toán' },
    {
      key: 'contributed',
      title: 'Đã đóng góp',
      value: summary?.totalContributed,
      color: '#1677ff',
      hint: 'Tổng đóng góp tự nguyện',
    },
  ];

  return (
    <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
      {cards.map((card) => (
        <Col key={card.key} xs={24} sm={12} xl={6}>
          <Card size="small" data-testid={`summary-${card.key}`}>
            {loading && !summary ? (
              <Skeleton active paragraph={{ rows: 1 }} />
            ) : (
              <>
                <Statistic
                  title={card.title}
                  value={card.value}
                  formatter={(value) => formatCurrencyVnd(value)}
                  valueStyle={{ color: card.color, fontSize: 22 }}
                />
                {card.hint ? <Text type="secondary">{card.hint}</Text> : null}
              </>
            )}
          </Card>
        </Col>
      ))}
    </Row>
  );
}
