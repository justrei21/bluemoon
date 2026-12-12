import { Button, Popconfirm, Space, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';
import { TEMPORARY_STAY_STATUS_META } from '../utils/temporaryStayError.js';

export function buildTemporaryAbsenceColumns({ onEnd, onCancel, actioningId }) {
  return [
    {
      title: 'Nhân khẩu',
      dataIndex: 'residentName',
      key: 'residentName',
      sorter: true,
      width: 185,
      render: (value) => <Typography.Text strong>{value || '—'}</Typography.Text>,
    },
    {
      title: 'Căn hộ',
      dataIndex: 'apartmentCode',
      key: 'apartmentCode',
      sorter: true,
      width: 110,
      render: (value) => (value ? <Tag color="blue">{value}</Tag> : '—'),
    },
    {
      title: 'Từ ngày',
      dataIndex: 'fromDate',
      key: 'fromDate',
      sorter: true,
      width: 120,
      render: (value) => formatDate(value),
    },
    {
      title: 'Đến ngày',
      dataIndex: 'toDate',
      key: 'toDate',
      sorter: true,
      width: 120,
      render: (value) => formatDate(value),
    },
    {
      title: 'Nơi đến',
      dataIndex: 'destination',
      key: 'destination',
      width: 220,
      render: (value) => value || '—',
    },
    {
      title: 'Lý do',
      dataIndex: 'reason',
      key: 'reason',
      width: 210,
      render: (value) => value || '—',
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      width: 170,
      render: (value) => {
        const meta = TEMPORARY_STAY_STATUS_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Thao tác',
      key: 'actions',
      fixed: 'right',
      width: 165,
      render: (_, record) => {
        if (record.status !== 'ACTIVE') {
          return <Typography.Text type="secondary">—</Typography.Text>;
        }
        const isBusy = actioningId === record.id;
        return (
          <Space size={4} wrap>
            <Popconfirm
              title="Kết thúc đợt tạm vắng?"
              description="Đợt tạm vắng sẽ chuyển sang trạng thái ENDED (không đổi trạng thái nhân khẩu)."
              okText="Xác nhận kết thúc"
              cancelText="Hủy"
              onConfirm={() => onEnd(record)}
            >
              <Button size="small" loading={isBusy}>
                Kết thúc
              </Button>
            </Popconfirm>
            <Popconfirm
              title="Hủy đăng ký tạm vắng?"
              description="Đợt tạm vắng sẽ chuyển sang trạng thái CANCELLED."
              okText="Xác nhận hủy"
              cancelText="Đóng"
              okButtonProps={{ danger: true }}
              onConfirm={() => onCancel(record)}
            >
              <Button size="small" danger loading={isBusy}>
                Hủy
              </Button>
            </Popconfirm>
          </Space>
        );
      },
    },
  ];
}
