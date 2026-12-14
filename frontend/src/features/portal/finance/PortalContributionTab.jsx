import { useCallback, useEffect, useState } from 'react';
import { HeartOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, Input, InputNumber, Modal, Progress, Table, Tag, Typography, message } from 'antd';
import {
  createContributionQr,
  listMyContributions,
  listPortalContributions,
} from '../../../api/portalFinanceApi.js';
import { formatCurrencyVnd, formatDate, formatDateTime } from '../../../utils/format.js';
import PaymentQrModal from './PaymentQrModal.jsx';
import { apiErrorMessage, newIdempotencyKey, statusMeta } from './financeLabels.js';

const { Text } = Typography;
const MIN_AMOUNT = 1000;
const CLOSED_FORM = { open: false, campaign: null, idempotencyKey: null };

function renderStatus(status) {
  const meta = statusMeta(status);
  return <Tag color={meta.color}>{meta.label}</Tag>;
}

function amountFormatter(value) {
  return value ? `${value}`.replace(/\B(?=(\d{3})+(?!\d))/g, '.') : '';
}

function amountParser(value) {
  return value ? value.replace(/\D/g, '') : '';
}

export default function PortalContributionTab() {
  const [form] = Form.useForm();
  const [campaigns, setCampaigns] = useState([]);
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const [formState, setFormState] = useState(CLOSED_FORM);
  const [submitting, setSubmitting] = useState(false);
  const [qr, setQr] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [active, mine] = await Promise.all([listPortalContributions(), listMyContributions()]);
      setCampaigns(active);
      setRecords(mine);
    } catch (error) {
      setLoadError(apiErrorMessage(error, 'Không tải được dữ liệu đóng góp.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const titleOf = (contributionId) => campaigns.find((c) => c.id === contributionId)?.title ?? `Đợt #${contributionId}`;

  const openForm = (campaign) => {
    form.resetFields();
    setFormState({ open: true, campaign, idempotencyKey: newIdempotencyKey() });
  };

  const handleSubmit = async () => {
    let values;
    try {
      values = await form.validateFields();
    } catch {
      return; // lỗi hiển thị ngay dưới trường nhập
    }
    setSubmitting(true);
    try {
      const data = await createContributionQr(formState.campaign.id, {
        amount: values.amount,
        payerName: values.payerName,
        idempotencyKey: formState.idempotencyKey,
      });
      setFormState(CLOSED_FORM);
      setQr(data);
    } catch (error) {
      message.error(apiErrorMessage(error, 'Không tạo được mã QR đóng góp.'));
    } finally {
      setSubmitting(false);
    }
  };

  const checkStatus = useCallback(async () => {
    const mine = await listMyContributions();
    setRecords(mine);
    return mine.find((record) => record.id === qr?.targetId)?.status ?? null;
  }, [qr]);

  const closeQr = () => {
    setQr(null);
    load();
  };

  const campaignColumns = [
    { title: 'Đợt đóng góp', dataIndex: 'title' },
    { title: 'Loại quỹ', dataIndex: 'contributionTypeName' },
    { title: 'Thời gian', key: 'time', render: (_, row) => `${formatDate(row.startDate)} → ${formatDate(row.endDate)}` },
    {
      title: 'Đã quyên góp',
      key: 'progress',
      render: (_, row) =>
        row.targetAmount ? (
          <div style={{ minWidth: 160 }}>
            <Text>{`${formatCurrencyVnd(row.currentAmount)} / ${formatCurrencyVnd(row.targetAmount)}`}</Text>
            <Progress
              size="small"
              showInfo={false}
              percent={Math.min(100, (Number(row.currentAmount) / Number(row.targetAmount)) * 100)}
            />
          </div>
        ) : (
          formatCurrencyVnd(row.currentAmount)
        ),
    },
    { title: 'Trạng thái', dataIndex: 'status', render: renderStatus },
    {
      title: '',
      key: 'actions',
      render: (_, row) =>
        row.status === 'ACTIVE' ? (
          <Button size="small" type="primary" icon={<HeartOutlined />} onClick={() => openForm(row)}>
            Đóng góp
          </Button>
        ) : null,
    },
  ];

  const recordColumns = [
    { title: 'Đợt đóng góp', dataIndex: 'contributionId', render: titleOf },
    { title: 'Người nộp', dataIndex: 'payerName' },
    { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatCurrencyVnd },
    { title: 'Mã thanh toán', dataIndex: 'paymentReferenceCode', render: (v) => (v ? <Text code>{v}</Text> : '—') },
    { title: 'Ngày tạo', dataIndex: 'createdAt', render: formatDateTime },
    { title: 'Trạng thái', dataIndex: 'status', render: renderStatus },
  ];

  return (
    <>
      {loadError ? (
        <Alert type="error" showIcon closable message={loadError} onClose={() => setLoadError(null)} style={{ marginBottom: 16 }} />
      ) : null}
      <Card size="small" title="Các đợt đóng góp" style={{ marginBottom: 16 }}>
        <Table rowKey="id" size="small" loading={loading} columns={campaignColumns} dataSource={campaigns} pagination={false} />
      </Card>
      <Card size="small" title="Lịch sử đóng góp của hộ">
        <Table rowKey="id" size="small" loading={loading} columns={recordColumns} dataSource={records} pagination={{ pageSize: 10 }} />
      </Card>

      <Modal
        title={`Đóng góp — ${formState.campaign?.title ?? ''}`}
        open={formState.open}
        okText="Lấy mã QR"
        cancelText="Hủy"
        confirmLoading={submitting}
        onOk={handleSubmit}
        onCancel={() => setFormState(CLOSED_FORM)}
        destroyOnClose
      >
        <Form form={form} layout="vertical" preserve={false}>
          <Form.Item
            name="amount"
            label="Số tiền đóng góp (đ)"
            rules={[
              { required: true, message: 'Vui lòng nhập số tiền' },
              { type: 'number', min: MIN_AMOUNT, message: `Số tiền tối thiểu ${formatCurrencyVnd(MIN_AMOUNT)}` },
            ]}
          >
            <InputNumber
              style={{ width: '100%' }}
              min={1}
              precision={0}
              formatter={amountFormatter}
              parser={amountParser}
              placeholder="VD: 200.000"
            />
          </Form.Item>
          <Form.Item name="payerName" label="Tên người đóng góp (không bắt buộc)" rules={[{ max: 150 }]}>
            <Input placeholder="Mặc định dùng tên tài khoản" />
          </Form.Item>
        </Form>
      </Modal>

      <PaymentQrModal open={Boolean(qr)} qr={qr} onClose={closeQr} checkStatus={checkStatus} />
    </>
  );
}
