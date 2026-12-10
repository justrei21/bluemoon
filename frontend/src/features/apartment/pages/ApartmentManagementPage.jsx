import { PlusOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Checkbox, Form, Input, Select, Space, Table, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  deleteApartment,
  listApartments,
  listFloors,
  restoreApartment,
} from '../../../api/apartmentApi.js';
import ApartmentDetailModal from '../components/ApartmentDetailModal.jsx';
import ApartmentFormModal from '../components/ApartmentFormModal.jsx';
import { buildApartmentTableColumns } from '../components/apartmentTableColumns.jsx';
import {
  ALLOWED_APARTMENT_SORTS,
  APARTMENT_STATUS_OPTIONS,
  APARTMENT_TYPE_OPTIONS,
  FLOOR_TYPE_LABELS,
  parseApartmentError,
} from '../utils/apartmentError.js';

const { Title } = Typography;

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_APARTMENT_SORT = 'code,asc';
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
  sort: DEFAULT_APARTMENT_SORT,
  keyword: '',
  floorNumber: undefined,
  type: undefined,
  status: undefined,
  includeDeleted: false,
};

export default function ApartmentManagementPage() {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [pageData, setPageData] = useState({ items: [], totalItems: 0 });
  const [floors, setFloors] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [feedback, setFeedback] = useState(null);
  const [formState, setFormState] = useState({ open: false, mode: 'create', apartment: null });
  const [detailApartmentId, setDetailApartmentId] = useState(null);
  const [mutatingId, setMutatingId] = useState(null);

  const loadFloors = useCallback(async () => {
    try {
      const data = await listFloors();
      setFloors(Array.isArray(data) ? data : []);
    } catch {
      setFloors([]);
    }
  }, []);

  const fetchApartments = useCallback(async (activeQuery) => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listApartments(activeQuery);
      setPageData({
        items: Array.isArray(data?.items) ? data.items : [],
        totalItems: typeof data?.totalItems === 'number' ? data.totalItems : 0,
      });
    } catch (error) {
      setLoadError(parseApartmentError(error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadFloors();
  }, [loadFloors]);

  useEffect(() => {
    fetchApartments(query);
  }, [fetchApartments, query]);

  const floorFilterOptions = useMemo(
    () =>
      floors.map((floor) => ({
        value: floor.number,
        label: `Tầng ${floor.number} — ${FLOOR_TYPE_LABELS[floor.type] || floor.type}`,
      })),
    [floors],
  );

  const floorTypeByNumber = useMemo(
    () => new Map(floors.map((floor) => [floor.number, floor.type])),
    [floors],
  );

  const handleFilterSubmit = (values) => {
    setFeedback(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      keyword: typeof values.keyword === 'string' ? values.keyword.trim() : '',
      floorNumber: values.floorNumber || undefined,
      type: values.type || undefined,
      status: values.status || undefined,
      includeDeleted: Boolean(values.includeDeleted),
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
      order && typeof field === 'string' && ALLOWED_APARTMENT_SORTS.has(field)
        ? `${field},${order === 'ascend' ? 'asc' : 'desc'}`
        : DEFAULT_APARTMENT_SORT;

    const nextSize = pagination?.pageSize || query.size;
    const sortOrSizeChanged = nextSort !== query.sort || nextSize !== query.size;
    const nextPage = sortOrSizeChanged ? 0 : Math.max((pagination?.current || 1) - 1, 0);
    setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize, sort: nextSort }));
  };

  const handleDelete = useCallback(
    async (record) => {
      setFeedback(null);
      setMutatingId(record.id);
      try {
        await deleteApartment(record.id);
        setFeedback({ type: 'success', text: `Đã xóa mềm căn hộ "${record.code}".` });
        await fetchApartments(query);
      } catch (error) {
        setFeedback({ type: 'error', text: parseApartmentError(error).message });
      } finally {
        setMutatingId(null);
      }
    },
    [fetchApartments, query],
  );

  const handleRestore = useCallback(
    async (record) => {
      setFeedback(null);
      setMutatingId(record.id);
      try {
        await restoreApartment(record.id);
        setFeedback({ type: 'success', text: `Đã khôi phục căn hộ "${record.code}".` });
        await fetchApartments(query);
      } catch (error) {
        setFeedback({ type: 'error', text: parseApartmentError(error).message });
      } finally {
        setMutatingId(null);
      }
    },
    [fetchApartments, query],
  );

  const handleSaved = (saved, savedMode) => {
    setFormState({ open: false, mode: 'create', apartment: null });
    const label = savedMode === 'edit' ? 'cập nhật' : 'tạo mới';
    setFeedback({ type: 'success', text: `Đã ${label} căn hộ "${saved?.code || ''}" thành công.` });
    fetchApartments(query);
  };

  const columns = useMemo(
    () =>
      buildApartmentTableColumns({
        currentSort: query.sort,
        floorTypeByNumber,
        mutatingId,
        onViewDetail: (id) => setDetailApartmentId(id),
        onEdit: (record) => setFormState({ open: true, mode: 'edit', apartment: record }),
        onDelete: handleDelete,
        onRestore: handleRestore,
      }),
    [floorTypeByNumber, handleDelete, handleRestore, mutatingId, query.sort],
  );

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card>
        <div style={HEADER_STYLE}>
          <Title level={4} style={{ margin: 0 }}>
            Quản lý Căn hộ
          </Title>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={() => fetchApartments(query)}>
              Làm mới
            </Button>
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => setFormState({ open: true, mode: 'create', apartment: null })}
            >
              Tạo mới căn hộ
            </Button>
          </Space>
        </div>

        {feedback ? (
          <Alert
            type={feedback.type}
            showIcon
            closable
            onClose={() => setFeedback(null)}
            message={feedback.text}
            style={{ marginBottom: 16 }}
          />
        ) : null}

        <Form form={filterForm} layout="inline" onFinish={handleFilterSubmit} style={{ rowGap: 12 }}>
          <Form.Item name="keyword" label="Mã căn">
            <Input placeholder="Ví dụ: T06-01" allowClear maxLength={50} style={{ width: 170 }} />
          </Form.Item>
          <Form.Item name="floorNumber" label="Tầng">
            <Select
              placeholder="Tất cả tầng"
              allowClear
              showSearch
              optionFilterProp="label"
              options={floorFilterOptions}
              style={{ width: 220 }}
            />
          </Form.Item>
          <Form.Item name="type" label="Loại căn">
            <Select placeholder="Tất cả loại" allowClear options={APARTMENT_TYPE_OPTIONS} style={{ width: 190 }} />
          </Form.Item>
          <Form.Item name="status" label="Trạng thái">
            <Select placeholder="Tất cả trạng thái" allowClear options={APARTMENT_STATUS_OPTIONS} style={{ width: 220 }} />
          </Form.Item>
          <Form.Item name="includeDeleted" valuePropName="checked" initialValue={false}>
            <Checkbox>Hiển thị căn hộ đã xóa</Checkbox>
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

      <Card>
        {loadError ? (
          <Alert type="error" showIcon message={loadError} style={{ marginBottom: 16 }} />
        ) : null}

        <Table
          rowKey="id"
          loading={loading}
          columns={columns}
          dataSource={pageData.items}
          onChange={handleTableChange}
          pagination={{
            current: query.page + 1,
            pageSize: query.size,
            total: pageData.totalItems,
            showSizeChanger: true,
            pageSizeOptions: [10, 20, 50, 100],
            showTotal: (total) => `Tổng ${total} căn hộ`,
          }}
        />
      </Card>

      <ApartmentFormModal
        open={formState.open}
        mode={formState.mode}
        apartment={formState.apartment}
        floors={floors}
        onClose={() => setFormState({ open: false, mode: 'create', apartment: null })}
        onSaved={handleSaved}
      />

      <ApartmentDetailModal
        apartmentId={detailApartmentId}
        onClose={() => setDetailApartmentId(null)}
      />
    </Space>
  );
}
