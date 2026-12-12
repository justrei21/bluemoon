import { PlusOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, Input, Select, Space, Table, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { listAllHouseholds, listVehicles } from '../../../api/vehicleApi.js';
import CancelVehicleModal from '../components/CancelVehicleModal.jsx';
import RegisterVehicleModal from '../components/RegisterVehicleModal.jsx';
import VehicleDetailModal from '../components/VehicleDetailModal.jsx';
import { buildVehicleTableColumns } from '../components/vehicleTableColumns.jsx';
import {
  ALLOWED_VEHICLE_SORTS,
  parseVehicleError,
  VEHICLE_STATUS_OPTIONS,
  VEHICLE_TYPE_OPTIONS,
} from '../utils/vehicleError.js';

const { Title } = Typography;

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_VEHICLE_SORT = 'createdAt,desc';
const HEADER_STYLE = {
  display: 'flex',
  justifyContent: 'space-between',
  alignItems: 'center',
  flexWrap: 'wrap',
  gap: 12,
  marginBottom: 16,
};

const INITIAL_QUERY = {
  page: 0,
  size: DEFAULT_PAGE_SIZE,
  sort: DEFAULT_VEHICLE_SORT,
  plate: '',
  apartmentCode: '',
  householdId: undefined,
  type: undefined,
  status: undefined,
};

function filterOptionByLabel(input, option) {
  return String(option?.label ?? '').toLowerCase().includes(input.trim().toLowerCase());
}

export default function VehicleManagementPage() {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [pageData, setPageData] = useState({ items: [], totalItems: 0 });
  const [households, setHouseholds] = useState([]);
  const [householdsLoading, setHouseholdsLoading] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [feedback, setFeedback] = useState(null);
  const [registerOpen, setRegisterOpen] = useState(false);
  const [detailVehicleId, setDetailVehicleId] = useState(null);
  const [cancellingVehicle, setCancellingVehicle] = useState(null);

  const loadHouseholdsForSelect = useCallback(async () => {
    setHouseholdsLoading(true);
    try {
      const list = await listAllHouseholds();
      if (Array.isArray(list)) {
        setHouseholds(list);
      }
    } catch {
      // Independent fallback so dropdown failure never blocks the vehicle list table.
    } finally {
      setHouseholdsLoading(false);
    }
  }, []);

  const fetchVehicles = useCallback(async (activeQuery) => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listVehicles(activeQuery);
      setPageData({
        items: Array.isArray(data?.items) ? data.items : [],
        totalItems: typeof data?.totalItems === 'number' ? data.totalItems : 0,
      });
    } catch (error) {
      setLoadError(parseVehicleError(error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadHouseholdsForSelect();
  }, [loadHouseholdsForSelect]);

  useEffect(() => {
    fetchVehicles(query);
  }, [fetchVehicles, query]);

  const householdFilterOptions = useMemo(
    () =>
      households.map((h) => ({
        value: h.id,
        label: `${h.code} — ${h.apartmentCode || '—'} (${h.status === 'ACTIVE' ? 'Đang cư trú' : 'Đã kết thúc'})`,
      })),
    [households],
  );

  const handleFilterSubmit = (values) => {
    setFeedback(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      plate: typeof values.plate === 'string' ? values.plate.trim() : '',
      apartmentCode: typeof values.apartmentCode === 'string' ? values.apartmentCode.trim() : '',
      householdId: values.householdId || undefined,
      type: values.type || undefined,
      status: values.status || undefined,
    }));
  };

  const handleResetFilters = () => {
    filterForm.resetFields();
    setFeedback(null);
    setQuery(INITIAL_QUERY);
  };

  const handleTableChange = (pagination, _filters, sorter) => {
    const singleSorter = Array.isArray(sorter) ? sorter[0] : sorter;
    const field = singleSorter?.field;
    const order = singleSorter?.order;
    const nextSort =
      order && typeof field === 'string' && ALLOWED_VEHICLE_SORTS.has(field)
        ? `${field},${order === 'ascend' ? 'asc' : 'desc'}`
        : DEFAULT_VEHICLE_SORT;

    setQuery((prev) => ({
      ...prev,
      page: Math.max(0, (pagination?.current ?? 1) - 1),
      size: pagination?.pageSize ?? prev.size,
      sort: nextSort,
    }));
  };

  const handleRegisterSuccess = (created) => {
    setRegisterOpen(false);
    setFeedback({
      type: 'success',
      message: `Đã đăng ký phương tiện "${created?.plate || ''}" thành công.`,
    });
    if (query.page === 0) {
      fetchVehicles(query);
    } else {
      setQuery((prev) => ({ ...prev, page: 0 }));
    }
  };

  const handleCancelSuccess = (updated) => {
    setCancellingVehicle(null);
    setFeedback({
      type: 'success',
      message: `Đã hủy đăng ký phương tiện "${updated?.plate || ''}" thành công.`,
    });
    fetchVehicles(query);
  };

  const columns = useMemo(
    () =>
      buildVehicleTableColumns({
        onViewDetail: (record) => setDetailVehicleId(record.id),
        onCancelVehicle: (record) => setCancellingVehicle(record),
      }),
    [],
  );

  return (
    <div>
      <div style={HEADER_STYLE}>
        <Title level={3} style={{ margin: 0 }}>
          Quản lý Phương tiện
        </Title>
        <Space>
          <Button icon={<ReloadOutlined />} onClick={() => fetchVehicles(query)} loading={loading}>
            Làm mới
          </Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setRegisterOpen(true)}>
            Đăng ký phương tiện
          </Button>
        </Space>
      </div>

      {feedback && (
        <Alert
          type={feedback.type}
          showIcon
          closable
          message={feedback.message}
          onClose={() => setFeedback(null)}
          style={{ marginBottom: 16 }}
        />
      )}

      {loadError && (
        <Alert
          type="error"
          showIcon
          message={loadError}
          action={<Button size="small" onClick={() => fetchVehicles(query)}>Thử lại</Button>}
          style={{ marginBottom: 16 }}
        />
      )}

      <Card size="small" style={{ marginBottom: 16 }}>
        <Form
          form={filterForm}
          name="vehicleFilterForm"
          layout="inline"
          onFinish={handleFilterSubmit}
          style={{ rowGap: 12 }}
        >
          <Form.Item name="plate">
            <Input placeholder="Biển số (VD: 29B1)" allowClear maxLength={20} style={{ width: 170 }} />
          </Form.Item>
          <Form.Item name="apartmentCode">
            <Input placeholder="Mã căn hộ (VD: T06-01)" allowClear maxLength={20} style={{ width: 170 }} />
          </Form.Item>
          <Form.Item name="householdId">
            <Select
              allowClear
              showSearch
              optionFilterProp="label"
              filterOption={filterOptionByLabel}
              loading={householdsLoading}
              placeholder="Hộ gia đình"
              options={householdFilterOptions}
              style={{ width: 250 }}
            />
          </Form.Item>
          <Form.Item name="type">
            <Select allowClear placeholder="Loại xe" options={VEHICLE_TYPE_OPTIONS} style={{ width: 130 }} />
          </Form.Item>
          <Form.Item name="status">
            <Select allowClear placeholder="Trạng thái" options={VEHICLE_STATUS_OPTIONS} style={{ width: 200 }} />
          </Form.Item>
          <Form.Item>
            <Space>
              <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>
                Lọc
              </Button>
              <Button onClick={handleResetFilters}>Đặt lại</Button>
            </Space>
          </Form.Item>
        </Form>
      </Card>

      <Card size="small">
        <Table
          rowKey="id"
          loading={loading}
          columns={columns}
          dataSource={pageData.items}
          onChange={handleTableChange}
          scroll={{ x: 1080 }}
          pagination={{
            current: query.page + 1,
            pageSize: query.size,
            total: pageData.totalItems,
            showSizeChanger: true,
            pageSizeOptions: ['10', '20', '50', '100'],
            showTotal: (total) => `Tổng ${total} phương tiện`,
          }}
        />
      </Card>

      <VehicleDetailModal
        open={detailVehicleId !== null}
        vehicleId={detailVehicleId}
        onClose={() => setDetailVehicleId(null)}
      />
      <RegisterVehicleModal
        open={registerOpen}
        households={households}
        householdsLoading={householdsLoading}
        onCancel={() => setRegisterOpen(false)}
        onSuccess={handleRegisterSuccess}
      />
      <CancelVehicleModal
        open={cancellingVehicle !== null}
        vehicle={cancellingVehicle}
        onCancel={() => setCancellingVehicle(null)}
        onSuccess={handleCancelSuccess}
      />
    </div>
  );
}
