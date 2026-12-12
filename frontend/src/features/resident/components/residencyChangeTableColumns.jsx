import { Tag, Typography } from 'antd';
import { formatDate, formatDateTime } from '../../../utils/format.js';
import { RESIDENCY_CHANGE_TYPE_META } from '../utils/residentError.js';

export function buildResidencyChangeColumns() {
  return [
    {
      title: 'Ngày hiệu lực',
      dataIndex: 'effectiveDate',
      key: 'effectiveDate',
      sorter: true,
      width: 130,
      render: (value) => formatDate(value),
    },
    {
      title: 'Loại biến đổi',
      dataIndex: 'type',
      key: 'type',
      sorter: true,
      width: 185,
      render: (value) => {
        const meta = RESIDENCY_CHANGE_TYPE_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Nhân khẩu',
      dataIndex: 'residentName',
      key: 'residentName',
      sorter: true,
      width: 180,
      render: (value) => <Typography.Text strong>{value || '—'}</Typography.Text>,
    },
    {
      title: 'Từ hộ',
      dataIndex: 'fromHouseholdCode',
      key: 'fromHouseholdCode',
      width: 125,
      render: (value) => value || '—',
    },
    {
      title: 'Đến hộ',
      dataIndex: 'toHouseholdCode',
      key: 'toHouseholdCode',
      width: 125,
      render: (value) => value || '—',
    },
    {
      title: 'Lý do / Ghi chú',
      dataIndex: 'reason',
      key: 'reason',
      width: 240,
      render: (value) => value || '—',
    },
    {
      title: 'Người ghi nhận',
      dataIndex: 'recordedByUsername',
      key: 'recordedByUsername',
      width: 140,
      render: (value) => value || '—',
    },
    {
      title: 'Thời điểm ghi',
      dataIndex: 'createdAt',
      key: 'createdAt',
      sorter: true,
      width: 165,
      render: (value) => formatDateTime(value),
    },
  ];
}
