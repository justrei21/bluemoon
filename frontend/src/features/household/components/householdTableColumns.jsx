import { Button, Space, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';
import { HOUSEHOLD_STATUS_META } from '../utils/householdError.js';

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

export function buildHouseholdTableColumns({
  currentSort,
  onViewDetail,
  onEdit,
  onChangeHead,
  onEndHousehold,
}) {
  const sortState = parseSortState(currentSort);
  const sortOrderFor = (field) => (sortState.field === field ? sortState.order : null);

  return [
    {
      title: 'Mã hộ',
      dataIndex: 'code',
      key: 'code',
      sorter: true,
      sortOrder: sortOrderFor('code'),
      render: (value) => <Text strong>{value}</Text>,
    },
    {
      title: 'Căn hộ',
      dataIndex: 'apartmentCode',
      key: 'apartmentCode',
      sorter: true,
      sortOrder: sortOrderFor('apartmentCode'),
      render: (value) => <Tag color="geekblue">{value}</Tag>,
    },
    {
      title: 'Chủ hộ hiện tại',
      dataIndex: 'headResidentName',
      key: 'headResidentName',
      render: (name) => name || <Text type="secondary">—</Text>,
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      sortOrder: sortOrderFor('status'),
      render: (status) => {
        const meta = HOUSEHOLD_STATUS_META[status];
        return <Tag color={meta?.color || 'default'}>{meta?.label || status}</Tag>;
      },
    },
    {
      title: 'Ngày bắt đầu',
      dataIndex: 'startDate',
      key: 'startDate',
      sorter: true,
      sortOrder: sortOrderFor('startDate'),
      render: (value) => formatDate(value),
    },
    {
      title: 'Ngày kết thúc',
      dataIndex: 'endDate',
      key: 'endDate',
      sorter: true,
      sortOrder: sortOrderFor('endDate'),
      render: (value) => formatDate(value),
    },
    {
      title: 'Thao tác',
      key: 'actions',
      render: (_, record) => (
        <Space wrap size="small">
          <Button size="small" onClick={() => onViewDetail(record.id)}>
            Chi tiết
          </Button>
          <Button size="small" onClick={() => onEdit(record)}>
            Sửa
          </Button>
          {record.status === 'ACTIVE' ? (
            <>
              <Button size="small" type="primary" ghost onClick={() => onChangeHead(record)}>
                Đổi chủ hộ
              </Button>
              <Button size="small" danger onClick={() => onEndHousehold(record)}>
                Kết thúc hộ
              </Button>
            </>
          ) : null}
        </Space>
      ),
    },
  ];
}
