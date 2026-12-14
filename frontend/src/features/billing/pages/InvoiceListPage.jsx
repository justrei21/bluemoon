/**
 * InvoiceListPage — Màn hình Khoản thu & Hóa đơn (A2-01).
 *
 * Chức năng:
 *   1. Nhập householdId → tải danh sách Bill UNPAID + danh sách Invoice của hộ.
 *   2. Chọn nhiều Bill UNPAID (chưa thuộc Invoice) → gom thành Invoice mới.
 *   3. Xem danh sách Invoice của hộ, click vào để xem chi tiết.
 *   4. Hủy Invoice UNPAID.
 */
import { useEffect, useState } from 'react';
import {
  Button, Card, Form, Input, message,
  Modal, Select, Space, Table, Tag, Typography,
} from 'antd';
import { useNavigate } from 'react-router-dom';
import { listHouseholds } from '../../../api/householdApi.js';
import { cancelInvoice, createInvoice, getInvoicesByHousehold, getUnpaidBills } from '../../../api/invoiceApi.js';
import { formatCurrencyVnd, formatDate } from '../../../utils/format.js';

const STATUS_COLORS = { UNPAID: 'orange', PAID: 'green', CANCELLED: 'red' };

const { Title, Text } = Typography;

export default function InvoiceListPage() {
  const navigate = useNavigate();

  const [householdId, setHouseholdId] = useState('');
  const [householdOptions, setHouseholdOptions] = useState([]);

  useEffect(() => {
    listHouseholds({ page: 0, size: 100 })
      .then((r) => {
        const items = r?.items ?? [];
        setHouseholdOptions(items.map((h) => ({
          value: h.id,
          label: `${h.apartmentCode} — ${h.code}`,
        })));
      })
      .catch((e) => message.error('Không tải được danh sách hộ: ' + (e?.response?.status ?? e?.message)));
  }, []);
  const [loading, setLoading] = useState(false);
  const [bills, setBills] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [selectedBillIds, setSelectedBillIds] = useState([]);
  const [cancelModal, setCancelModal] = useState({ open: false, invoiceId: null });
  const [cancelReason, setCancelReason] = useState('');

  async function handleSearch() {
    const id = parseInt(householdId, 10);
    if (!id) { message.warning('Nhập ID hộ gia đình'); return; }
    setLoading(true);
    try {
      const [billsRes, invoicesRes] = await Promise.all([
        getUnpaidBills(id),
        getInvoicesByHousehold(id),
      ]);
      setBills(billsRes.data?.items ?? billsRes.data ?? []);
      setInvoices(invoicesRes.data?.items ?? invoicesRes.data ?? []);
      setSelectedBillIds([]);
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Không thể tải dữ liệu');
    } finally {
      setLoading(false);
    }
  }

  async function handleCreateInvoice() {
    if (!selectedBillIds.length) { message.warning('Chọn ít nhất 1 khoản phí'); return; }
    setLoading(true);
    try {
      await createInvoice(parseInt(householdId, 10), selectedBillIds);
      message.success('Tạo hóa đơn thành công');
      handleSearch();
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Lỗi tạo hóa đơn');
    } finally {
      setLoading(false);
    }
  }

  async function handleCancel() {
    if (!cancelReason.trim()) { message.warning('Nhập lý do hủy'); return; }
    setLoading(true);
    try {
      await cancelInvoice(cancelModal.invoiceId, cancelReason.trim());
      message.success('Đã hủy hóa đơn');
      setCancelModal({ open: false, invoiceId: null });
      setCancelReason('');
      handleSearch();
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Lỗi hủy hóa đơn');
    } finally {
      setLoading(false);
    }
  }

  const billColumns = [
    { title: 'ID', dataIndex: 'id', width: 70 },
    { title: 'Loại phí', dataIndex: 'feeTypeCode' },
    { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    {
      title: 'Trạng thái',
      dataIndex: 'inActiveInvoice',
      render: (v) => v ? <Tag color="blue">Đã gom HĐ</Tag> : <Tag color="orange">Chưa gom</Tag>,
    },
  ];

  const invoiceColumns = [
    { title: 'Số HĐ', dataIndex: 'number' },
    { title: 'Tổng tiền', dataIndex: 'totalAmount', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      render: (s) => <Tag color={STATUS_COLORS[s]}>{s}</Tag>,
    },
    {
      title: 'Hành động',
      render: (_, row) => (
        <Space>
          <Button size="small" onClick={() => navigate(`/admin/invoices/${row.id}`)}>
            Chi tiết
          </Button>
          {row.status === 'UNPAID' && (
            <Button
              size="small"
              danger
              onClick={() => setCancelModal({ open: true, invoiceId: row.id })}
            >
              Hủy
            </Button>
          )}
        </Space>
      ),
    },
  ];

  return (
    <div>
      <Title level={4}>Khoản thu & Hóa đơn</Title>

      {/* Search bar */}
      <Card style={{ marginBottom: 16 }}>
        <Space>
          <Select
            placeholder="Chọn căn hộ"
            value={householdId || undefined}
            onChange={(v) => setHouseholdId(v || '')}
            options={householdOptions}
            showSearch
            filterOption={(input, opt) => opt.label.toLowerCase().includes(input.toLowerCase())}
            style={{ width: 240 }}
          />
          <Button type="primary" onClick={handleSearch} loading={loading}>
            Tìm kiếm
          </Button>
        </Space>
      </Card>

      {/* Bills table */}
      {bills.length > 0 && (
        <Card
          title={<Text strong>Khoản phí chưa trả</Text>}
          style={{ marginBottom: 16 }}
          extra={
            <Button
              type="primary"
              disabled={!selectedBillIds.length}
              onClick={handleCreateInvoice}
              loading={loading}
            >
              Gom thành hóa đơn ({selectedBillIds.length} khoản)
            </Button>
          }
        >
          <Table
            rowKey="id"
            dataSource={bills.filter((b) => !b.inActiveInvoice)}
            columns={billColumns}
            pagination={false}
            size="small"
            rowSelection={{
              selectedRowKeys: selectedBillIds,
              onChange: (keys) => setSelectedBillIds(keys),
            }}
          />
        </Card>
      )}

      {/* Invoices table */}
      {(invoices.length > 0 || bills.length > 0) && (
        <Card title={<Text strong>Danh sách hóa đơn</Text>}>
          <Table
            rowKey="id"
            dataSource={invoices}
            columns={invoiceColumns}
            pagination={{ pageSize: 10 }}
            size="small"
          />
        </Card>
      )}

      {/* Cancel modal */}
      <Modal
        title="Hủy hóa đơn"
        open={cancelModal.open}
        onOk={handleCancel}
        onCancel={() => { setCancelModal({ open: false, invoiceId: null }); setCancelReason(''); }}
        confirmLoading={loading}
        okText="Xác nhận hủy"
        okButtonProps={{ danger: true }}
      >
        <Form layout="vertical">
          <Form.Item label="Lý do hủy" required>
            <Input.TextArea
              rows={3}
              maxLength={500}
              showCount
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              placeholder="Nhập lý do hủy hóa đơn..."
            />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
