import { PlusOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, Input, Select, Space, Table, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { listUsers, unlockUser } from '../../../api/userApi.js';
import { getAuthSession } from '../../../utils/authStorage.js';
import CreateAdminModal from '../components/CreateAdminModal.jsx';
import UserActionModals from '../components/UserActionModals.jsx';
import UserDetailModal from '../components/UserDetailModal.jsx';
import { buildUserTableColumns } from '../components/userTableColumns.jsx';
import {
  ALLOWED_USER_SORTS,
  USER_ROLE_OPTIONS,
  USER_STATUS_OPTIONS,
  parseAdminUserError,
} from '../utils/adminUserError.js';

const { Title } = Typography;

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_USER_SORT = 'createdAt,desc';

const INITIAL_QUERY = {
  page: 0,
  size: DEFAULT_PAGE_SIZE,
  sort: DEFAULT_USER_SORT,
  keyword: '',
  status: undefined,
  role: undefined,
};

const ACTION_SUCCESS_LABELS = {
  approve: 'Đã duyệt tài khoản thành công.',
  reject: 'Đã từ chối đăng ký tài khoản.',
  link: 'Đã cập nhật liên kết nhân khẩu thành công.',
  lock: 'Đã khóa tài khoản và thu hồi phiên đăng nhập hiện hành.',
};

function resolveCurrentAdminId() {
  const session = getAuthSession();
  const rawId = session?.user?.id ?? session?.userId;
  if (rawId === null || rawId === undefined || String(rawId).trim() === '') {
    return null;
  }
  const numeric = Number(rawId);
  return Number.isFinite(numeric) ? numeric : null;
}

export default function UserManagementPage() {
  const [filterForm] = Form.useForm();
  const [query, setQuery] = useState(INITIAL_QUERY);
  const [pageData, setPageData] = useState({ items: [], totalItems: 0 });
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [feedback, setFeedback] = useState(null);
  const [createModalOpen, setCreateModalOpen] = useState(false);
  const [actionState, setActionState] = useState(null);
  const [detailUserId, setDetailUserId] = useState(null);
  const [unlockingId, setUnlockingId] = useState(null);

  const currentAdminId = resolveCurrentAdminId();

  const fetchUsers = useCallback(async (activeQuery) => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await listUsers(activeQuery);
      setPageData({
        items: Array.isArray(data?.items) ? data.items : [],
        totalItems: typeof data?.totalItems === 'number' ? data.totalItems : 0,
      });
    } catch (error) {
      setLoadError(parseAdminUserError(error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchUsers(query);
  }, [fetchUsers, query]);

  const handleFilterSubmit = (values) => {
    setFeedback(null);
    setQuery((prev) => ({
      ...prev,
      page: 0,
      keyword: typeof values.keyword === 'string' ? values.keyword.trim() : '',
      status: values.status || undefined,
      role: values.role || undefined,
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
      order && typeof field === 'string' && ALLOWED_USER_SORTS.has(field)
        ? `${field},${order === 'ascend' ? 'asc' : 'desc'}`
        : DEFAULT_USER_SORT;

    const nextSize = pagination?.pageSize || query.size;
    const sortOrSizeChanged = nextSort !== query.sort || nextSize !== query.size;
    const nextPage = sortOrSizeChanged ? 0 : Math.max((pagination?.current || 1) - 1, 0);
    setQuery((prev) => ({ ...prev, page: nextPage, size: nextSize, sort: nextSort }));
  };

  const handleUnlock = useCallback(
    async (record) => {
      setFeedback(null);
      setUnlockingId(record.id);
      try {
        await unlockUser(record.id);
        setFeedback({
          type: 'success',
          message: `Đã mở khóa tài khoản "${record.username}" thành công.`,
        });
        fetchUsers(query);
      } catch (error) {
        setFeedback({ type: 'error', message: parseAdminUserError(error).message });
      } finally {
        setUnlockingId(null);
      }
    },
    [fetchUsers, query],
  );

  const handleActionCompleted = (mode, updatedUser) => {
    setActionState(null);
    const label = ACTION_SUCCESS_LABELS[mode] || 'Cập nhật tài khoản thành công.';
    const suffix = updatedUser?.username ? ` (${updatedUser.username})` : '';
    setFeedback({ type: 'success', message: `${label}${suffix}` });
    fetchUsers(query);
  };

  const handleAdminCreated = (created) => {
    setCreateModalOpen(false);
    setFeedback({
      type: 'success',
      message: `Đã tạo tài khoản Quản trị "${created?.username || ''}" thành công.`,
    });
    if (query.page === 0) {
      fetchUsers(query);
    } else {
      setQuery((prev) => ({ ...prev, page: 0 }));
    }
  };

  const columns = useMemo(
    () =>
      buildUserTableColumns({
        currentSort: query.sort,
        currentAdminId,
        unlockingId,
        onViewDetail: (id) => setDetailUserId(id),
        onOpenAction: (mode, user) => setActionState({ mode, user }),
        onUnlock: handleUnlock,
      }),
    [currentAdminId, handleUnlock, query.sort, unlockingId],
  );

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Card>
        <div
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: 12,
            marginBottom: 16,
          }}
        >
          <Title level={4} style={{ margin: 0 }}>
            Quản lý Tài khoản
          </Title>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateModalOpen(true)}>
            Tạo tài khoản Quản trị
          </Button>
        </div>

        <Form form={filterForm} layout="inline" onFinish={handleFilterSubmit}>
          <Form.Item name="keyword" label="Từ khóa" style={{ marginBottom: 8 }}>
            <Input allowClear placeholder="Tên đăng nhập, họ tên, email" maxLength={150} style={{ width: 240 }} />
          </Form.Item>

          <Form.Item name="status" label="Trạng thái" style={{ marginBottom: 8 }}>
            <Select allowClear placeholder="Tất cả trạng thái" options={USER_STATUS_OPTIONS} style={{ width: 190 }} />
          </Form.Item>

          <Form.Item name="role" label="Vai trò" style={{ marginBottom: 8 }}>
            <Select allowClear placeholder="Tất cả vai trò" options={USER_ROLE_OPTIONS} style={{ width: 190 }} />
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

      {feedback ? (
        <Alert type={feedback.type} showIcon closable message={feedback.message} onClose={() => setFeedback(null)} />
      ) : null}

      {loadError ? (
        <Alert
          type="error"
          showIcon
          message={loadError}
          action={
            <Button size="small" onClick={() => fetchUsers(query)}>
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
          scroll={{ x: 960 }}
          pagination={{
            current: query.page + 1,
            pageSize: query.size,
            total: pageData.totalItems,
            showSizeChanger: true,
            pageSizeOptions: ['10', '20', '50', '100'],
            showTotal: (total) => `Tổng ${total} tài khoản`,
          }}
        />
      </Card>

      <CreateAdminModal open={createModalOpen} onClose={() => setCreateModalOpen(false)} onCreated={handleAdminCreated} />
      <UserActionModals actionState={actionState} onClose={() => setActionState(null)} onCompleted={handleActionCompleted} />
      <UserDetailModal userId={detailUserId} onClose={() => setDetailUserId(null)} />
    </Space>
  );
}
