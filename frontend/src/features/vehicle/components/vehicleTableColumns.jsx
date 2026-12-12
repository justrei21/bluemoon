import { Button, Space, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';
import { VEHICLE_STATUS_META, VEHICLE_TYPE_META } from '../utils/vehicleError.js';

const { Text } = Typography;

export function buildVehicleTableColumns({ onViewDetail, onCancelVehicle }) {
  return [
    {
      title: 'Biển số',
      dataIndex: 'plate',
      key: 'plate',
      sorter: true,
      width: 150,
      render: (value) => <Text strong>{value || '—'}</Text>,
    },
    {
      title: 'Loại xe',
      dataIndex: 'type',
      key: 'type',
      sorter: true,
      width: 120,
      render: (type) => {
        const meta = VEHICLE_TYPE_META[type] || { color: 'default', label: type || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Căn hộ',
      dataIndex: 'apartmentCode',
      key: 'apartmentCode',
      sorter: true,
      width: 110,
      render: (code) => (code ? <Tag color="geekblue">{code}</Tag> : '—'),
    },
    {
      title: 'Hộ gia đình',
      dataIndex: 'householdCode',
      key: 'householdCode',
      sorter: true,
      width: 140,
      render: (code) => code || '—',
    },
    {
      title: 'Ngày đăng ký',
      dataIndex: 'registeredFrom',
      key: 'registeredFrom',
      sorter: true,
      width: 130,
      render: (value) => formatDate(value),
    },
    {
      title: 'Ngày hủy',
      dataIndex: 'registeredTo',
      key: 'registeredTo',
      sorter: true,
      width: 130,
      render: (value) => formatDate(value),
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      width: 185,
      render: (status) => {
        const meta = VEHICLE_STATUS_META[status] || { color: 'default', label: status || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Thao tác',
      key: 'actions',
      width: 190,
      render: (_, record) => (
        <Space size="small" wrap>
          <Button size="small" onClick={() => onViewDetail(record)}>
            Chi tiết
          </Button>
          {record.status === 'ACTIVE' && (
            <Button size="small" danger onClick={() => onCancelVehicle(record)}>
              Hủy đăng ký
            </Button>
          )}
        </Space>
      ),
    },
  ];
}
