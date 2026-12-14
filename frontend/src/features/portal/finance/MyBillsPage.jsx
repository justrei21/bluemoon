import { useCallback, useEffect, useState } from 'react';
import { Alert, Button, Card, Select, Space, Table, Tabs, Tag, Typography, message } from 'antd';
import {
  createBillQr,
  createInvoiceQr,
  getMyBill,
  getMyBillingSummary,
  getMyInvoice,
  listMyBills,
  listMyInvoices,
} from '../../../api/portalFinanceApi.js';
import { formatCurrencyVnd, formatDate } from '../../../utils/format.js';
import BillingSummaryCards from './BillingSummaryCards.jsx';
import FinanceDetailModal from './FinanceDetailModal.jsx';
import PaymentQrModal from './PaymentQrModal.jsx';
import { apiErrorMessage, feeTypeLabel, statusMeta } from './financeLabels.js';

const { Title, Text } = Typography;
const PAGE_SIZE = 10;
const BILL_STATUS_OPTIONS = [
  { value: 'UNPAID', label: 'Chưa thanh toán' },
  { value: 'PAID', label: 'Đã thanh toán' },
  { value: 'CANCELLED', label: 'Đã hủy' },
];
const CLOSED_DETAIL = { open: false, kind: 'BILL', id: null, data: null, loading: false };
const CLOSED_QR = { open: false, kind: null, id: null, data: null };

function renderStatus(status) {
  const meta = statusMeta(status);
  return <Tag color={meta.color}>{meta.label}</Tag>;
}

