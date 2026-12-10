import { Button, Popconfirm, Space, Tag, Tooltip, Typography } from 'antd';
import { formatDateTime } from '../../../utils/format.js';
import { USER_ROLE_META, USER_STATUS_META } from '../utils/adminUserError.js';

const { Text } = Typography;

function parseSortState(sortParam) {
  if (typeof sortParam !== 'string' || !sortParam.includes(',')) {
    return { field: 'createdAt', order: 'descend' };
  }
  const [field, dir] = sortParam.split(',');
  return {
    field,
    order: dir === 'asc' ? 'ascend' : 'descend',
  };
}

function renderResidencyCell(record) {
  const hasAny =
    record.residentId != null ||
    Boolean(record.residentName) ||
    Boolean(record.apartmentCode);

  if (!hasAny) {
    return <Text type="secondary">Chưa liên kết</Text>;
  }

  return (
    <Space direction="vertical" size={2}>
      {record.apartmentCode ? (
        <Tag color="geekblue" style={{ marginInlineEnd: 0 }}>
          Căn hộ: {record.apartmentCode}
        </Tag>
      ) : null}
      {record.residentName ? (
        <Text style={{ fontSize: 12 }}>
          {record.residentName}
          {record.residentId != null ? ` (#${record.residentId})` : ''}
        </Text>
      ) : record.residentId != null ? (
        <Text style={{ fontSize: 12 }}>Nhân khẩu #{record.residentId}</Text>
      ) : null}
    </Space>
  );
}

export function buildUserTableColumns({
  currentSort,
  currentAdminId,
  unlockingId,
  onViewDetail,
  onOpenAction,
  onUnlock,
}) {
  const sortState = parseSortState(currentSort);
  const sortOrderFor = (field) => (sortState.field === field ? sortState.order : null);

  return [
    {
      title: 'Tên đăng nhập',
      dataIndex: 'username',
      key: 'username',
      sorter: true,
      sortOrder: sortOrderFor('username'),
      render: (value) => <Text strong>{value}</Text>,
    },
    {
      title: 'Họ và tên',
      dataIndex: 'fullName',
      key: 'fullName',
      sorter: true,
      sortOrder: sortOrderFor('fullName'),
    },
    {
      title: 'Liên hệ',
      key: 'contact',
      render: (_, record) => (
        <Space direction="vertical" size={0}>
          <Text>{record.email}</Text>
          <Text type="secondary" style={{ fontSize: 12 }}>
            {record.phone}
          </Text>
        </Space>
      ),
    },
    {
      title: 'Vai trò',
      dataIndex: 'role',
      key: 'role',
      sorter: true,
      sortOrder: sortOrderFor('role'),
      render: (role) => {
        const meta = USER_ROLE_META[role];
        return <Tag color={meta?.color || 'default'}>{meta?.label || role}</Tag>;
      },
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      sortOrder: sortOrderFor('status'),
      render: (status) => {
        const meta = USER_STATUS_META[status];
        return <Tag color={meta?.color || 'default'}>{meta?.label || status}</Tag>;
      },
    },
    {
      title: 'Cư trú',
      key: 'residency',
      render: (_, record) => renderResidencyCell(record),
    },
    {
      title: 'Ngày tạo',
      dataIndex: 'createdAt',
      key: 'createdAt',
      sorter: true,
      sortOrder: sortOrderFor('createdAt'),
      render: (value) => formatDateTime(value),
    },
    {
      title: 'Thao tác',
      key: 'actions',
      render: (_, record) => {
        const isSelf =
          currentAdminId !== null && Number(record.id) === currentAdminId;

        return (
          <Space wrap size="small">
            <Button size="small" onClick={() => onViewDetail(record.id)}>
              Chi tiết
            </Button>

            {record.status === 'PENDING' ? (
              <>
                <Button
                  size="small"
                  type="primary"
                  onClick={() => onOpenAction('approve', record)}
                >
                  Duyệt
                </Button>
                <Button
                  size="small"
                  danger
                  onClick={() => onOpenAction('reject', record)}
                >
                  Từ chối
                </Button>
                <Button size="small" onClick={() => onOpenAction('link', record)}>
                  Liên kết
                </Button>
              </>
            ) : null}

            {record.status === 'ACTIVE' ? (
              <>
                <Button size="small" onClick={() => onOpenAction('link', record)}>
                  Liên kết
                </Button>
                {isSelf ? (
                  <Tooltip title="Không thể tự khóa tài khoản của chính bạn">
                    <Button size="small" danger disabled>
                      Khóa
                    </Button>
                  </Tooltip>
                ) : (
                  <Button
                    size="small"
                    danger
                    onClick={() => onOpenAction('lock', record)}
                  >
                    Khóa
                  </Button>
                )}
              </>
            ) : null}

            {record.status === 'LOCKED' ? (
              <>
                <Popconfirm
                  title="Mở khóa tài khoản này?"
                  description="Tài khoản sẽ chuyển về trạng thái Đang hoạt động (ACTIVE)."
                  okText="Mở khóa"
                  cancelText="Hủy"
                  onConfirm={() => onUnlock(record)}
                >
                  <Button
                    size="small"
                    type="primary"
                    loading={unlockingId === record.id}
                  >
                    Mở khóa
                  </Button>
                </Popconfirm>
                <Button size="small" onClick={() => onOpenAction('link', record)}>
                  Liên kết
                </Button>
              </>
            ) : null}
          </Space>
        );
      },
    },
  ];
}
