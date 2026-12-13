/**
 * PaymentPage — Màn hình Thu phí trực tiếp (A2-02).
 *
 * Chức năng:
 *   1. Tìm hộ theo householdId → xem danh sách Invoice UNPAID + Bill lẻ UNPAID.
 *   2. Chọn Invoice hoặc Bill lẻ → nhập người nộp, phương thức, ghi chú.
 *   3. Bấm "Thu tiền" → gọi mark-paid → hiển thị biên nhận.
 *
 * Lưu ý: số tiền do server trả về, client không tự quyết định.
 */
import { useEffect, useState } from 'react';
import {
  Alert, Button, Card, Descriptions, Form, Input,
  message, Modal, Radio, Select, Space, Table, Tag, Typography,
} from 'antd';
import { useLocation } from 'react-router-dom';
import { listHouseholds } from '../../../api/householdApi.js';
import { getInvoicesByHousehold, getUnpaidBills } from '../../../api/invoiceApi.js';
import { markBillPaid, markInvoicePaid } from '../../../api/paymentApi.js';
import { formatCurrencyVnd, formatDate, formatDateTime } from '../../../utils/format.js';

const { Title, Text } = Typography;
const STATUS_COLORS = { UNPAID: 'orange', PAID: 'green', CANCELLED: 'red' };
const PAYMENT_METHOD_LABELS = { CASH: 'Tiền mặt', BANK_TRANSFER: 'Chuyển khoản' };
const METHODS = Object.entries(PAYMENT_METHOD_LABELS).map(([value, label]) => ({ value, label }));

