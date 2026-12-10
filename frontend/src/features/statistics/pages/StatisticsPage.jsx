import { Card, Col, DatePicker, Form, Progress, Row, Statistic, Table, Typography } from 'antd';
import dayjs from 'dayjs';
import { useState } from 'react';
import { Bar, BarChart, CartesianGrid, Cell, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { getBillingStats, getContributionStats } from '../../../api/statisticsApi.js';
import { formatCurrencyVnd } from '../../../utils/format.js';

const { Title } = Typography;

function BillingStats() {
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(false);

  const handlePeriodChange = async (date) => {
    if (!date) { setStats(null); return; }
    setLoading(true);
    try {
      const r = await getBillingStats(date.year(), date.month() + 1);
      setStats(r.data);
    } catch { setStats(null); }
    finally { setLoading(false); }
  };

  const chartData = stats ? [
    { name: 'Phải thu', value: Number(stats.totalDue), color: '#1890ff' },
    { name: 'Đã thu', value: Number(stats.totalPaid), color: '#52c41a' },
    { name: 'Còn nợ', value: Number(stats.totalUnpaid), color: '#faad14' },
    { name: 'Quá hạn', value: Number(stats.totalOverdue), color: '#ff4d4f' },
  ] : [];

  return (
    <Card title="Thống kê thu phí theo kỳ" style={{ marginBottom: 24 }}>
      <Form layout="inline" style={{ marginBottom: 16 }}>
        <Form.Item label="Chọn kỳ (lọc theo kỳ Bill)">
          <DatePicker picker="month" onChange={handlePeriodChange}
            disabledDate={d => d && d > dayjs()} format="MM/YYYY" loading={loading} />
        </Form.Item>
      </Form>
      {stats && (
        <>
          <Row gutter={16} style={{ marginBottom: 24 }}>
            <Col span={6}><Statistic title="Phải thu" value={formatCurrencyVnd(stats.totalDue)} /></Col>
            <Col span={6}><Statistic title="Đã thu" value={formatCurrencyVnd(stats.totalPaid)} valueStyle={{ color: '#52c41a' }} /></Col>
            <Col span={6}><Statistic title="Còn nợ" value={formatCurrencyVnd(stats.totalUnpaid)} valueStyle={{ color: '#faad14' }} /></Col>
            <Col span={6}><Statistic title="Quá hạn" value={formatCurrencyVnd(stats.totalOverdue)} valueStyle={{ color: '#ff4d4f' }} /></Col>
          </Row>
          <Row gutter={16}>
            <Col span={12}>
              <Statistic title="Tỷ lệ thu" value={stats.collectionRate} suffix="%" precision={1} valueStyle={{ color: stats.collectionRate >= 80 ? '#52c41a' : '#faad14' }} />
              <Progress percent={Math.min(stats.collectionRate, 100)} status={stats.collectionRate >= 100 ? 'success' : 'active'} style={{ marginTop: 8 }} />
            </Col>
            <Col span={12}>
              <ResponsiveContainer width="100%" height={160}>
                <BarChart data={chartData}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                  <YAxis tickFormatter={v => `${(v / 1000000).toFixed(1)}M`} tick={{ fontSize: 11 }} />
                  <Tooltip formatter={v => formatCurrencyVnd(v)} />
                  <Bar dataKey="value">
                    {chartData.map((e, i) => <Cell key={i} fill={e.color} />)}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </Col>
          </Row>
        </>
      )}
    </Card>
  );
}

function ContributionStats() {
  const [stats, setStats] = useState(null);
  const [loaded, setLoaded] = useState(false);

  const load = async () => {
    if (loaded) return;
    try { const r = await getContributionStats(); setStats(r.data ?? []); setLoaded(true); }
    catch { setStats([]); }
  };

  if (!loaded) load();

  const cols = [
    { title: 'Tiêu đề đợt', dataIndex: 'title' },
    { title: 'Mục tiêu', dataIndex: 'targetAmount', render: v => v ? formatCurrencyVnd(v) : '—' },
    { title: 'Đã thu', dataIndex: 'currentAmount', render: formatCurrencyVnd },
    { title: 'Lượt đóng', dataIndex: 'paidCount' },
    { title: 'Hộ tham gia', dataIndex: 'uniqueHouseholds' },
    {
      title: 'Tiến độ', dataIndex: 'progressPercent',
      render: (v, row) => row.targetAmount
        ? <Progress percent={Math.min(v, 100)} size="small" format={p => `${p}%`} />
        : '—',
    },
  ];

  return (
    <Card title="Thống kê đóng góp tự nguyện">
      <Table rowKey="contributionId" dataSource={stats ?? []} columns={cols} size="small" pagination={{ pageSize: 10 }} />
    </Card>
  );
}

export default function StatisticsPage() {
  return (
    <div>
      <Title level={4}>Thống kê Thu phí & Đóng góp</Title>
      <BillingStats />
      <ContributionStats />
    </div>
  );
}
