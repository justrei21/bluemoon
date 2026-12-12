import {
  Button,
  Card,
  DatePicker,
  Form,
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
import { createFeeRate, listFeeRates, listFeeTypes } from '../../../api/feeApi.js';
import { formatCurrencyVnd } from '../../../utils/format.js';

const { Title } = Typography;

const apartmentTypes = [
  { value: 'KIOT', label: 'Kiot' },
  { value: 'STANDARD', label: 'Nhà ở' },
  { value: 'PENTHOUSE', label: 'Penthouse' },
];

export default function FeeRatesPage() {
  const [form] = Form.useForm();
  const [feeTypes, setFeeTypes] = useState([]);
  const [rates, setRates] = useState({ items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 });
  const [loading, setLoading] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [filters, setFilters] = useState({});

  async function loadData(params = {}) {
    setLoading(true);
    try {
      const [types, page] = await Promise.all([
        feeTypes.length ? Promise.resolve(feeTypes) : listFeeTypes(),
        listFeeRates(params),
      ]);
      if (!feeTypes.length) setFeeTypes(types);
      setRates(page);
    } catch (error) {
      message.error(error.response?.data?.error?.message || 'Không thể tải đơn giá');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadData();
  }, []);

  async function handleCreate(values) {
    try {
      await createFeeRate({
        feeTypeCode: values.feeTypeCode,
        apartmentType: values.apartmentType || null,
        unitPrice: Number(values.unitPrice),
        effectiveFrom: values.effectiveFrom.startOf('month').format('YYYY-MM-DD'),
      });
      message.success('Thêm đơn giá thành công');
      setModalOpen(false);
      form.resetFields();
      await loadData(filters);
    } catch (error) {
      message.error(error.response?.data?.error?.message || 'Không thể thêm đơn giá');
    }
  }

  function applyFilter(values) {
    const next = {
      feeTypeCode: values.feeTypeCode || undefined,
      apartmentType: values.apartmentType || undefined,
      effectiveAt: values.effectiveAt?.format('YYYY-MM-DD') || undefined,
      page: 0,
      size: 20,
    };
    setFilters(next);
    loadData(next);
  }

  const columns = [
    { title: 'Loại phí', dataIndex: 'feeTypeCode', width: 180 },
    {
      title: 'Loại căn',
      dataIndex: 'apartmentType',
      render: (value) => value
        ? apartmentTypes.find((item) => item.value === value)?.label
        : <Tag>Áp dụng chung</Tag>,
    },
    {
      title: 'Đơn giá',
      dataIndex: 'unitPrice',
      render: (value) => formatCurrencyVnd(value),
    },
    {
      title: 'Hiệu lực từ',
      dataIndex: 'effectiveFrom',
    },
  ];

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Title level={4} style={{ margin: 0 }}>Quản lý Đơn giá</Title>

      <Card>
        <Form layout="inline" onFinish={applyFilter}>
          <Form.Item name="feeTypeCode">
            <Select
              allowClear
              placeholder="Loại phí"
              style={{ width: 220 }}
              options={feeTypes.map((item) => ({ value: item.code, label: item.name }))}
            />
          </Form.Item>
          <Form.Item name="apartmentType">
            <Select allowClear placeholder="Loại căn" style={{ width: 160 }} options={apartmentTypes} />
          </Form.Item>
          <Form.Item name="effectiveAt">
            <DatePicker placeholder="Hiệu lực đến ngày" />
          </Form.Item>
          <Button htmlType="submit" loading={loading}>Lọc</Button>
          <Button type="primary" onClick={() => setModalOpen(true)}>Thêm đơn giá</Button>
        </Form>
      </Card>

      <Card>
        <Table
          rowKey="id"
          loading={loading}
          columns={columns}
          dataSource={rates.items}
          pagination={{
            current: rates.page + 1,
            pageSize: rates.size,
            total: rates.totalItems,
            onChange: (page, size) => {
              const next = { ...filters, page: page - 1, size };
              setFilters(next);
              loadData(next);
            },
          }}
        />
      </Card>

      <Modal
        title="Thêm bảng đơn giá"
        open={modalOpen}
        onCancel={() => setModalOpen(false)}
        footer={null}
        destroyOnClose
      >
        <Form form={form} layout="vertical" onFinish={handleCreate}>
          <Form.Item name="feeTypeCode" label="Loại phí" rules={[{ required: true }]}>
            <Select
              options={feeTypes.map((item) => ({ value: item.code, label: item.name }))}
            />
          </Form.Item>
          <Form.Item name="apartmentType" label="Loại căn">
            <Select allowClear placeholder="Áp dụng chung" options={apartmentTypes} />
          </Form.Item>
          <Form.Item name="unitPrice" label="Đơn giá" rules={[{ required: true }]}>
            <InputNumber min={0} precision={2} style={{ width: '100%' }} addonAfter="đ" />
          </Form.Item>
          <Form.Item
            name="effectiveFrom"
            label="Tháng hiệu lực"
            rules={[{ required: true }]}
            initialValue={dayjs().startOf('month')}
          >
            <DatePicker picker="month" style={{ width: '100%' }} />
          </Form.Item>
          <Button type="primary" htmlType="submit" block>Thêm đơn giá</Button>
        </Form>
      </Modal>
    </Space>
  );
}
