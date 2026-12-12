import { Button, Popconfirm, Space, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';
import { TEMPORARY_STAY_STATUS_META } from '../utils/temporaryStayError.js';

export function buildTemporaryResidenceColumns({
  onEnd,
  onCancel,
  onConvertPermanent,
  actioningId,
}) {
  return [
    {
      title: 'Nhân khẩu',
      dataIndex: 'residentName',
      key: 'residentName',
      sorter: true,
      width: 175,
      render: (value) => <Typography.Text strong>{value || '—'}</Typography.Text>,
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
      title: 'Từ ngày',
      dataIndex: 'fromDate',
      key: 'fromDate',
      sorter: true,
      width: 115,
      render: (value) => formatDate(value),
    },
    {
      title: 'Đến ngày',
      dataIndex: 'toDate',
      key: 'toDate',
      sorter: true,
      width: 115,
      render: (value) => formatDate(value),
    },
    {
      title: 'Địa chỉ thường trú',
      dataIndex: 'permanentAddress',
      key: 'permanentAddress',
      width: 210,
      render: (value) => value || '—',
    },
    {
      title: 'Lý do',
      dataIndex: 'reason',
      key: 'reason',
      width: 185,
      render: (value) => value || '—',
    },
    {
      title: 'Trạng thái',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      width: 165,
      render: (value) => {
        const meta = TEMPORARY_STAY_STATUS_META[value] || { color: 'default', label: value || '—' };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Thao tác',
      key: 'actions',
      fixed: 'right',
      width: 255,
      render: (_, record) => {
        if (record.status !== 'ACTIVE') {
          return <Typography.Text type="secondary">—</Typography.Text>;
        }
        const isBusy = actioningId === record.id;
        return (
          <Space size={4} wrap>
            <Button size="small" type="primary" ghost onClick={() => onConvertPermanent(record)}>
              Chuyển thường trú
            </Button>
            <Popconfirm
              title="Kết thúc đợt tạm trú?"
              description="Nếu đây là đợt tạm trú ACTIVE cuối cùng, nhân khẩu tạm trú sẽ chuyển trạng thái INACTIVE (không xóa hồ sơ)."
              okText="Xác nhận kết thúc"
              cancelText="Hủy"
              onConfirm={() => onEnd(record)}
            >
              <Button size="small" loading={isBusy}>
                Kết thúc
              </Button>
            </Popconfirm>
            <Popconfirm
              title="Hủy đăng ký tạm trú?"
              description="Nếu đây là đợt tạm trú ACTIVE cuối cùng, nhân khẩu tạm trú sẽ chuyển trạng thái INACTIVE."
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
