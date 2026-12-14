import { useCallback, useEffect, useMemo, useState } from 'react';
import { Alert, Button, Card, Col, DatePicker, Form, Input, Row, Select, Space, Table } from 'antd';
import { ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import dayjs from 'dayjs';
import {
  cancelTemporaryResidence,
  endTemporaryResidence,
  listTemporaryResidences,
} from '../../../api/temporaryStayApi.js';
import {
  ALLOWED_TEMP_RESIDENCE_SORTS,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  formatIsoDateInput,
  formatResidentOptionLabel,
  parseTemporaryStayError,
  TEMPORARY_STAY_STATUS_OPTIONS,
} from '../utils/temporaryStayError.js';
import { buildTemporaryResidenceColumns } from './temporaryResidenceColumns.jsx';

const DEFAULT_SORT = 'fromDate,desc';

const INITIAL_QUERY = {
  page: 0,
  size: 20,
  sort: DEFAULT_SORT,
  keyword: undefined,
  residentId: undefined,
  householdId: undefined,
  apartmentId: undefined,
  status: undefined,
  fromDate: undefined,
  toDate: undefined,
};

export default function TemporaryResidencesTab({
  households,
  apartments,
  residents,
  refreshVersion,
  onConvertPermanent,
  onMutated,
}) {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [items, setItems] = useState([]);
  const [totalItems, setTotalItems] = useState(0);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [actioningId, setActioningId] = useState(null);

  const residentOptions = useMemo(
    () => (Array.isArray(residents) ? residents.map((r) => ({ value: r.id, label: formatResidentOptionLabel(r) })) : []),
    [residents],
  );
  const householdOptions = useMemo(
    () => (Array.isArray(households) ? households.map((h) => ({ value: h.id, label: formatHouseholdOptionLabel(h) })) : []),
    [households],
  );
  const apartmentOptions = useMemo(
    () =>
      Array.isArray(apartments)
        ? apartments.map((a) => ({ value: a.id, label: `${a.code}${a.floorNumber ? ` (Tầng ${a.floorNumber})` : ''}` }))
        : [],
    [apartments],
  );

  const fetchList = useCallback(async (params) => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const pageData = await listTemporaryResidences(params);
      setItems(Array.isArray(pageData?.items) ? pageData.items : []);
      setTotalItems(Number(pageData?.totalItems) || 0);
    } catch (error) {
      setErrorMessage(parseTemporaryStayError(error).message);
      setItems([]);
      setTotalItems(0);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchList(query);
  }, [query, refreshVersion, fetchList]);

  function handleSearch(values) {
    if (values.fromDate && values.toDate && dayjs(values.toDate).isBefore(dayjs(values.fromDate), 'day')) {
      setErrorMessage('Đến ngày không được trước từ ngày.');
      return;
    }
    setErrorMessage(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      keyword: values.keyword?.trim() || undefined,
      residentId: values.residentId || undefined,
      householdId: values.householdId || undefined,
      apartmentId: values.apartmentId || undefined,
      status: values.status || undefined,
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
      if (ALLOWED_TEMP_RESIDENCE_SORTS.has(field)) {
        nextSort = `${field},${sorter.order === 'ascend' ? 'asc' : 'desc'}`;
      }
    }
    setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize, sort: nextSort }));
  }

  const handleEnd = useCallback(
    async (record) => {
      setActioningId(record.id);
      setErrorMessage(null);
      try {
        await endTemporaryResidence(record.id);
        onMutated?.(`Đã kết thúc đợt tạm trú của "${record.residentName}".`);
      } catch (error) {
        setErrorMessage(parseTemporaryStayError(error).message);
      } finally {
        setActioningId(null);
      }
    },
    [onMutated],
  );

  const handleCancel = useCallback(
    async (record) => {
      setActioningId(record.id);
      setErrorMessage(null);
      try {
        await cancelTemporaryResidence(record.id);
        onMutated?.(`Đã hủy đăng ký tạm trú của "${record.residentName}".`);
      } catch (error) {
        setErrorMessage(parseTemporaryStayError(error).message);
      } finally {
        setActioningId(null);
      }
    },
    [onMutated],
  );

  const columns = useMemo(
    () =>
      buildTemporaryResidenceColumns({
        onEnd: handleEnd,
        onCancel: handleCancel,
        onConvertPermanent,
        actioningId,
      }),
    [handleEnd, handleCancel, onConvertPermanent, actioningId],
  );

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      {errorMessage ? (
        <Alert type="error" showIcon closable message={errorMessage} onClose={() => setErrorMessage(null)} />
      ) : null}

      <Card size="small">
        <Form form={filterForm} name="tempResidenceFilterForm" layout="vertical" onFinish={handleSearch}>
          <Row gutter={12}>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="keyword" label="Từ khóa (Tên / CCCD / Địa chỉ / Căn)">
                <Input allowClear placeholder="Nhập tên, CCCD, địa chỉ..." />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="residentId" label="Nhân khẩu">
                <Select allowClear showSearch optionFilterProp="label" filterOption={filterSelectOptionByLabel} options={residentOptions} placeholder="Tất cả nhân khẩu" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="householdId" label="Hộ gia đình">
                <Select allowClear showSearch optionFilterProp="label" filterOption={filterSelectOptionByLabel} options={householdOptions} placeholder="Tất cả hộ gia đình" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="apartmentId" label="Căn hộ">
                <Select allowClear showSearch optionFilterProp="label" filterOption={filterSelectOptionByLabel} options={apartmentOptions} placeholder="Tất cả căn hộ" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="status" label="Trạng thái">
                <Select allowClear options={TEMPORARY_STAY_STATUS_OPTIONS} placeholder="Tất cả" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="fromDate" label="Từ ngày (giao khoảng)">
                <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Từ ngày" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12} md={8} lg={6}>
              <Form.Item name="toDate" label="Đến ngày (giao khoảng)">
                <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Đến ngày" />
              </Form.Item>
            </Col>
            <Col xs={24} md={8} lg={6} style={{ display: 'flex', alignItems: 'flex-end' }}>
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
        scroll={{ x: 1460 }}
        onChange={handleTableChange}
        pagination={{
          current: query.page + 1,
          pageSize: query.size,
          total: totalItems,
          showSizeChanger: true,
          pageSizeOptions: ['10', '20', '50', '100'],
          showTotal: (total) => `Tổng ${total} lượt tạm trú`,
        }}
      />
    </div>
  );
}
