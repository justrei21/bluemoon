import {
  Button,
  Card,
  Checkbox,
  DatePicker,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import {
  cancelBill,
  generateBillingPeriod,
  getBill,
  listBills,
  listCollectionPeriods,
} from '../../../api/billingApi.js';
import { formatCurrencyVnd, formatDate, formatDateTime } from '../../../utils/format.js';

const { Title, Text } = Typography;
const BILL_STATUSES = [
  { value: 'UNPAID', label: 'Chưa thanh toán' },
  { value: 'PAID', label: 'Đã thanh toán' },
  { value: 'CANCELLED', label: 'Đã hủy' },
];
const FEE_TYPES = [
  { value: 'SERVICE', label: 'Phí dịch vụ' },
  { value: 'MANAGEMENT', label: 'Phí quản lý' },
  { value: 'PARKING_MOTORBIKE', label: 'Gửi xe máy' },
  { value: 'PARKING_CAR', label: 'Gửi ô tô' },
  { value: 'ELECTRICITY', label: 'Điện' },
  { value: 'WATER', label: 'Nước' },
  { value: 'INTERNET', label: 'Internet' },
];

function errorMessage(error, fallback) {
  return error.response?.data?.error?.message || fallback;
}

function statusTag(status) {
  const color = status === 'PAID' ? 'green' : status === 'CANCELLED' ? 'default' : 'orange';
  return <Tag color={color}>{BILL_STATUSES.find((item) => item.value === status)?.label || status}</Tag>;
}

export default function BillingPage() {
  const [generationForm] = Form.useForm();
  const [filterForm] = Form.useForm();
  const [cancelForm] = Form.useForm();
  const [periods, setPeriods] = useState({ items: [], page: 0, size: 20, totalItems: 0 });
  const [bills, setBills] = useState({ items: [], page: 0, size: 20, totalItems: 0 });
  const [loadingPeriods, setLoadingPeriods] = useState(false);
  const [loadingBills, setLoadingBills] = useState(false);
  const [generating, setGenerating] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [filters, setFilters] = useState({ page: 0, size: 20 });
  const [generationResult, setGenerationResult] = useState(null);
  const [detail, setDetail] = useState(null);
  const [cancelTarget, setCancelTarget] = useState(null);

  async function loadPeriods(params = {}) {
    setLoadingPeriods(true);
    try {
      setPeriods(await listCollectionPeriods({ page: 0, size: 20, sort: 'year,DESC', ...params }));
    } catch (error) {
      message.error(errorMessage(error, 'Không thể tải danh sách đợt thu'));
    } finally {
      setLoadingPeriods(false);
    }
  }

  async function loadBills(params = filters) {
    setLoadingBills(true);
    try {
      setBills(await listBills({ page: 0, size: 20, sort: 'id,DESC', ...params }));
    } catch (error) {
      message.error(errorMessage(error, 'Không thể tải danh sách khoản thu'));
    } finally {
      setLoadingBills(false);
    }
  }

  useEffect(() => {
    loadPeriods();
    loadBills({ page: 0, size: 20 });
  }, []);

  async function handleGenerate(values) {
    setGenerating(true);
    try {
      const month = values.month;
      const result = await generateBillingPeriod({
        year: month.year(),
        month: month.month() + 1,
        dueDate: values.dueDate.format('YYYY-MM-DD'),
      });
      setGenerationResult(result);
      message.success('Đã xử lý sinh phí cho kỳ thu');
      const nextFilters = {
        year: month.year(),
        month: month.month() + 1,
        page: 0,
        size: 20,
      };
      setFilters(nextFilters);
      filterForm.setFieldsValue({
        year: nextFilters.year,
        month: nextFilters.month,
      });
      await Promise.all([loadPeriods(), loadBills(nextFilters)]);
    } catch (error) {
      message.error(errorMessage(error, 'Không thể sinh phí cho kỳ thu'));
    } finally {
      setGenerating(false);
    }
  }

  function applyFilters(values) {
    const next = {
      collectionPeriodId: values.collectionPeriodId || undefined,
      year: values.year || undefined,
      month: values.month || undefined,
      feeTypeCode: values.feeTypeCode || undefined,
      status: values.status || undefined,
      apartmentCode: values.apartmentCode?.trim() || undefined,
      overdueOnly: values.overdueOnly || undefined,
      page: 0,
      size: 20,
    };
    setFilters(next);
    loadBills(next);
  }

  async function openBill(id) {
    try {
      setDetail(await getBill(id));
    } catch (error) {
      message.error(errorMessage(error, 'Không thể tải chi tiết khoản thu'));
    }
  }

  async function submitCancellation(values) {
    if (!cancelTarget) return;
    setCancelling(true);
    try {
      const cancelled = await cancelBill(cancelTarget.id, values.reason.trim());
      message.success('Đã hủy khoản thu');
      setCancelTarget(null);
      cancelForm.resetFields();
      if (detail?.id === cancelled.id) setDetail(cancelled);
      await loadBills();
    } catch (error) {
      message.error(errorMessage(error, 'Không thể hủy khoản thu'));
    } finally {
      setCancelling(false);
    }
  }

  const periodColumns = [
    { title: 'Năm', dataIndex: 'year', width: 100 },
    { title: 'Tháng', dataIndex: 'month', width: 100 },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    { title: 'Ngày tạo', dataIndex: 'createdAt', render: formatDateTime },
    {
      title: 'Thao tác',
      render: (_, period) => (
        <Button
          type="link"
          onClick={() => {
            const next = { collectionPeriodId: period.id, page: 0, size: 20 };
            setFilters(next);
            loadBills(next);
          }}
        >
          Xem khoản thu
        </Button>
      ),
    },
  ];

  const billColumns = [
    { title: 'Căn hộ', dataIndex: 'apartmentCode', width: 120 },
    { title: 'Kỳ', render: (_, bill) => `${String(bill.month).padStart(2, '0')}/${bill.year}`, width: 90 },
    {
      title: 'Loại phí',
      dataIndex: 'feeTypeCode',
      render: (value) => FEE_TYPES.find((item) => item.value === value)?.label || value,
    },
    { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd, align: 'right' },
    { title: 'Hạn nộp', dataIndex: 'dueDate', render: formatDate },
    { title: 'Trạng thái', dataIndex: 'status', render: statusTag },
    {
      title: 'Thao tác',
      render: (_, bill) => (
        <Space>
          <Button type="link" onClick={() => openBill(bill.id)}>Chi tiết</Button>
          <Button
            type="link"
            danger
            disabled={bill.status !== 'UNPAID' || Boolean(bill.activeInvoiceId)}
            onClick={() => setCancelTarget(bill)}
          >
            Hủy
          </Button>
        </Space>
      ),
    },
  ];

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Title level={4} style={{ margin: 0 }}>Đợt thu tháng & Khoản thu</Title>

      <Card title="Sinh phí định kỳ">
        <Form
          form={generationForm}
          layout="inline"
          onFinish={handleGenerate}
          initialValues={{ month: dayjs(), dueDate: dayjs().date(15) }}
        >
          <Form.Item name="month" rules={[{ required: true, message: 'Chọn tháng cần sinh phí' }]}>
            <DatePicker picker="month" placeholder="Tháng thu" />
          </Form.Item>
          <Form.Item name="dueDate" rules={[{ required: true, message: 'Chọn hạn nộp' }]}>
            <DatePicker placeholder="Hạn nộp" />
          </Form.Item>
          <Button type="primary" htmlType="submit" loading={generating}>
            Tạo đợt thu tháng
          </Button>
        </Form>
        {generationResult && (
          <Space direction="vertical" style={{ marginTop: 16 }}>
            <Text>
              Kỳ {String(generationResult.period.month).padStart(2, '0')}/{generationResult.period.year}:
              {' '}tạo mới {generationResult.createdCount}, bỏ qua {generationResult.skippedCount},
              {' '}lỗi {generationResult.errorCount}
            </Text>
            {generationResult.errors?.map((error, index) => (
              <Text type="danger" key={`${index}-${error}`}>{error}</Text>
            ))}
          </Space>
        )}
      </Card>

      <Card title="Các kỳ thu">
        <Table
          rowKey="id"
          loading={loadingPeriods}
          columns={periodColumns}
          dataSource={periods.items}
          pagination={{
            current: (periods.page || 0) + 1,
            pageSize: periods.size || 20,
            total: periods.totalItems || 0,
            onChange: (page, size) => loadPeriods({ page: page - 1, size }),
          }}
        />
      </Card>

      <Card title="Tra cứu Bill">
        <Form form={filterForm} layout="inline" onFinish={applyFilters} style={{ marginBottom: 16 }}>
          <Form.Item name="collectionPeriodId">
            <InputNumber min={1} placeholder="ID kỳ thu" />
          </Form.Item>
          <Form.Item name="year">
            <InputNumber min={2000} max={2100} placeholder="Năm" />
          </Form.Item>
          <Form.Item name="month">
            <InputNumber min={1} max={12} placeholder="Tháng" />
          </Form.Item>
          <Form.Item name="feeTypeCode">
            <Select allowClear placeholder="Loại phí" options={FEE_TYPES} style={{ width: 180 }} />
          </Form.Item>
          <Form.Item name="status">
            <Select allowClear placeholder="Trạng thái" options={BILL_STATUSES} style={{ width: 180 }} />
          </Form.Item>
          <Form.Item name="apartmentCode">
            <Input placeholder="Mã căn" />
          </Form.Item>
          <Form.Item name="overdueOnly" valuePropName="checked">
            <Checkbox>Quá hạn</Checkbox>
          </Form.Item>
          <Button htmlType="submit" loading={loadingBills}>Lọc</Button>
        </Form>
        <Table
          rowKey="id"
          loading={loadingBills}
          columns={billColumns}
          dataSource={bills.items}
          pagination={{
            current: (bills.page || 0) + 1,
            pageSize: bills.size || 20,
            total: bills.totalItems || 0,
            onChange: (page, size) => {
              const next = { ...filters, page: page - 1, size };
              setFilters(next);
              loadBills(next);
            },
          }}
        />
      </Card>

      <Modal
        title="Chi tiết Bill"
        open={Boolean(detail)}
        onCancel={() => setDetail(null)}
        footer={<Button onClick={() => setDetail(null)}>Đóng</Button>}
        width={720}
      >
        {detail && (
          <Descriptions bordered column={2} size="small">
            <Descriptions.Item label="Mã Bill">{detail.id}</Descriptions.Item>
            <Descriptions.Item label="Mã hộ">{detail.householdId}</Descriptions.Item>
            <Descriptions.Item label="Căn hộ">{detail.apartmentCode}</Descriptions.Item>
            <Descriptions.Item label="Kỳ thu">{`${String(detail.month).padStart(2, '0')}/${detail.year}`}</Descriptions.Item>
            <Descriptions.Item label="Mã kỳ">{detail.collectionPeriodId}</Descriptions.Item>
            <Descriptions.Item label="Loại phí">{detail.feeTypeName}</Descriptions.Item>
            <Descriptions.Item label="Mã đơn giá">{detail.feeRateId ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Số tiền">{formatCurrencyVnd(detail.amount)}</Descriptions.Item>
            <Descriptions.Item label="Trạng thái">{statusTag(detail.status)}</Descriptions.Item>
            <Descriptions.Item label="Đơn giá">{formatCurrencyVnd(detail.unitPrice)}</Descriptions.Item>
            <Descriptions.Item label="Diện tích">{detail.area ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Số xe">{detail.vehicleCount ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Biển số">{detail.vehiclePlates || '—'}</Descriptions.Item>
            <Descriptions.Item label="Sản lượng">{detail.usageQuantity ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Mã thông báo nhà cung cấp">{detail.providerNoticeCode || '—'}</Descriptions.Item>
            <Descriptions.Item label="Hạn nộp">{formatDate(detail.dueDate)}</Descriptions.Item>
            <Descriptions.Item label="Hóa đơn đang hoạt động">{detail.activeInvoiceId ?? '—'}</Descriptions.Item>
            <Descriptions.Item label="Mã tham chiếu thanh toán">{detail.paymentReferenceCode || '—'}</Descriptions.Item>
            <Descriptions.Item label="QR URL" span={2}>{detail.qrCodeUrl || '—'}</Descriptions.Item>
            <Descriptions.Item label="Lý do hủy">{detail.cancelReason || '—'}</Descriptions.Item>
            <Descriptions.Item label="Thời điểm hủy">{formatDateTime(detail.cancelledAt)}</Descriptions.Item>
          </Descriptions>
        )}
      </Modal>

      <Modal
        title="Hủy khoản thu"
        open={Boolean(cancelTarget)}
        onCancel={() => {
          setCancelTarget(null);
          cancelForm.resetFields();
        }}
        onOk={() => cancelForm.submit()}
        confirmLoading={cancelling}
        okText="Xác nhận hủy"
        cancelText="Đóng"
        okButtonProps={{ danger: true }}
      >
        <Form form={cancelForm} layout="vertical" onFinish={submitCancellation}>
          <Form.Item
            name="reason"
            label="Lý do hủy"
            rules={[
              { required: true, whitespace: true, message: 'Nhập lý do hủy' },
              { max: 500, message: 'Lý do tối đa 500 ký tự' },
            ]}
          >
            <Input.TextArea rows={4} maxLength={500} showCount />
          </Form.Item>
        </Form>
      </Modal>
    </Space>
  );
}
