import { QrcodeOutlined } from '@ant-design/icons';
import { Alert, Button, Descriptions, Modal, Spin, Table, Tag } from 'antd';
import { formatCurrencyVnd, formatDate, formatDateTime } from '../../../utils/format.js';
import { feeTypeLabel, statusMeta } from './financeLabels.js';

const ITEM_COLUMNS = [
  { title: 'Khoản phí', dataIndex: 'feeTypeCode', render: (code) => feeTypeLabel(code) },
  { title: 'Đơn giá', dataIndex: 'unitPrice', render: formatCurrencyVnd },
  { title: 'Diện tích (m²)', dataIndex: 'area', render: (v) => v ?? '—' },
  { title: 'Số xe', dataIndex: 'vehicleCount', render: (v) => v ?? '—' },
  { title: 'Thành tiền', dataIndex: 'amount', render: formatCurrencyVnd },
];

function StatusTag({ status }) {
  const meta = statusMeta(status);
  return <Tag color={meta.color}>{meta.label}</Tag>;
}

function BillDescriptions({ bill }) {
  return (
    <Descriptions column={2} size="small" bordered>
      <Descriptions.Item label="Khoản phí">{feeTypeLabel(bill.feeTypeCode, bill.feeTypeName)}</Descriptions.Item>
      <Descriptions.Item label="Kỳ">{`${String(bill.month).padStart(2, '0')}/${bill.year}`}</Descriptions.Item>
      <Descriptions.Item label="Căn hộ">{bill.apartmentCode}</Descriptions.Item>
      <Descriptions.Item label="Hạn nộp">{formatDate(bill.dueDate)}</Descriptions.Item>
      <Descriptions.Item label="Đơn giá">{formatCurrencyVnd(bill.unitPrice)}</Descriptions.Item>
      <Descriptions.Item label="Diện tích (m²)">{bill.area ?? '—'}</Descriptions.Item>
      <Descriptions.Item label="Số xe">{bill.vehicleCount ?? '—'}</Descriptions.Item>
      <Descriptions.Item label="Biển số">{bill.vehiclePlates || '—'}</Descriptions.Item>
      <Descriptions.Item label="Số tiền">
        <b>{formatCurrencyVnd(bill.amount)}</b>
      </Descriptions.Item>
      <Descriptions.Item label="Trạng thái">
        <StatusTag status={bill.status} />
      </Descriptions.Item>
      <Descriptions.Item label="Mã thanh toán" span={2}>
        {bill.paymentReferenceCode || '—'}
      </Descriptions.Item>
    </Descriptions>
  );
}

function InvoiceDescriptions({ invoice }) {
  return (
    <>
      <Descriptions column={2} size="small" bordered style={{ marginBottom: 16 }}>
        <Descriptions.Item label="Số hóa đơn">{invoice.number}</Descriptions.Item>
        <Descriptions.Item label="Căn hộ">{invoice.apartmentCode}</Descriptions.Item>
        <Descriptions.Item label="Chủ hộ">{invoice.headName}</Descriptions.Item>
        <Descriptions.Item label="Hạn nộp">{formatDate(invoice.dueDate)}</Descriptions.Item>
        <Descriptions.Item label="Tổng tiền">
          <b>{formatCurrencyVnd(invoice.totalAmount)}</b>
        </Descriptions.Item>
        <Descriptions.Item label="Trạng thái">
          <StatusTag status={invoice.status} />
        </Descriptions.Item>
        <Descriptions.Item label="Mã thanh toán">{invoice.paymentReferenceCode || '—'}</Descriptions.Item>
        <Descriptions.Item label="Ngày tạo">{formatDateTime(invoice.createdAt)}</Descriptions.Item>
      </Descriptions>
      <Table
        rowKey="id"
        size="small"
        pagination={false}
        columns={ITEM_COLUMNS}
        dataSource={(invoice.items ?? []).filter((item) => item.active !== false)}
      />
    </>
  );
}

/**
 * Modal chi tiết Bill/Invoice của hộ, có nút "Thanh toán QR" khi còn UNPAID.
 * @param {{ open: boolean, kind: 'BILL'|'INVOICE', detail: object|null, loading: boolean,
 *   qrLoading: boolean, onClose: () => void, onPayQr: () => void }} props
 */
export default function FinanceDetailModal({ open, kind, detail, loading, qrLoading, onClose, onPayQr }) {
  const inActiveInvoice = kind === 'BILL' && Boolean(detail?.activeInvoiceId);
  const canPay = detail?.status === 'UNPAID' && !inActiveInvoice;

  return (
    <Modal
      title={kind === 'INVOICE' ? 'Chi tiết hóa đơn tổng' : 'Chi tiết khoản thu'}
      open={open}
      onCancel={onClose}
      width={760}
      footer={[
        <Button key="close" onClick={onClose}>
          Đóng
        </Button>,
        canPay ? (
          <Button key="qr" type="primary" icon={<QrcodeOutlined />} loading={qrLoading} onClick={onPayQr}>
            Thanh toán QR
          </Button>
        ) : null,
      ]}
    >
      {loading || !detail ? (
        <div style={{ textAlign: 'center', padding: 24 }}>
          <Spin />
        </div>
      ) : (
        <>
          {inActiveInvoice && detail.status === 'UNPAID' ? (
            <Alert
              type="info"
              showIcon
              style={{ marginBottom: 16 }}
              message="Khoản thu này đã được gộp vào hóa đơn tổng. Vui lòng thanh toán theo hóa đơn tổng ở tab Hóa đơn."
            />
          ) : null}
          {kind === 'INVOICE' ? <InvoiceDescriptions invoice={detail} /> : <BillDescriptions bill={detail} />}
        </>
      )}
    </Modal>
  );
}
