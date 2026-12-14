import { useCallback, useEffect, useState } from 'react';
import { ReloadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, DatePicker, Segmented, Space, Table, Tag, Typography, message } from 'antd';
import {
  ignoreBankTransaction,
  listBankTransactions,
  resolveBankTransaction,
} from '../../../api/reconciliationApi.js';
import { formatCurrencyVnd, formatDateTime } from '../../../utils/format.js';
import ReviewTransactionModal from '../components/ReviewTransactionModal.jsx';

const { Title, Text } = Typography;
const PAGE_SIZE = 20;

const STATUS_META = {
  NEEDS_REVIEW: { color: 'orange', label: 'Cần xử lý' },
  MATCHED: { color: 'green', label: 'Tự khớp' },
  RESOLVED: { color: 'blue', label: 'Đã xử lý' },
  IGNORED: { color: 'default', label: 'Đã bỏ qua' },
};
const STATUS_OPTIONS = Object.entries(STATUS_META).map(([value, meta]) => ({ value, label: meta.label }));
const CLOSED_REVIEW = { mode: null, transaction: null };

function errorMessage(error, fallback) {
  return error?.response?.data?.error?.message || fallback;
}

export default function ReconciliationPage() {
  const [status, setStatus] = useState('NEEDS_REVIEW');
  const [range, setRange] = useState(null);
  const [data, setData] = useState({ items: [], page: 0, totalItems: 0 });
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const [review, setReview] = useState(CLOSED_REVIEW);
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(
    async (page = 0) => {
      setLoading(true);
      setLoadError(null);
      try {
        const result = await listBankTransactions({
          page,
          size: PAGE_SIZE,
          status,
          fromDate: range?.[0]?.format('YYYY-MM-DD'),
          toDate: range?.[1]?.format('YYYY-MM-DD'),
        });
        setData({ items: result.items ?? [], page: result.page ?? page, totalItems: result.totalItems ?? 0 });
      } catch (error) {
        setLoadError(errorMessage(error, 'Không tải được danh sách giao dịch.'));
      } finally {
        setLoading(false);
      }
    },
    [status, range],
  );

  useEffect(() => {
    load(0);
  }, [load]);

  const handleSubmit = async (payload) => {
    const { mode, transaction } = review;
    setSubmitting(true);
    try {
      if (mode === 'resolve') {
        await resolveBankTransaction(transaction.id, payload);
        message.success('Đã gạch nợ giao dịch thành công.');
      } else {
        await ignoreBankTransaction(transaction.id, payload);
        message.success('Đã bỏ qua giao dịch.');
      }
      setReview(CLOSED_REVIEW);
      load(data.page);
    } catch (error) {
      message.error(errorMessage(error, 'Không xử lý được giao dịch.'));
    } finally {
      setSubmitting(false);
    }
  };

  const columns = [
    { title: 'Thời gian', dataIndex: 'transactionTime', render: formatDateTime, width: 150 },
    { title: 'Mã GD', dataIndex: 'providerTransactionId', width: 110 },
    {
      title: 'Loại',
      dataIndex: 'transferType',
      width: 70,
      render: (t) => <Tag color={t === 'in' ? 'green' : 'red'}>{t === 'in' ? 'Vào' : 'Ra'}</Tag>,
    },
    { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatCurrencyVnd, width: 130 },
    { title: 'Nội dung', dataIndex: 'content', ellipsis: true, render: (v) => v || '—' },
    { title: 'Mã RF khớp', dataIndex: 'matchedReferenceCode', render: (v) => (v ? <Text code>{v}</Text> : '—') },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      width: 110,
      render: (s) => <Tag color={STATUS_META[s]?.color}>{STATUS_META[s]?.label ?? s}</Tag>,
    },
    { title: 'Ghi chú', dataIndex: 'reviewNote', ellipsis: true, render: (v) => v || '—' },
    {
      title: 'Thao tác',
      key: 'actions',
      width: 150,
      render: (_, row) =>
        row.status === 'NEEDS_REVIEW' ? (
          <Space>
            {row.transferType === 'in' ? (
              <Button size="small" type="primary" onClick={() => setReview({ mode: 'resolve', transaction: row })}>
                Xử lý
              </Button>
            ) : null}
            <Button size="small" danger onClick={() => setReview({ mode: 'ignore', transaction: row })}>
              Bỏ qua
            </Button>
          </Space>
        ) : null,
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        Đối soát giao dịch SePay
      </Title>
      <Text type="secondary">
        Giao dịch không tự khớp (sai mã RF, sai số tiền, khoản đã thanh toán...) nằm ở trạng thái “Cần xử lý”.
      </Text>
      <Card style={{ marginTop: 16 }}>
        <Space wrap style={{ marginBottom: 16 }}>
          <Segmented options={STATUS_OPTIONS} value={status} onChange={setStatus} />
          <DatePicker.RangePicker format="DD/MM/YYYY" value={range} onChange={setRange} allowEmpty={[true, true]} />
          <Button icon={<ReloadOutlined />} onClick={() => load(data.page)}>
            Tải lại
          </Button>
        </Space>
        {loadError ? <Alert type="error" showIcon message={loadError} style={{ marginBottom: 16 }} /> : null}
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          columns={columns}
          dataSource={data.items}
          scroll={{ x: 1100 }}
          pagination={{
            current: data.page + 1,
            pageSize: PAGE_SIZE,
            total: data.totalItems,
            showSizeChanger: false,
            onChange: (page) => load(page - 1),
          }}
        />
      </Card>
      <ReviewTransactionModal
        mode={review.mode}
        transaction={review.transaction}
        submitting={submitting}
        onCancel={() => setReview(CLOSED_REVIEW)}
        onSubmit={handleSubmit}
      />
    </div>
  );
}
