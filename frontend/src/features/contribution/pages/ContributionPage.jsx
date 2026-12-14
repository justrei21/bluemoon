import { PlusOutlined } from '@ant-design/icons';
import {
  Button, Card, DatePicker, Form, Input, InputNumber,
  message, Modal, Select, Space, Table, Tabs, Tag, Typography,
} from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import {
  cancelContribution, closeContribution, createContribution,
  createContributionType, deactivateContributionType,
  listContributionRecords, listContributions, listContributionTypes,
  recordContributionPayment, updateContributionType,
} from '../../../api/contributionApi.js';
import { exportContributionLedger } from '../../../api/reportApi.js';
import ExportReportButton from '../../../components/ExportReportButton.jsx';
import { formatCurrencyVnd, formatDate } from '../../../utils/format.js';

const { Title, Text } = Typography;
const STATUS_COLORS = { ACTIVE: 'green', CLOSED: 'blue', CANCELLED: 'red' };

function createIdempotencyKey() {
  if (typeof globalThis.crypto?.randomUUID === 'function') {
    return globalThis.crypto.randomUUID();
  }
  return `contrib-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function ContributionTypeTab() {
  const [types, setTypes] = useState([]);
  const [loading, setLoading] = useState(false);
  const [modal, setModal] = useState({ open: false, record: null });
  const [form] = Form.useForm();

  const load = async () => {
    setLoading(true);
    try { const r = await listContributionTypes(); setTypes(r.data ?? []); }
    catch { message.error('Không tải được danh sách loại quỹ'); }
    finally { setLoading(false); }
  };

  useEffect(() => { load(); }, []);

  const openCreate = () => { form.resetFields(); setModal({ open: true, record: null }); };
  const openEdit = (rec) => { form.setFieldsValue(rec); setModal({ open: true, record: rec }); };

  const handleSubmit = async () => {
    const vals = await form.validateFields();
    setLoading(true);
    try {
      if (modal.record) await updateContributionType(modal.record.id, vals);
      else await createContributionType(vals);
      message.success('Lưu thành công');
      setModal({ open: false, record: null });
      load();
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Lỗi lưu loại quỹ');
    } finally { setLoading(false); }
  };

  const handleDeactivate = async (id) => {
    try { await deactivateContributionType(id); message.success('Đã tắt loại quỹ'); load(); }
    catch (e) { message.error(e.response?.data?.error?.message || 'Lỗi tắt loại quỹ'); }
  };

  const cols = [
    { title: 'Tên loại quỹ', dataIndex: 'name' },
    { title: 'Mô tả', dataIndex: 'description', render: v => v || '—' },
    { title: 'Trạng thái', dataIndex: 'active', render: v => <Tag color={v ? 'green' : 'default'}>{v ? 'Hoạt động' : 'Tắt'}</Tag> },
    {
      title: 'Hành động', render: (_, row) => (
        <Space>
          <Button size="small" onClick={() => openEdit(row)}>Sửa</Button>
          {row.active && <Button size="small" danger onClick={() => handleDeactivate(row.id)}>Tắt</Button>}
        </Space>
      ),
    },
  ];

  return (
    <>
      <Card extra={<Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>Thêm loại quỹ</Button>}>
        <Table rowKey="id" dataSource={types} columns={cols} loading={loading} pagination={false} size="small" />
      </Card>
      <Modal title={modal.record ? 'Sửa loại quỹ' : 'Thêm loại quỹ'} open={modal.open}
        onOk={handleSubmit} onCancel={() => setModal({ open: false, record: null })} confirmLoading={loading}>
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="Tên" rules={[{ required: true, max: 150 }]}>
            <Input />
          </Form.Item>
          <Form.Item name="description" label="Mô tả">
            <Input.TextArea rows={3} maxLength={1000} showCount />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
}

function ContributionCampaignTab() {
  const [campaigns, setCampaigns] = useState([]);
  const [types, setTypes] = useState([]);
  const [loading, setLoading] = useState(false);
  const [createModal, setCreateModal] = useState(false);
  const [recordModal, setRecordModal] = useState({ open: false, campaign: null });
  const [records, setRecords] = useState([]);
  const [form] = Form.useForm();
  const [recordForm] = Form.useForm();

  const load = async () => {
    setLoading(true);
    try {
      const [cr, tr] = await Promise.all([listContributions(), listContributionTypes()]);
      setCampaigns(cr.data ?? []);
      setTypes((tr.data ?? []).filter(t => t.active));
    } catch { message.error('Không tải được dữ liệu'); }
    finally { setLoading(false); }
  };

  useEffect(() => { load(); }, []);

  const handleCreate = async () => {
    const vals = await form.validateFields();
    setLoading(true);
    try {
      await createContribution({
        contributionTypeId: vals.contributionTypeId,
        title: vals.title,
        startDate: vals.dateRange[0].format('YYYY-MM-DD'),
        endDate: vals.dateRange[1].format('YYYY-MM-DD'),
        targetAmount: vals.targetAmount ?? null,
      });
      message.success('Tạo đợt đóng góp thành công');
      setCreateModal(false);
      form.resetFields();
      load();
    } catch (e) { message.error(e.response?.data?.error?.message || 'Lỗi tạo đợt'); }
    finally { setLoading(false); }
  };

  const handleClose = async (id) => {
    try { await closeContribution(id); message.success('Đã đóng đợt'); load(); }
    catch (e) { message.error(e.response?.data?.error?.message || 'Lỗi đóng đợt'); }
  };

  const handleCancel = async (id) => {
    try { await cancelContribution(id); message.success('Đã hủy đợt'); load(); }
    catch (e) { message.error(e.response?.data?.error?.message || 'Lỗi hủy đợt'); }
  };

  const openRecord = async (campaign) => {
    recordForm.resetFields();
    recordForm.setFieldValue('idempotencyKey', createIdempotencyKey());
    const r = await listContributionRecords(campaign.id);
    setRecords(r.data ?? []);
    setRecordModal({ open: true, campaign });
  };

  const handleRecord = async () => {
    const vals = await recordForm.validateFields();
    setLoading(true);
    try {
      await recordContributionPayment(recordModal.campaign.id, vals);
      message.success('Ghi nhận đóng góp thành công');
      const r = await listContributionRecords(recordModal.campaign.id);
      setRecords(r.data ?? []);
      recordForm.resetFields();
      recordForm.setFieldValue('idempotencyKey', createIdempotencyKey());
      load();
    } catch (e) { message.error(e.response?.data?.error?.message || 'Lỗi ghi nhận'); }
    finally { setLoading(false); }
  };

  const cols = [
    { title: 'Tiêu đề', dataIndex: 'title' },
    { title: 'Loại quỹ', dataIndex: 'contributionTypeName' },
    { title: 'Từ ngày', dataIndex: 'startDate', render: formatDate },
    { title: 'Đến ngày', dataIndex: 'endDate', render: formatDate },
    { title: 'Mục tiêu', dataIndex: 'targetAmount', render: v => v ? formatCurrencyVnd(v) : '—' },
    { title: 'Đã thu', dataIndex: 'currentAmount', render: formatCurrencyVnd },
    { title: 'Trạng thái', dataIndex: 'status', render: s => <Tag color={STATUS_COLORS[s]}>{s}</Tag> },
    {
      title: 'Hành động', render: (_, row) => (
        <Space>
          <Button size="small" onClick={() => openRecord(row)}>Ghi nhận</Button>
          {row.status === 'ACTIVE' && <Button size="small" onClick={() => handleClose(row.id)}>Đóng</Button>}
          {row.status === 'ACTIVE' && <Button size="small" danger onClick={() => handleCancel(row.id)}>Hủy</Button>}
          <ExportReportButton size="small" onExport={(format) => exportContributionLedger(row.id, format)} />
        </Space>
      ),
    },
  ];

  const recordCols = [
    { title: 'Hộ GĐ', dataIndex: 'householdId' },
    { title: 'Người nộp', dataIndex: 'payerName' },
    { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd },
    { title: 'Trạng thái', dataIndex: 'status', render: s => <Tag color={s === 'PAID' ? 'green' : 'orange'}>{s}</Tag> },
    { title: 'Mã RF', dataIndex: 'paymentReferenceCode', render: v => <Text code>{v}</Text> },
  ];

  return (
    <>
      <Card extra={<Button type="primary" icon={<PlusOutlined />} onClick={() => { form.resetFields(); setCreateModal(true); }}>Tạo đợt mới</Button>}>
        <Table rowKey="id" dataSource={campaigns} columns={cols} loading={loading} size="small" pagination={{ pageSize: 10 }} />
      </Card>

      <Modal title="Tạo đợt đóng góp" open={createModal} onOk={handleCreate}
        onCancel={() => setCreateModal(false)} confirmLoading={loading} width={520}>
        <Form form={form} layout="vertical">
          <Form.Item name="contributionTypeId" label="Loại quỹ" rules={[{ required: true }]}>
            <Select options={types.map(t => ({ value: t.id, label: t.name }))} />
          </Form.Item>
          <Form.Item name="title" label="Tiêu đề" rules={[{ required: true, max: 200 }]}>
            <Input />
          </Form.Item>
          <Form.Item name="dateRange" label="Thời gian" rules={[{ required: true }]}>
            <DatePicker.RangePicker format="DD/MM/YYYY" style={{ width: '100%' }}
              disabledDate={d => d && d < dayjs().startOf('day')} />
          </Form.Item>
          <Form.Item name="targetAmount" label="Mục tiêu (để trống nếu không giới hạn)">
            <InputNumber min={1} style={{ width: '100%' }} formatter={v => v ? `${v}`.replace(/\B(?=(\d{3})+(?!\d))/g, ',') : ''} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal title={`Ghi nhận đóng góp — ${recordModal.campaign?.title}`}
        open={recordModal.open} onOk={handleRecord}
        onCancel={() => setRecordModal({ open: false, campaign: null })}
        confirmLoading={loading} width={640}>
        <Form form={recordForm} layout="vertical">
          <Form.Item name="householdId" label="ID Hộ gia đình" rules={[{ required: true }]}>
            <InputNumber min={1} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="payerName" label="Tên người nộp" rules={[{ required: true, max: 150 }]}>
            <Input />
          </Form.Item>
          <Form.Item name="amount" label="Số tiền" rules={[{ required: true }]}>
            <InputNumber min={1} style={{ width: '100%' }} formatter={v => v ? `${v}`.replace(/\B(?=(\d{3})+(?!\d))/g, ',') : ''} />
          </Form.Item>
          <Form.Item name="idempotencyKey" hidden><Input /></Form.Item>
        </Form>
        {records.length > 0 && (
          <Card title="Lịch sử đóng góp" size="small" style={{ marginTop: 16 }}>
            <Table rowKey="id" dataSource={records} columns={recordCols} pagination={false} size="small" />
          </Card>
        )}
      </Modal>
    </>
  );
}

export default function ContributionPage() {
  return (
    <div>
      <Title level={4}>Quỹ & Đóng góp tự nguyện</Title>
      <Tabs items={[
        { key: 'types', label: 'Loại quỹ', children: <ContributionTypeTab /> },
        { key: 'campaigns', label: 'Đợt đóng góp', children: <ContributionCampaignTab /> },
      ]} />
    </div>
  );
}
