/**
 * InvoiceDetailPage — Chi tiết Hóa đơn (A2-01).
 *
 * Hiển thị:
 *   - Thông tin tổng quan Invoice (số HĐ, trạng thái, tổng tiền, mã RF...).
 *   - Danh sách InvoiceItem (các khoản phí gom vào HĐ).
 *   - Nút thu phí (chuyển sang PaymentPage).
 *   - Nút hủy (nếu còn UNPAID).
 */
import { useEffect, useState } from 'react';
import {
  Button, Card, Descriptions, message, Modal, Form,
  Input, Space, Table, Tag, Typography,
} from 'antd';
import { useNavigate, useParams } from 'react-router-dom';
import { cancelInvoice, getInvoice } from '../../../api/invoiceApi.js';
import { exportInvoiceReceipt } from '../../../api/reportApi.js';
import ExportReportButton from '../../../components/ExportReportButton.jsx';
import { formatCurrencyVnd, formatDate, formatDateTime } from '../../../utils/format.js';

const STATUS_COLORS = { UNPAID: 'orange', PAID: 'green', CANCELLED: 'red' };

const { Title } = Typography;

export default function InvoiceDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();

  const [invoice, setInvoice] = useState(null);
  const [loading, setLoading] = useState(false);
  const [cancelModal, setCancelModal] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  useEffect(() => {
    loadInvoice();
  }, [id]);

  async function loadInvoice() {
    setLoading(true);
    try {
      const res = await getInvoice(id);
      setInvoice(res.data);
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Không tìm thấy hóa đơn');
    } finally {
      setLoading(false);
    }
  }

  async function handleCancel() {
    if (!cancelReason.trim()) { message.warning('Nhập lý do hủy'); return; }
    setLoading(true);
    try {
      await cancelInvoice(id, cancelReason.trim());
      message.success('Đã hủy hóa đơn');
      setCancelModal(false);
      setCancelReason('');
      loadInvoice();
    } catch (e) {
      message.error(e.response?.data?.error?.message || 'Lỗi hủy hóa đơn');
    } finally {
      setLoading(false);
    }
  }

  const itemColumns = [
    { title: 'Loại phí', dataIndex: 'feeTypeCode' },
    { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd },
    { title: 'Đơn giá', dataIndex: 'unitPrice', render: (v) => (v ? formatCurrencyVnd(v) : '—') },
    { title: 'Diện tích', dataIndex: 'area', render: (v) => (v ? `${v} m²` : '—') },
    { title: 'Số xe', dataIndex: 'vehicleCount', render: (v) => v ?? '—' },
    {
      title: 'Trạng thái',
      dataIndex: 'active',
      render: (v) => <Tag color={v ? 'green' : 'default'}>{v ? 'Hiệu lực' : 'Đã gỡ'}</Tag>,
    },
  ];

  if (!invoice && !loading) return null;

  return (
    <div>
      <Space style={{ marginBottom: 16 }}>
        <Button onClick={() => navigate(-1)}>← Quay lại</Button>
        <Title level={4} style={{ margin: 0 }}>
          Chi tiết hóa đơn
        </Title>
      </Space>

      {invoice && (
        <>
          <Card
            style={{ marginBottom: 16 }}
            extra={
              <Space>
                <ExportReportButton onExport={(format) => exportInvoiceReceipt(invoice.id, format)} />
                {invoice.status === 'UNPAID' && (
                  <>
                    <Button
                      type="primary"
                      onClick={() =>
                        navigate('/admin/payments', { state: { invoiceId: invoice.id } })
                      }
                    >
                      Thu phí
                    </Button>
                    <Button danger onClick={() => setCancelModal(true)}>
                      Hủy hóa đơn
                    </Button>
                  </>
                )}
              </Space>
            }
          >
            <Descriptions column={2} bordered size="small">
              <Descriptions.Item label="Số hóa đơn">{invoice.number}</Descriptions.Item>
              <Descriptions.Item label="Trạng thái">
                <Tag color={STATUS_COLORS[invoice.status]}>{invoice.status}</Tag>
              </Descriptions.Item>
              <Descriptions.Item label="Căn hộ">{invoice.apartmentCode}</Descriptions.Item>
              <Descriptions.Item label="Chủ hộ">{invoice.headName || '—'}</Descriptions.Item>
              <Descriptions.Item label="Tổng tiền">
                <strong>{formatCurrencyVnd(invoice.totalAmount)}</strong>
              </Descriptions.Item>
              <Descriptions.Item label="Hạn nộp">{formatDate(invoice.dueDate)}</Descriptions.Item>
              <Descriptions.Item label="Mã tham chiếu RF">
                {invoice.paymentReferenceCode || '—'}
              </Descriptions.Item>
              <Descriptions.Item label="Ngày tạo">
                {formatDateTime(invoice.createdAt)}
              </Descriptions.Item>
              {invoice.cancelReason && (
                <Descriptions.Item label="Lý do hủy" span={2}>
                  {invoice.cancelReason}
                </Descriptions.Item>
              )}
              {invoice.cancelledAt && (
                <Descriptions.Item label="Thời điểm hủy">
                  {formatDateTime(invoice.cancelledAt)}
                </Descriptions.Item>
              )}
            </Descriptions>
          </Card>

          <Card title="Các khoản phí trong hóa đơn">
            <Table
              rowKey="id"
              dataSource={invoice.items}
              columns={itemColumns}
              pagination={false}
              size="small"
            />
          </Card>
        </>
      )}

      {/* Cancel modal */}
      <Modal
        title="Hủy hóa đơn"
        open={cancelModal}
        onOk={handleCancel}
        onCancel={() => { setCancelModal(false); setCancelReason(''); }}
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
