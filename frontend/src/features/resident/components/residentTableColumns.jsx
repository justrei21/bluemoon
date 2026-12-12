import { Button, Popconfirm, Space, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';
import {
  GENDER_META,
  RESIDENCE_TYPE_META,
  RESIDENT_STATUS_META,
} from '../utils/residentError.js';

export function buildResidentColumns({
  onViewDetail,
  onEdit,
  onRecordChange,
  onDelete,
  deletingId,
}) {
  return [
    {
      title: 'Họ và tên',
      dataIndex: 'fullName',
      key: 'fullName',
      sorter: true,
      width: 180,
      render: (value) => <Typography.Text strong>{value || '—'}</Typography.Text>,
    },
    {
      title: 'Ngày sinh',
      dataIndex: 'dateOfBirth',
      key: 'dateOfBirth',
      sorter: true,
      width: 120,
      render: (value) => formatDate(value),
    },
    {
      title: 'Giới tính',
      dataIndex: 'gender',
      key: 'gender',
      sorter: true,
      width: 95,
      render: (value) => {
        const meta = GENDER_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'CCCD/CMND',
      dataIndex: 'identityNumber',
      key: 'identityNumber',
      sorter: true,
      width: 140,
      render: (value) => value || '—',
    },
    {
      title: 'Hộ gia đình',
      dataIndex: 'householdCode',
      key: 'householdCode',
      sorter: true,
      width: 125,
      render: (value) => value || '—',
    },
    {
      title: 'Căn hộ',
      dataIndex: 'apartmentCode',
      key: 'apartmentCode',
      sorter: true,
      width: 100,
      render: (value) => (value ? <Tag color="blue">{value}</Tag> : '—'),
    },
    {
      title: 'Quan hệ chủ hộ',
      dataIndex: 'relationshipToHead',
      key: 'relationshipToHead',
      width: 130,
      render: (value) => value || '—',
    },
    {
      title: 'Loại cư trú',
      dataIndex: 'residenceType',
      key: 'residenceType',
      sorter: true,
      width: 120,
      render: (value) => {
        const meta = RESIDENCE_TYPE_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      width: 175,
      render: (value) => {
        const meta = RESIDENT_STATUS_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Thao tác',
      key: 'actions',
      fixed: 'right',
      width: 245,
      render: (_, record) => (
        <Space size={4} wrap>
          <Button size="small" onClick={() => onViewDetail(record)}>
            Chi tiết
          </Button>
          <Button size="small" onClick={() => onEdit(record)}>
            Sửa
          </Button>
          <Button size="small" type="primary" ghost onClick={() => onRecordChange(record)}>
            Biến đổi
          </Button>
          <Popconfirm
            title="Xác nhận xóa mềm nhân khẩu?"
            description={`Nhân khẩu "${record.fullName}" sẽ được ẩn khỏi danh sách hoạt động.`}
            okText="Xác nhận xóa"
            cancelText="Hủy"
            okButtonProps={{ danger: true }}
            onConfirm={() => onDelete(record)}
          >
            <Button size="small" danger loading={deletingId === record.id}>
              Xóa
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];
}
