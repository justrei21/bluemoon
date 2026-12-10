import { PlusOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, Input, Select, Space, Table, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { listAllActiveApartments } from '../../../api/apartmentApi.js';
import { listHouseholds } from '../../../api/householdApi.js';
import ChangeHeadModal from '../components/ChangeHeadModal.jsx';
import CreateHouseholdModal from '../components/CreateHouseholdModal.jsx';
import EditHouseholdModal from '../components/EditHouseholdModal.jsx';
import EndHouseholdModal from '../components/EndHouseholdModal.jsx';
import HouseholdDetailModal from '../components/HouseholdDetailModal.jsx';
import { buildHouseholdTableColumns } from '../components/householdTableColumns.jsx';
import {
  ALLOWED_HOUSEHOLD_SORTS,
  HOUSEHOLD_STATUS_OPTIONS,
  parseHouseholdError,
} from '../utils/householdError.js';

const { Title } = Typography;

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_HOUSEHOLD_SORT = 'createdAt,desc';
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
  sort: DEFAULT_HOUSEHOLD_SORT,
  keyword: '',
  status: undefined,
  apartmentId: undefined,
};

export default function HouseholdManagementPage() {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [pageData, setPageData] = useState({ items: [], totalItems: 0 });
  const [apartments, setApartments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [feedback, setFeedback] = useState(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [detailHouseholdId, setDetailHouseholdId] = useState(null);
  const [editingHousehold, setEditingHousehold] = useState(null);
  const [changingHeadHousehold, setChangingHeadHousehold] = useState(null);
  const [endingHousehold, setEndingHousehold] = useState(null);

  const reloadApartmentsForSelect = useCallback(async () => {
    try {
      const list = await listAllActiveApartments();
      if (Array.isArray(list)) {
        setApartments(list);
      }
    } catch {
      // Independent fallback so dropdown failure never blocks the household table (B103-FE-01).
    }
  }, []);

  const fetchHouseholds = useCallback(async (activeQuery) => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listHouseholds(activeQuery);
      setPageData({
        items: Array.isArray(data?.items) ? data.items : [],
        totalItems: typeof data?.totalItems === 'number' ? data.totalItems : 0,
      });
    } catch (error) {
      setLoadError(parseHouseholdError(error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    reloadApartmentsForSelect();
  }, [reloadApartmentsForSelect]);

  useEffect(() => {
    fetchHouseholds(query);
  }, [fetchHouseholds, query]);

  const apartmentFilterOptions = useMemo(
    () =>
      apartments.map((apt) => ({
        value: apt.id,
        label: `${apt.code} (Tầng ${apt.floorNumber})`,
      })),
    [apartments],
  );

  const handleFilterSubmit = (values) => {
    setFeedback(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      keyword: typeof values.keyword === 'string' ? values.keyword.trim() : '',
      status: values.status || undefined,
      apartmentId: values.apartmentId || undefined,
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
      order && typeof field === 'string' && ALLOWED_HOUSEHOLD_SORTS.has(field)
        ? `${field},${order === 'ascend' ? 'asc' : 'desc'}`
        : DEFAULT_HOUSEHOLD_SORT;

    const nextSize = pagination?.pageSize || query.size;
    const sortOrSizeChanged = nextSort !== query.sort || nextSize !== query.size;
    const nextPage = sortOrSizeChanged ? 0 : Math.max((pagination?.current || 1) - 1, 0);
    setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize, sort: nextSort }));
  };

  const handleRefreshAll = () => {
    fetchHouseholds(query);
    reloadApartmentsForSelect();
  };

  const handleCreated = (created) => {
    setCreateOpen(false);
    setFeedback({ type: 'success', text: `Đã lập hộ gia đình "${created?.code || ''}" thành công.` });
    fetchHouseholds(query);
    reloadApartmentsForSelect();
  };

  const handleEdited = (updated) => {
    setEditingHousehold(null);
    setFeedback({ type: 'success', text: `Đã cập nhật thông tin hộ gia đình "${updated?.code || ''}".` });
    fetchHouseholds(query);
  };

  const handleHeadChanged = (updated) => {
    setChangingHeadHousehold(null);
    setFeedback({ type: 'success', text: `Đã cập nhật chủ hộ mới cho hộ "${updated?.code || ''}".` });
    fetchHouseholds(query);
  };

  const handleEnded = (ended) => {
    setEndingHousehold(null);
    setFeedback({
      type: 'success',
      text: `Đã kết thúc hộ gia đình "${ended?.code || ''}" và đưa căn hộ về trạng thái Trống.`,
    });
    fetchHouseholds(query);
    reloadApartmentsForSelect();
  };

  const columns = useMemo(
    () =>
      buildHouseholdTableColumns({
        currentSort: query.sort,
        onViewDetail: (id) => setDetailHouseholdId(id),
        onEdit: (record) => setEditingHousehold(record),
        onChangeHead: (record) => setChangingHeadHousehold(record),
        onEndHousehold: (record) => setEndingHousehold(record),
      }),
    [query.sort],
  );

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card>
        <div style={HEADER_STYLE}>
          <Title level={4} style={{ margin: 0 }}>
            Quản lý Hộ gia đình
          </Title>
          <Space>
            <Button icon={<ReloadOutlined />} onClick={handleRefreshAll}>
              Làm mới
            </Button>
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
              Lập hộ gia đình mới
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
          <Form.Item name="keyword" label="Tìm kiếm">
            <Input placeholder="Mã hộ, mã căn, tên chủ hộ" allowClear maxLength={100} style={{ width: 220 }} />
          </Form.Item>
          <Form.Item name="apartmentId" label="Căn hộ">
            <Select
              placeholder="Tất cả căn hộ"
              allowClear
              showSearch
              optionFilterProp="label"
              options={apartmentFilterOptions}
              style={{ width: 210 }}
            />
          </Form.Item>
          <Form.Item name="status" label="Trạng thái">
            <Select placeholder="Tất cả trạng thái" allowClear options={HOUSEHOLD_STATUS_OPTIONS} style={{ width: 210 }} />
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
            showTotal: (total) => `Tổng ${total} hộ gia đình`,
          }}
        />
      </Card>

      <CreateHouseholdModal open={createOpen} apartments={apartments} onClose={() => setCreateOpen(false)} onCreated={handleCreated} />
      <HouseholdDetailModal householdId={detailHouseholdId} onClose={() => setDetailHouseholdId(null)} />
      <EditHouseholdModal household={editingHousehold} onClose={() => setEditingHousehold(null)} onSaved={handleEdited} />
      <ChangeHeadModal household={changingHeadHousehold} onClose={() => setChangingHeadHousehold(null)} onSaved={handleHeadChanged} />
      <EndHouseholdModal household={endingHousehold} onClose={() => setEndingHousehold(null)} onSaved={handleEnded} />
    </Space>
  );
}
