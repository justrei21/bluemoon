import { useCallback, useEffect, useMemo, useState } from 'react';
import { Alert, Button, Card, Col, Form, Input, Row, Select, Space, Table } from 'antd';
import { ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { deleteResident, listResidents } from '../../../api/residentApi.js';
import {
  ALLOWED_RESIDENT_SORTS,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  parseResidentError,
  RESIDENCE_TYPE_OPTIONS,
  RESIDENT_STATUS_OPTIONS,
} from '../utils/residentError.js';
import { buildResidentColumns } from './residentTableColumns.jsx';

const DEFAULT_SORT = 'createdAt,desc';

const INITIAL_QUERY = {
  page: 0,
  size: 20,
  sort: DEFAULT_SORT,
  keyword: undefined,
  identityNumber: undefined,
  householdId: undefined,
  apartmentCode: undefined,
  residenceType: undefined,
  status: undefined,
};

export default function ResidentsTab({
  households,
  refreshVersion,
  onViewDetail,
  onEdit,
  onRecordChange,
  onDeleted,
}) {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [items, setItems] = useState([]);
  const [totalItems, setTotalItems] = useState(0);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [deletingId, setDeletingId] = useState(null);

  const householdOptions = useMemo(
    () =>
      (Array.isArray(households) ? households : []).map((item) => ({
        value: item.id,
        label: formatHouseholdOptionLabel(item),
      })),
    [households],
  );

  const fetchResidents = useCallback(async (params) => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const pageData = await listResidents(params);
      const list = Array.isArray(pageData?.items) ? pageData.items : [];
      setItems(list);
      setTotalItems(Number(pageData?.totalItems) || 0);
    } catch (error) {
      setErrorMessage(parseResidentError(error).message);
      setItems([]);
      setTotalItems(0);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchResidents(query);
  }, [query, refreshVersion, fetchResidents]);

  function handleSearch(values) {
    setQuery((prev) => ({
      ...prev,
      page: 0,
      keyword: values.keyword?.trim() || undefined,
      identityNumber: values.identityNumber?.trim() || undefined,
      householdId: values.householdId || undefined,
      apartmentCode: values.apartmentCode?.trim() || undefined,
      residenceType: values.residenceType || undefined,
      status: values.status || undefined,
    }));
  }

  function handleReset() {
    filterForm.resetFields();
    setQuery(INITIAL_QUERY);
  }

  function handleTableChange(pagination, _, sorter) {
    const nextPage = Math.max(0, (pagination?.current || 1) - 1);
    const nextSize = pagination?.pageSize || query.size;
    let nextSort = DEFAULT_SORT;
    if (sorter && !Array.isArray(sorter) && sorter.order && sorter.field) {
      const field = String(sorter.field);
      if (ALLOWED_RESIDENT_SORTS.has(field)) {
        nextSort = `${field},${sorter.order === 'ascend' ? 'asc' : 'desc'}`;
      }
    }
    setQuery((prev) => ({
      ...prev,
      page: nextPage,
      size: nextSize,
      sort: nextSort,
    }));
  }

  const handleDelete = useCallback(
    async (record) => {
      setDeletingId(record.id);
      setErrorMessage(null);
      try {
        await deleteResident(record.id);
        onDeleted?.(record);
      } catch (error) {
        setErrorMessage(parseResidentError(error).message);
      } finally {
        setDeletingId(null);
      }
    },
    [onDeleted],
  );

  const columns = useMemo(
    () =>
      buildResidentColumns({
        onViewDetail,
        onEdit,
        onRecordChange,
        onDelete: handleDelete,
        deletingId,
      }),
    [onViewDetail, onEdit, onRecordChange, handleDelete, deletingId],
  );

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {errorMessage ? (
        <Alert
          type="error"
          showIcon
          closable
          message={errorMessage}
          onClose={() => setErrorMessage(null)}
        />
      ) : null}

      <Card size="small">
        <Form form={filterForm} name="residentFilterForm" layout="vertical" onFinish={handleSearch}>
          <Row gutter={12}>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="keyword" label="Từ khóa (Họ tên / SĐT / CCCD)">
                <Input allowClear placeholder="Nhập tên, SĐT hoặc CCCD..." />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="identityNumber" label="Số CCCD/CMND">
                <Input allowClear placeholder="VD: 001095..." />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="householdId" label="Hộ gia đình">
                <Select
                  allowClear
                  showSearch
                  optionFilterProp="label"
                  filterOption={filterSelectOptionByLabel}
                  options={householdOptions}
                  placeholder="Tất cả hộ gia đình"
                />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="apartmentCode" label="Mã căn hộ">
                <Input allowClear placeholder="VD: T06-01" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="residenceType" label="Loại cư trú">
                <Select allowClear options={RESIDENCE_TYPE_OPTIONS} placeholder="Tất cả" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="status" label="Trạng thái">
                <Select allowClear options={RESIDENT_STATUS_OPTIONS} placeholder="Tất cả" />
              </Form.Item>
            </Col>
            <Col xs={24} md={8} lg={12} style={{ display: 'flex', alignItems: 'flex-end' }}>
              <Form.Item>
                <Space>
                  <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>
                    Tìm kiếm
                  </Button>
                  <Button onClick={handleReset} icon={<ReloadOutlined />}>
                    Đặt lại
                  </Button>
                </Space>
              </Form.Item>
            </Col>
          </Row>
        </Form>
      </Card>

      <Table
        rowKey="id"
        columns={columns}
        dataSource={items}
        loading={loading}
        scroll={{ x: 1480 }}
        onChange={handleTableChange}
        pagination={{
          current: query.page + 1,
          pageSize: query.size,
          total: totalItems,
          showSizeChanger: true,
          pageSizeOptions: ['10', '20', '50', '100'],
          showTotal: (total) => `Tổng ${total} nhân khẩu`,
        }}
      />
    </div>
  );
}
