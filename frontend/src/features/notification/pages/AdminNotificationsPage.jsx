import { BellOutlined, NotificationOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Modal, Select, Space, Table, Tag, Typography } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { listAdminNotifications } from '../../../api/notificationApi.js';
import { formatDateTime } from '../../../utils/format.js';
import {
  CreateGeneralNotificationModal,
  SendBillingMonthlyModal,
} from '../components/NotificationModals.jsx';

const { Title, Paragraph } = Typography;

const TYPE_META = {
  GENERAL: { color: 'blue', label: 'Thông báo chung' },
  BILLING_MONTHLY: { color: 'gold', label: 'Thu phí tháng' },
};

export default function AdminNotificationsPage() {
  const [items, setItems] = useState([]);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [totalItems, setTotalItems] = useState(0);
  const [typeFilter, setTypeFilter] = useState(undefined);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [generalOpen, setGeneralOpen] = useState(false);
  const [billingOpen, setBillingOpen] = useState(false);
  const [detail, setDetail] = useState(null);

  const loadNotifications = useCallback(async (targetPage, targetSize, type) => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const data = await listAdminNotifications({ page: targetPage, size: targetSize, type });
      setItems(Array.isArray(data?.items) ? data.items : []);
      setTotalItems(data?.totalItems ?? 0);
    } catch (err) {
      setErrorMessage(err?.response?.data?.error?.message || 'Không thể tải danh sách thông báo.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadNotifications(page, size, typeFilter);
  }, [loadNotifications, page, size, typeFilter]);

  const handleCreated = () => {
    setGeneralOpen(false);
    setBillingOpen(false);
    setPage(0);
    loadNotifications(0, size, typeFilter);
  };

  const columns = [
    { title: 'Tiêu đề', dataIndex: 'title', key: 'title' },
    {
      title: 'Loại',
      dataIndex: 'type',
      key: 'type',
      render: (value) => {
        const meta = TYPE_META[value] || { color: 'default', label: value };
        return <Tag color={meta.color}>{meta.label}</Tag>;
      },
    },
    { title: 'Người nhận', dataIndex: 'recipientCount', key: 'recipientCount' },
    { title: 'Đã đọc', dataIndex: 'readCount', key: 'readCount' },
    { title: 'Ngày gửi', dataIndex: 'createdAt', key: 'createdAt', render: formatDateTime },
    {
      title: 'Thao tác',
      key: 'actions',
      render: (_, row) => (
        <Button size="small" onClick={() => setDetail(row)}>
          Xem nội dung
        </Button>
      ),
    },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 12 }}>
        <Title level={4} style={{ margin: 0 }}>
          Quản lý Thông báo
        </Title>
        <Space wrap>
          <Select
            allowClear
            placeholder="Lọc theo loại"
            style={{ width: 180 }}
            value={typeFilter}
            onChange={(val) => {
              setPage(0);
              setTypeFilter(val);
            }}
            options={[
              { value: 'GENERAL', label: 'Thông báo chung' },
              { value: 'BILLING_MONTHLY', label: 'Thu phí tháng' },
            ]}
          />
          <Button type="primary" icon={<NotificationOutlined />} onClick={() => setGeneralOpen(true)}>
            Gửi thông báo chung
          </Button>
          <Button icon={<BellOutlined />} onClick={() => setBillingOpen(true)}>
            Gửi thông báo thu phí tháng
          </Button>
        </Space>
      </div>

      {errorMessage ? <Alert type="error" showIcon message={errorMessage} /> : null}

      <Card>
        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          size="small"
          locale={{ emptyText: 'Chưa có thông báo nào được gửi.' }}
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

      <CreateGeneralNotificationModal
        open={generalOpen}
        onClose={() => setGeneralOpen(false)}
        onSuccess={handleCreated}
      />
      <SendBillingMonthlyModal
        open={billingOpen}
        onClose={() => setBillingOpen(false)}
        onSuccess={handleCreated}
      />

      <Modal
        open={Boolean(detail)}
        title={detail?.title}
        onCancel={() => setDetail(null)}
        footer={[
          <Button key="close" onClick={() => setDetail(null)}>
            Đóng
          </Button>,
        ]}
      >
        {detail ? (
          <Paragraph style={{ whiteSpace: 'pre-wrap', marginBottom: 0 }}>
            {detail.content}
          </Paragraph>
        ) : null}
      </Modal>
    </div>
  );
}
