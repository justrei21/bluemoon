import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Alert, Button, Card, Col, DatePicker, Form, Row, Select, Space, Table } from 'antd';
import { ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import dayjs from 'dayjs';
import { listResidencyChanges } from '../../../api/residentApi.js';
import {
  ALLOWED_CHANGE_SORTS,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  formatIsoDateInput,
  formatResidentOptionLabel,
  parseResidentError,
  RESIDENCY_CHANGE_TYPE_OPTIONS,
} from '../utils/residentError.js';
import { buildResidencyChangeColumns } from './residencyChangeTableColumns.jsx';

const DEFAULT_SORT = 'effectiveDate,desc';

const INITIAL_QUERY = {
  page: 0,
  size: 20,
  sort: DEFAULT_SORT,
  residentId: undefined,
  householdId: undefined,
  apartmentId: undefined,
  type: undefined,
  fromDate: undefined,
  toDate: undefined,
};

export default function ResidencyChangesTab({
  households,
  apartments,
  residents,
  refreshVersion,
  focusResident,
  focusToken,
}) {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(() =>
    focusToken && focusResident?.id
      ? { ...INITIAL_QUERY, residentId: focusResident.id }
      : INITIAL_QUERY,
  );
  const lastAppliedFocusTokenRef = useRef(0);
  const [items, setItems] = useState([]);
  const [totalItems, setTotalItems] = useState(0);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const residentOptions = useMemo(() => {
    const list = Array.isArray(residents) ? residents : [];
    const options = list.map((item) => ({
      value: item.id,
      label: formatResidentOptionLabel(item),
    }));
    if (focusResident && !options.some((opt) => opt.value === focusResident.id)) {
      options.unshift({
        value: focusResident.id,
        label: formatResidentOptionLabel(focusResident) || focusResident.fullName,
      });
    }
    return options;
  }, [residents, focusResident]);

  const householdOptions = useMemo(
    () =>
      (Array.isArray(households) ? households : []).map((item) => ({
        value: item.id,
        label: formatHouseholdOptionLabel(item),
      })),
    [households],
  );

  const apartmentOptions = useMemo(
    () =>
      (Array.isArray(apartments) ? apartments : []).map((item) => ({
        value: item.id,
        label: `${item.code}${item.floorNumber ? ` (Tầng ${item.floorNumber})` : ''}`,
      })),
    [apartments],
  );

  useEffect(() => {
    if (!focusToken || !focusResident?.id || focusToken === lastAppliedFocusTokenRef.current) {
      return;
    }
    const isInitialMountApply = lastAppliedFocusTokenRef.current === 0;
    lastAppliedFocusTokenRef.current = focusToken;
    filterForm.resetFields();
    filterForm.setFieldsValue({ residentId: focusResident.id });
    setErrorMessage(null);
    if (!isInitialMountApply || query.residentId !== focusResident.id) {
      setQuery({
        ...INITIAL_QUERY,
        residentId: focusResident.id,
      });
    }
  }, [focusToken, focusResident, filterForm, query.residentId]);

  const fetchChanges = useCallback(async (params) => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const pageData = await listResidencyChanges(params);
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
    fetchChanges(query);
  }, [query, refreshVersion, fetchChanges]);

  function handleSearch(values) {
    if (
      values.fromDate &&
      values.toDate &&
      dayjs(values.toDate).isBefore(dayjs(values.fromDate), 'day')
    ) {
      setErrorMessage('Đến ngày không được trước từ ngày.');
      return;
    }
    setErrorMessage(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      residentId: values.residentId || undefined,
      householdId: values.householdId || undefined,
      apartmentId: values.apartmentId || undefined,
      type: values.type || undefined,
      fromDate: formatIsoDateInput(values.fromDate) || undefined,
      toDate: formatIsoDateInput(values.toDate) || undefined,
    }));
  }

  function handleReset() {
    filterForm.resetFields();
    setErrorMessage(null);
    setQuery(INITIAL_QUERY);
  }

  function handleTableChange(pagination, _, sorter) {
    const nextPage = Math.max(0, (pagination?.current || 1) - 1);
    const nextSize = pagination?.pageSize || query.size;
    let nextSort = DEFAULT_SORT;
    if (sorter && !Array.isArray(sorter) && sorter.order && sorter.field) {
      const field = String(sorter.field);
      if (ALLOWED_CHANGE_SORTS.has(field)) {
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

  const columns = useMemo(() => buildResidencyChangeColumns(), []);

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
        <Form
          form={filterForm}
          name="residencyChangeFilterForm"
          layout="vertical"
          onFinish={handleSearch}
        >
          <Row gutter={12}>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="residentId" label="Nhân khẩu">
                <Select
                  allowClear
                  showSearch
                  optionFilterProp="label"
                  filterOption={filterSelectOptionByLabel}
                  options={residentOptions}
                  placeholder="Tất cả nhân khẩu"
                />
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
              <Form.Item name="apartmentId" label="Căn hộ">
                <Select
                  allowClear
                  showSearch
                  optionFilterProp="label"
                  filterOption={filterSelectOptionByLabel}
                  options={apartmentOptions}
                  placeholder="Tất cả căn hộ"
                />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="type" label="Loại biến đổi">
                <Select allowClear options={RESIDENCY_CHANGE_TYPE_OPTIONS} placeholder="Tất cả" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="fromDate" label="Từ ngày">
                <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Từ ngày" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="toDate" label="Đến ngày">
                <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Đến ngày" />
              </Form.Item>
            </Col>
            <Col xs={24} md={8} lg={12} style={{ display: 'flex', alignItems: 'flex-end' }}>
              <Form.Item>
                <Space>
                  <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>
                    Lọc lịch sử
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
        scroll={{ x: 1260 }}
        onChange={handleTableChange}
        pagination={{
          current: query.page + 1,
          pageSize: query.size,
          total: totalItems,
          showSizeChanger: true,
          pageSizeOptions: ['10', '20', '50', '100'],
          showTotal: (total) => `Tổng ${total} biến đổi`,
        }}
      />
    </div>
  );
}
