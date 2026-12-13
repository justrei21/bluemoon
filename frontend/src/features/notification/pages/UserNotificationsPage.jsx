import {
  Alert,
  Badge,
  Button,
  Card,
  Modal,
  Result,
  Segmented,
  Space,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import {
  listMyPortalNotifications,
  markMyPortalNotificationRead,
} from '../../../api/notificationApi.js';
import { formatDateTime } from '../../../utils/format.js';

const { Title, Paragraph, Text } = Typography;

const TYPE_META = {
  GENERAL: { color: 'blue', label: 'Thông báo chung' },
  BILLING_MONTHLY: { color: 'gold', label: 'Thu phí tháng' },
};

export default function UserNotificationsPage() {
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [totalItems, setTotalItems] = useState(0);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [loading, setLoading] = useState(false);
  const [markingId, setMarkingId] = useState(null);
  const [forbiddenMessage, setForbiddenMessage] = useState(null);
  const [errorMessage, setErrorMessage] = useState(null);
  const [selected, setSelected] = useState(null);

  const loadNotifications = useCallback(async (targetPage, targetSize, onlyUnread) => {
    setLoading(true);
    setForbiddenMessage(null);
    setErrorMessage(null);
    try {
      const data = await listMyPortalNotifications({
        page: targetPage,
        size: targetSize,
        unreadOnly: onlyUnread,
      });
      setItems(Array.isArray(data?.items) ? data.items : []);
      setTotalItems(data?.totalItems ?? 0);
    } catch (err) {
      if (err?.response?.status === 403) {
        setForbiddenMessage(
          'Tài khoản của bạn chưa được liên kết với hộ gia đình đang hoạt động nên chưa thể xem hộp thư thông báo.',
        );
      } else {
        setErrorMessage(err?.response?.data?.error?.message || 'Không thể tải danh sách thông báo.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadNotifications(page, size, unreadOnly);
  }, [loadNotifications, page, size, unreadOnly]);

  const handleMarkRead = async (record) => {
    if (!record || record.read) {
      return;
    }
    setMarkingId(record.id);
    try {
      const updated = await markMyPortalNotificationRead(record.id);
      message.success('Đã đánh dấu đã đọc');
      setSelected((prev) => (prev && prev.id === record.id ? updated : prev));
      await loadNotifications(page, size, unreadOnly);
    } catch (err) {
      message.error(err?.response?.data?.error?.message || 'Không thể đánh dấu đã đọc');
    } finally {
      setMarkingId(null);
    }
  };

  const handleFilterChange = (val) => {
    setPage(0);
    setUnreadOnly(val === 'UNREAD');
  };

  if (forbiddenMessage) {
    return (
      <Card>
        <Result status="403" title="Chưa liên kết căn hộ" subTitle={forbiddenMessage} />
      </Card>
    );
  }

  const columns = [
    {
      title: 'Tiêu đề',
      dataIndex: 'title',
      key: 'title',
      render: (value, row) => (
        <Space>
          {!row.read ? <Badge status="processing" /> : null}
          <Text strong={!row.read}>{value}</Text>
        </Space>
      ),
    },
    {
      title: 'Loại',
      dataIndex: 'type',
      key: 'type',
      render: (value) => {
        const meta = TYPE_META[value] || { color: 'default', label: value };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    {
      title: 'Trạng thái',
      dataIndex: 'read',
      key: 'read',
      render: (read) => (
        <Tag color={read ? 'default' : 'blue'}>{read ? 'Đã đọc' : 'Chưa đọc'}</Tag>
      ),
    },
    {
      title: 'Thời gian',
      dataIndex: 'createdAt',
      key: 'createdAt',
      render: formatDateTime,
    },
    {
      title: 'Thao tác',
      key: 'actions',
      render: (_, row) => (
        <Space>
          <Button size="small" onClick={() => setSelected(row)}>
            Xem
          </Button>
          {!row.read ? (
            <Button
              size="small"
              type="primary"
              ghost
              loading={markingId === row.id}
              onClick={() => handleMarkRead(row)}
            >
              Đánh dấu đã đọc
            </Button>
          ) : null}
        </Space>
      ),
    },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
        <Title level={4} style={{ margin: 0 }}>
          Thông báo của tôi
        </Title>
        <Segmented
          value={unreadOnly ? 'UNREAD' : 'ALL'}
          onChange={handleFilterChange}
          options={[
            { label: 'Tất cả', value: 'ALL' },
            { label: 'Chưa đọc', value: 'UNREAD' },
          ]}
        />
      </div>

      {errorMessage ? <Alert type="error" showIcon message={errorMessage} /> : null}

      <Card>
        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          size="small"
          locale={{ emptyText: 'Chưa có thông báo nào.' }}
          pagination={{
            current: page + 1,
            pageSize: size,
            total: totalItems,
            showSizeChanger: true,
            onChange: (nextPage, nextSize) => {
              setPage(nextPage - 1);
              setSize(nextSize);
            },
          }}
        />
      </Card>

      <Modal
        open={Boolean(selected)}
        title={selected?.title}
        onCancel={() => setSelected(null)}
        footer={[
          !selected?.read ? (
            <Button
              key="mark-read"
              type="primary"
              loading={markingId === selected?.id}
              onClick={() => handleMarkRead(selected)}
            >
              Đánh dấu đã đọc
            </Button>
          ) : null,
          <Button key="close" onClick={() => setSelected(null)}>
            Đóng
          </Button>,
        ]}
      >
        {selected ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            <Space>
              <Tag color={(TYPE_META[selected.type] || {}).color}>
                {(TYPE_META[selected.type] || {}).label || selected.type}
              </Tag>
              <Text type="secondary">Gửi lúc: {formatDateTime(selected.createdAt)}</Text>
            </Space>
            <Paragraph style={{ whiteSpace: 'pre-wrap', marginBottom: 0 }}>
              {selected.content}
            </Paragraph>
          </div>
        ) : null}
      </Modal>
    </div>
  );
}
