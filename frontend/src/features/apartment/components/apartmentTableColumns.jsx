import { Button, Popconfirm, Space, Tag, Tooltip, Typography } from 'antd';
import {
  APARTMENT_STATUS_META,
  APARTMENT_TYPE_META,
  FLOOR_TYPE_LABELS,
  formatAreaM2,
} from '../utils/apartmentError.js';

const { Text } = Typography;

function parseSortState(sortParam) {
  if (typeof sortParam !== 'string' || !sortParam.includes(',')) {
    return { field: 'code', order: 'ascend' };
  }
  const [field, dir] = sortParam.split(',');
  return {
    field,
    order: dir === 'desc' ? 'descend' : 'ascend',
  };
}

export function buildApartmentTableColumns({
  currentSort,
  floorTypeByNumber,
  mutatingId,
  onViewDetail,
  onEdit,
  onDelete,
  onRestore,
}) {
  const sortState = parseSortState(currentSort);
  const sortOrderFor = (field) => (sortState.field === field ? sortState.order : null);

  return [
    {
      title: 'Mã căn hộ',
      dataIndex: 'code',
      key: 'code',
      sorter: true,
      sortOrder: sortOrderFor('code'),
      render: (value, record) => (
        <Space size={6}>
          <Text strong delete={Boolean(record.deleted)}>
            {value}
          </Text>
          {record.deleted ? <Tag color="red">Đã xóa</Tag> : null}
        </Space>
      ),
    },
    {
      title: 'Tầng',
      dataIndex: 'floorNumber',
      key: 'floorNumber',
      sorter: true,
      sortOrder: sortOrderFor('floorNumber'),
      render: (floorNumber) => {
        const floorType = floorTypeByNumber?.get(floorNumber);
        const typeLabel = floorType ? FLOOR_TYPE_LABELS[floorType] || floorType : null;
        return (
          <Space direction="vertical" size={0}>
            <Text>Tầng {floorNumber}</Text>
            {typeLabel ? (
              <Text type="secondary" style={{ fontSize: 12 }}>
                {typeLabel}
              </Text>
            ) : null}
          </Space>
        );
      },
    },
    {
      title: 'Diện tích',
      dataIndex: 'area',
      key: 'area',
      align: 'right',
      sorter: true,
      sortOrder: sortOrderFor('area'),
      render: (value) => formatAreaM2(value),
    },
    {
      title: 'Loại căn',
      dataIndex: 'type',
      key: 'type',
      sorter: true,
      sortOrder: sortOrderFor('type'),
      render: (type) => {
        const meta = APARTMENT_TYPE_META[type];
        return <Tag color={meta?.color || 'default'}>{meta?.label || type}</Tag>;
      },
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      sortOrder: sortOrderFor('status'),
      render: (status) => {
        const meta = APARTMENT_STATUS_META[status];
        return <Tag color={meta?.color || 'default'}>{meta?.label || status}</Tag>;
      },
    },
    {
      title: 'Hộ đang cư trú',
      key: 'activeHousehold',
      render: (_, record) =>
        record.activeHouseholdId != null ? (
          <Tag color="blue">{record.activeHouseholdCode || `Hộ #${record.activeHouseholdId}`}</Tag>
        ) : (
          <Text type="secondary">Trống</Text>
        ),
    },
    {
      title: 'Thao tác',
      key: 'actions',
      render: (_, record) => {
        const hasActiveHousehold = record.activeHouseholdId != null;
        return (
          <Space wrap size="small">
            <Button size="small" onClick={() => onViewDetail(record.id)}>
              Chi tiết
            </Button>

            {!record.deleted ? (
              <>
                <Button size="small" onClick={() => onEdit(record)}>
                  Sửa
                </Button>
                {hasActiveHousehold ? (
                  <Tooltip title="Không thể xóa căn hộ đang có hộ gia đình cư trú (ACTIVE)">
                    <Button size="small" danger disabled>
                      Xóa
                    </Button>
                  </Tooltip>
                ) : (
                  <Popconfirm
                    title="Xóa mềm căn hộ này?"
                    description="Mã căn sẽ được giữ chỗ và có thể khôi phục khi cần."
                    okText="Xóa mềm"
                    cancelText="Hủy"
                    onConfirm={() => onDelete(record)}
                  >
                    <Button size="small" danger loading={mutatingId === record.id}>
                      Xóa
                    </Button>
                  </Popconfirm>
                )}
              </>
            ) : (
              <Popconfirm
                title="Khôi phục căn hộ đã xóa?"
                description="Căn hộ sẽ được đưa trở lại danh sách hoạt động."
                okText="Khôi phục"
                cancelText="Hủy"
                onConfirm={() => onRestore(record)}
              >
                <Button size="small" type="primary" loading={mutatingId === record.id}>
                  Khôi phục
                </Button>
              </Popconfirm>
            )}
          </Space>
        );
      },
    },
  ];
}