export default function PaymentPage() {
  const location = useLocation();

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
  const [invoices, setInvoices] = useState([]);
  const [bills, setBills] = useState([]);

  // Selected target
  const [targetType, setTargetType] = useState(null); // 'invoice' | 'bill'
  const [targetId, setTargetId] = useState(null);
  const [targetAmount, setTargetAmount] = useState(null);

  // Payment form
  const [payerName, setPayerName] = useState('');
  const [method, setMethod] = useState('CASH');
  const [note, setNote] = useState('');

  // Receipt modal
  const [receipt, setReceipt] = useState(null);

  // If navigated from InvoiceDetailPage with invoiceId state
  useEffect(() => {
    if (location.state?.invoiceId) {
      setTargetType('invoice');
      setTargetId(location.state.invoiceId);
    }
  }, [location.state]);

  async function handleSearch() {
    const id = parseInt(householdId, 10);
    if (!id) { message.warning('Nhập ID hộ gia đình'); return; }
    setLoading(true);
    try {
      const [invRes, billRes] = await Promise.all([
        getInvoicesByHousehold(id),
        getUnpaidBills(id),
      ]);
      const allInvoices = invRes.data?.items ?? invRes.data ?? [];
      setInvoices(allInvoices.filter((i) => i.status === 'UNPAID'));
      const allBills = billRes.data?.items ?? billRes.data ?? [];
      setBills(allBills.filter((b) => !b.inActiveInvoice));
      setTargetType(null);
      setTargetId(null);
      setTargetAmount(null);
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Không thể tải dữ liệu');
    } finally {
      setLoading(false);
    }
  }

  async function handlePay() {
    if (!targetId) { message.warning('Chọn hóa đơn hoặc khoản phí cần thu'); return; }
    if (!payerName.trim()) { message.warning('Nhập tên người nộp'); return; }

    setLoading(true);
    try {
      const payload = { payerName: payerName.trim(), method, note: note.trim() || undefined };
      let res;
      if (targetType === 'invoice') {
        res = await markInvoicePaid(targetId, payload);
      } else {
        res = await markBillPaid(targetId, payload);
      }
      setReceipt(res.data);
      message.success('Thu phí thành công!');
      // Reload data
      if (householdId) handleSearch();
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Lỗi khi thu phí');
    } finally {
      setLoading(false);
    }
  }

  const invoiceColumns = [
    { title: 'Số hóa đơn', dataIndex: 'number' },
    { title: 'Tổng tiền', dataIndex: 'totalAmount', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    {
      title: 'Chọn',
      render: (_, row) => (
        <Button
          size="small"
          type={targetType === 'invoice' && targetId === row.id ? 'primary' : 'default'}
          onClick={() => { setTargetType('invoice'); setTargetId(row.id); setTargetAmount(row.totalAmount); }}
        >
          Chọn
        </Button>
      ),
    },
  ];

  const billColumns = [
    { title: 'Loại phí', dataIndex: 'feeTypeCode' },
    { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    {
      title: 'Chọn',
      render: (_, row) => (
        <Button
          size="small"
          type={targetType === 'bill' && targetId === row.id ? 'primary' : 'default'}
          onClick={() => { setTargetType('bill'); setTargetId(row.id); setTargetAmount(row.amount); }}
        >
          Chọn
        </Button>
      ),
    },
  ];

  return (
    <div>
      <Title level={4}>Thu phí trực tiếp</Title>

      {/* Search */}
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

      <div style={{ display: 'flex', gap: 16 }}>
        {/* Left: select target */}
        <div style={{ flex: 1 }}>
          {invoices.length > 0 && (
            <Card title="Hóa đơn UNPAID" style={{ marginBottom: 16 }}>
              <Table rowKey="id" dataSource={invoices} columns={invoiceColumns} pagination={false} size="small" />
            </Card>
          )}
          {bills.length > 0 && (
            <Card title="Khoản phí lẻ (chưa gom vào HĐ)">
              <Table rowKey="id" dataSource={bills} columns={billColumns} pagination={false} size="small" />
            </Card>
          )}
        </div>

        {/* Right: payment form */}
        <Card style={{ width: 340, alignSelf: 'flex-start' }} title="Thông tin thu tiền">
          {targetId && (
            <Alert
              type="info"
              style={{ marginBottom: 12 }}
              message={
                <>
                  <Text>Đang thu: </Text>
                  <Text strong>
                    {targetType === 'invoice' ? 'Hóa đơn' : 'Khoản phí lẻ'} #{targetId}
                  </Text>
                  <br />
                  <Text>Số tiền: </Text>
                  <Text strong>{formatCurrencyVnd(targetAmount)}</Text>
                </>
              }
            />
          )}

          <Form layout="vertical">
            <Form.Item label="Tên người nộp" required>
              <Input
                maxLength={150}
                value={payerName}
                onChange={(e) => setPayerName(e.target.value)}
                placeholder="Nguyễn Văn A"
              />
            </Form.Item>

            <Form.Item label="Phương thức" required>
              <Radio.Group
                value={method}
                onChange={(e) => setMethod(e.target.value)}
                options={METHODS}
              />
            </Form.Item>

            <Form.Item label="Ghi chú">
              <Input.TextArea
                rows={2}
                maxLength={500}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="Tuỳ chọn..."
              />
            </Form.Item>

            <Button
              type="primary"
              block
              disabled={!targetId}
              loading={loading}
              onClick={handlePay}
            >
              Thu tiền
            </Button>
          </Form>
        </Card>
      </div>

      {/* Receipt modal */}
      <Modal
        title="Biên nhận thu tiền"
        open={!!receipt}
        onOk={() => setReceipt(null)}
        onCancel={() => setReceipt(null)}
        okText="Đóng"
        cancelButtonProps={{ style: { display: 'none' } }}
      >
        {receipt && (
          <Descriptions column={1} bordered size="small">
            <Descriptions.Item label="Mã biên nhận">#{receipt.paymentId}</Descriptions.Item>
            {receipt.invoiceId && (
              <Descriptions.Item label="Hóa đơn">#{receipt.invoiceId}</Descriptions.Item>
            )}
            {receipt.billId && (
              <Descriptions.Item label="Khoản phí">#{receipt.billId}</Descriptions.Item>
            )}
            <Descriptions.Item label="Người nộp">{receipt.payerName}</Descriptions.Item>
            <Descriptions.Item label="Phương thức">
              {PAYMENT_METHOD_LABELS[receipt.method] ?? receipt.method}
            </Descriptions.Item>
            <Descriptions.Item label="Số tiền">
              <Text strong style={{ color: '#52c41a' }}>{formatCurrencyVnd(receipt.amount)}</Text>
            </Descriptions.Item>
            <Descriptions.Item label="Thời gian thu">
              {formatDateTime(receipt.paidAt)}
            </Descriptions.Item>
            {receipt.collectedByName && (
              <Descriptions.Item label="Thu bởi">{receipt.collectedByName}</Descriptions.Item>
            )}
            {receipt.note && (
              <Descriptions.Item label="Ghi chú">{receipt.note}</Descriptions.Item>
            )}
          </Descriptions>
        )}
      </Modal>
    </div>
  );
}
