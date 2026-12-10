import { Card, Col, Row, Statistic, Typography } from 'antd';
import { useEffect, useState } from 'react';
import { getBillingStats, getContributionStats } from '../../../api/statisticsApi.js';
import { formatCurrencyVnd } from '../../../utils/format.js';

const { Title } = Typography;

export default function DashboardPage() {
  const [billing, setBilling] = useState(null);
  const [contributions, setContributions] = useState([]);

  useEffect(() => {
    const now = new Date();
    getBillingStats(now.getFullYear(), now.getMonth() + 1)
      .then(r => setBilling(r.data)).catch(() => {});
    getContributionStats()
      .then(r => setContributions(r.data ?? [])).catch(() => {});
  }, []);

  const totalContributed = contributions.reduce((s, c) => s + Number(c.currentAmount ?? 0), 0);
  const activeCampaigns = contributions.filter(c => c.progressPercent < 100).length;

  return (
    <div>
      <Title level={4}>Tổng quan quản trị</Title>
      <Row gutter={[16, 16]}>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Phải thu tháng này" value={billing ? formatCurrencyVnd(billing.totalDue) : '—'} /></Card>
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Đã thu tháng này" value={billing ? formatCurrencyVnd(billing.totalPaid) : '—'} valueStyle={{ color: '#52c41a' }} /></Card>
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Tỷ lệ thu" value={billing ? billing.collectionRate : '—'} suffix="%" precision={1} /></Card>
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Quá hạn" value={billing ? formatCurrencyVnd(billing.totalOverdue) : '—'} valueStyle={{ color: '#ff4d4f' }} /></Card>
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Tổng quỹ đã thu" value={formatCurrencyVnd(totalContributed)} valueStyle={{ color: '#1890ff' }} /></Card>
        </Col>
        <Col xs={24} sm={12} lg={6}>
          <Card><Statistic title="Đợt đóng góp đang chạy" value={activeCampaigns} suffix="đợt" /></Card>
        </Col>
      </Row>
    </div>
  );
}
