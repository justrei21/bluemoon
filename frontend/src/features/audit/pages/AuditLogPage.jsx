import { ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import {
  Alert,
  AutoComplete,
  Button,
  Card,
  DatePicker,
  Form,
  InputNumber,
  Space,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { listAuditLogs } from '../../../api/auditApi.js';
import { formatDateTime } from '../../../utils/format.js';
import AuditDetailModal from '../components/AuditDetailModal.jsx';
import {
  ALLOWED_AUDIT_SORTS,
  SUGGESTED_AUDIT_ACTIONS,
  SUGGESTED_ENTITY_TYPES,
  createOptionalPositiveIntRule,
  normalizeDayjsDate,
  parseAuditApiError,
  parseAuditSortState,
} from '../utils/auditError.js';

const { Title, Text } = Typography;

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_AUDIT_SORT = 'createdAt,desc';

const INITIAL_QUERY = {
  page: 0,
  size: DEFAULT_PAGE_SIZE,
  sort: DEFAULT_AUDIT_SORT,
  actorUserId: undefined,
  action: '',
  entityType: '',
  entityId: undefined,
  fromDate: '',
  toDate: '',
};

export default function AuditLogPage() {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [pageData, setPageData] = useState({ items: [], totalItems: 0 });
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [filterError, setFilterError] = useState(null);
  const [selectedRecord, setSelectedRecord] = useState(null);

  const fetchLogs = useCallback(async (activeQuery) => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listAuditLogs(activeQuery);
      setPageData({
        items: Array.isArray(data?.items) ? data.items : [],
        totalItems: typeof data?.totalItems === 'number' ? data.totalItems : 0,
      });
    } catch (error) {
      setLoadError(parseAuditApiError(error));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchLogs(query);
  }, [fetchLogs, query]);

  const handleFilterSubmit = (values) => {
    const fromParsed = normalizeDayjsDate(values.fromDate);
    const toParsed = normalizeDayjsDate(values.toDate);
    if (fromParsed && toParsed && toParsed.isBefore(fromParsed, 'day')) {
      setFilterError('Ngày kết thúc không được nhỏ hơn ngày bắt đầu.');
      return;
    }

    setFilterError(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      actorUserId: values.actorUserId ?? undefined,
      action: typeof values.action === 'string' ? values.action.trim() : '',
      entityType: typeof values.entityType === 'string' ? values.entityType.trim() : '',
      entityId: values.entityId ?? undefined,
      fromDate: fromParsed ? fromParsed.format('YYYY-MM-DD') : '',
      toDate: toParsed ? toParsed.format('YYYY-MM-DD') : '',
    }));
  };

  const handleResetFilters = () => {
    filterForm.resetFields();
    setFilterError(null);
    setQuery(INITIAL_QUERY);
  };

  const handleTableChange = (pagination, _filters, sorter) => {
    const singleSorter = Array.isArray(sorter) ? sorter[0] : sorter;
    const field = singleSorter?.field;
    const order = singleSorter?.order;
    const nextSort =
      order && typeof field === 'string' && ALLOWED_AUDIT_SORTS.has(field)
        ? `${field},${order === 'ascend' ? 'asc' : 'desc'}`
        : DEFAULT_AUDIT_SORT;

    const nextSize = pagination?.pageSize || query.size;
    const sortOrSizeChanged = nextSort !== query.sort || nextSize !== query.size;
    const nextPage = sortOrSizeChanged ? 0 : Math.max((pagination?.current || 1) - 1, 0);
    setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize, sort: nextSort }));
  };

  const columns = useMemo(() => {
    const sortState = parseAuditSortState(query.sort);
    const sortOrderFor = (field) => (sortState.field === field ? sortState.order : null);

    return [
      {
        title: 'Thời gian',
        dataIndex: 'createdAt',
        key: 'createdAt',
        sorter: true,
        sortOrder: sortOrderFor('createdAt'),
        render: (value) => formatDateTime(value),
      },
      {
        title: 'Người thực hiện',
        key: 'actor',
        render: (_, record) =>
          record.actorUserId != null ? (
            <span>
              <Text strong>{record.actorUsername || '—'}</Text>{' '}
              <Text type="secondary">(#{record.actorUserId})</Text>
            </span>
          ) : (
            <Tag>Hệ thống</Tag>
          ),
      },
      {
        title: 'Hành động',
        dataIndex: 'action',
        key: 'action',
        sorter: true,
        sortOrder: sortOrderFor('action'),
        render: (value) => <Tag color="blue">{value}</Tag>,
      },
      {
        title: 'Đối tượng',
        dataIndex: 'entityType',
        key: 'entityType',
        sorter: true,
        sortOrder: sortOrderFor('entityType'),
        render: (_, record) =>
          record.entityId != null
            ? `${record.entityType || '—'} #${record.entityId}`
            : record.entityType || '—',
      },
      {
        title: 'Chi tiết',
        key: 'detail',
        render: (_, record) => (
          <Button size="small" onClick={() => setSelectedRecord(record)}>
            Xem
          </Button>
        ),
      },
    ];
  }, [query.sort]);

  const filterOptionCaseInsensitive = (input, opt) =>
    (opt?.value ?? '').toLowerCase().includes(input.toLowerCase());

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card>
        <Title level={4} style={{ marginTop: 0, marginBottom: 16 }}>
          Nhật ký hệ thống (AuditLog)
        </Title>

        <Form form={filterForm} layout="inline" onFinish={handleFilterSubmit}>
          <Form.Item
            name="actorUserId"
            label="ID người thực hiện"
            rules={[createOptionalPositiveIntRule('ID người thực hiện')]}
            style={{ marginBottom: 8 }}
          >
            <InputNumber min={1} precision={0} step={1} placeholder="VD: 1" style={{ width: 130 }} />
          </Form.Item>

          <Form.Item name="action" label="Hành động" style={{ marginBottom: 8 }}>
            <AutoComplete
              allowClear
              options={SUGGESTED_AUDIT_ACTIONS}
              placeholder="Chọn hoặc nhập action"
              style={{ width: 210 }}
              filterOption={filterOptionCaseInsensitive}
            />
          </Form.Item>

          <Form.Item name="entityType" label="Đối tượng" style={{ marginBottom: 8 }}>
            <AutoComplete
              allowClear
              options={SUGGESTED_ENTITY_TYPES}
              placeholder="VD: USER"
              style={{ width: 140 }}
              filterOption={filterOptionCaseInsensitive}
            />
          </Form.Item>

          <Form.Item
            name="entityId"
            label="ID đối tượng"
            rules={[createOptionalPositiveIntRule('ID đối tượng')]}
            style={{ marginBottom: 8 }}
          >
            <InputNumber min={1} precision={0} step={1} placeholder="VD: 10" style={{ width: 130 }} />
          </Form.Item>

          <Form.Item name="fromDate" label="Từ ngày" style={{ marginBottom: 8 }}>
            <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" />
          </Form.Item>

          <Form.Item name="toDate" label="Đến ngày" style={{ marginBottom: 8 }}>
            <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" />
          </Form.Item>

          <Form.Item style={{ marginBottom: 8 }}>
            <Space>
              <Button type="primary" htmlType="submit" icon={<SearchOutlined />}>
                Lọc
              </Button>
              <Button icon={<ReloadOutlined />} onClick={handleResetFilters}>
                Đặt lại
              </Button>
            </Space>
          </Form.Item>
        </Form>
      </Card>

      {filterError ? (
        <Alert type="error" showIcon closable message={filterError} onClose={() => setFilterError(null)} />
      ) : null}

      {loadError ? (
        <Alert
          type="error"
          showIcon
          message={loadError}
          action={
            <Button size="small" onClick={() => fetchLogs(query)}>
              Thử lại
            </Button>
          }
        />
      ) : null}

      <Card>
        <Table
          rowKey="id"
          columns={columns}
          dataSource={pageData.items}
          loading={loading}
          onChange={handleTableChange}
          scroll={{ x: 820 }}
          pagination={{
            current: query.page + 1,
            pageSize: query.size,
            total: pageData.totalItems,
            showSizeChanger: true,
            pageSizeOptions: ['10', '20', '50', '100'],
            showTotal: (total) => `Tổng ${total} bản ghi`,
          }}
        />
      </Card>

      <AuditDetailModal record={selectedRecord} onClose={() => setSelectedRecord(null)} />
    </Space>
  );
}