export default function MyBillsPage() {
  const [summary, setSummary] = useState(null);
  const [summaryLoading, setSummaryLoading] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const [billPage, setBillPage] = useState({ items: [], page: 0, totalItems: 0 });
  const [billStatus, setBillStatus] = useState(undefined);
  const [billsLoading, setBillsLoading] = useState(false);
  const [invoices, setInvoices] = useState([]);
  const [invoicesLoading, setInvoicesLoading] = useState(false);
  const [detail, setDetail] = useState(CLOSED_DETAIL);
  const [qr, setQr] = useState(CLOSED_QR);
  const [qrLoading, setQrLoading] = useState(false);

  const loadSummary = useCallback(async () => {
    setSummaryLoading(true);
    try {
      setSummary(await getMyBillingSummary());
    } catch (error) {
      setLoadError(apiErrorMessage(error, 'Không tải được tổng quan công nợ.'));
    } finally {
      setSummaryLoading(false);
    }
  }, []);

  const loadBills = useCallback(async (page, status) => {
    setBillsLoading(true);
    try {
      const data = await listMyBills({ page, size: PAGE_SIZE, status });
      setBillPage({ items: data.items ?? [], page: data.page ?? page, totalItems: data.totalItems ?? 0 });
    } catch (error) {
      setLoadError(apiErrorMessage(error, 'Không tải được danh sách khoản thu.'));
    } finally {
      setBillsLoading(false);
    }
  }, []);

  const loadInvoices = useCallback(async () => {
    setInvoicesLoading(true);
    try {
      setInvoices(await listMyInvoices());
    } catch (error) {
      setLoadError(apiErrorMessage(error, 'Không tải được danh sách hóa đơn.'));
    } finally {
      setInvoicesLoading(false);
    }
  }, []);

  useEffect(() => {
    loadSummary();
    loadInvoices();
  }, [loadSummary, loadInvoices]);

  useEffect(() => {
    loadBills(0, billStatus);
  }, [loadBills, billStatus]);

  const openDetail = async (kind, id) => {
    setDetail({ open: true, kind, id, data: null, loading: true });
    try {
      const data = kind === 'INVOICE' ? await getMyInvoice(id) : await getMyBill(id);
      setDetail({ open: true, kind, id, data, loading: false });
    } catch (error) {
      message.error(apiErrorMessage(error, 'Không tải được chi tiết.'));
      setDetail(CLOSED_DETAIL);
    }
  };

  const handlePayQr = async () => {
    const { kind, id } = detail;
    setQrLoading(true);
    try {
      const data = kind === 'INVOICE' ? await createInvoiceQr(id) : await createBillQr(id);
      setDetail(CLOSED_DETAIL);
      setQr({ open: true, kind, id, data });
    } catch (error) {
      message.error(apiErrorMessage(error, 'Không tạo được mã QR thanh toán.'));
    } finally {
      setQrLoading(false);
    }
  };

  const checkQrStatus = useCallback(async () => {
    const target = qr.kind === 'INVOICE' ? await getMyInvoice(qr.id) : await getMyBill(qr.id);
    return target?.status ?? null;
  }, [qr.kind, qr.id]);

  const closeQr = () => {
    setQr(CLOSED_QR);
    loadSummary();
    loadInvoices();
    loadBills(billPage.page, billStatus);
  };

  const billColumns = [
    { title: 'Kỳ', key: 'period', render: (_, row) => `${String(row.month).padStart(2, '0')}/${row.year}` },
    { title: 'Khoản phí', key: 'fee', render: (_, row) => feeTypeLabel(row.feeTypeCode, row.feeTypeName) },
    { title: 'Số tiền', dataIndex: 'amount', align: 'right', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    { title: 'Trạng thái', dataIndex: 'status', render: renderStatus },
    {
      title: '',
      key: 'actions',
      render: (_, row) => (
        <Button size="small" onClick={() => openDetail('BILL', row.id)}>
          Chi tiết
        </Button>
      ),
    },
  ];

  const invoiceColumns = [
    { title: 'Số hóa đơn', dataIndex: 'number' },
    { title: 'Tổng tiền', dataIndex: 'totalAmount', align: 'right', render: formatCurrencyVnd },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    { title: 'Trạng thái', dataIndex: 'status', render: renderStatus },
    {
      title: '',
      key: 'actions',
      render: (_, row) => (
        <Button size="small" onClick={() => openDetail('INVOICE', row.id)}>
          Chi tiết
        </Button>
      ),
    },
  ];

  const tabs = [
    {
      key: 'bills',
      label: 'Khoản thu (Bill)',
      children: (
        <>
          <Space style={{ marginBottom: 12 }}>
            <Text>Trạng thái:</Text>
            <Select
              allowClear
              placeholder="Tất cả"
              style={{ width: 200 }}
              options={BILL_STATUS_OPTIONS}
              value={billStatus}
              onChange={setBillStatus}
            />
          </Space>
          <Table
            rowKey="id"
            size="small"
            loading={billsLoading}
            columns={billColumns}
            dataSource={billPage.items}
            pagination={{
              current: billPage.page + 1,
              pageSize: PAGE_SIZE,
              total: billPage.totalItems,
              showSizeChanger: false,
              onChange: (page) => loadBills(page - 1, billStatus),
            }}
          />
        </>
      ),
    },
    {
      key: 'invoices',
      label: 'Hóa đơn tổng (Invoice)',
      children: (
        <Table
          rowKey="id"
          size="small"
          loading={invoicesLoading}
          columns={invoiceColumns}
          dataSource={invoices}
          pagination={{ pageSize: PAGE_SIZE, showSizeChanger: false }}
        />
      ),
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        Hóa đơn & Công nợ
      </Title>
      {loadError ? (
        <Alert type="error" showIcon closable message={loadError} onClose={() => setLoadError(null)} style={{ marginBottom: 16 }} />
      ) : null}
      <BillingSummaryCards summary={summary} loading={summaryLoading} />
      <Card>
        <Tabs items={tabs} />
      </Card>
      <FinanceDetailModal
        open={detail.open}
        kind={detail.kind}
        detail={detail.data}
        loading={detail.loading}
        qrLoading={qrLoading}
        onClose={() => setDetail(CLOSED_DETAIL)}
        onPayQr={handlePayQr}
      />
      <PaymentQrModal open={qr.open} qr={qr.data} onClose={closeQr} checkStatus={checkQrStatus} />
    </div>
  );
}
