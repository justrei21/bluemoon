import { useCallback, useEffect, useState } from 'react';
import { PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Modal, Result, Select, Space, Table, Typography, message } from 'antd';
import { createMyComplaint, getMyComplaint, listMyComplaints } from '../../../api/complaintApi.js';
import { formatDateTime } from '../../../utils/format.js';
import ComplaintDetail from '../components/ComplaintDetail.jsx';
import ComplaintStatusTag from '../components/ComplaintStatusTag.jsx';
import CreateComplaintModal from '../components/CreateComplaintModal.jsx';
import { COMPLAINT_CATEGORY_META, STATUS_OPTIONS, complaintErrorMessage } from '../complaintMeta.js';

const { Title, Text } = Typography;
const PAGE_SIZE = 10;
const FORBIDDEN_MESSAGE =
  'Tài khoản của bạn chưa được liên kết với hộ gia đình đang hoạt động nên chưa thể gửi hoặc xem phản ánh.';

export default function UserComplaintsPage() {
  const [data, setData] = useState({ items: [], page: 0, totalItems: 0 });
  const [status, setStatus] = useState(undefined);
  const [loading, setLoading] = useState(false);
  const [forbidden, setForbidden] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [detail, setDetail] = useState(null);

  const load = useCallback(async (page, filterStatus) => {
    setLoading(true);
    setErrorMessage(null);
    try {
      const result = await listMyComplaints({ page, size: PAGE_SIZE, status: filterStatus });
      setData({ items: result.items ?? [], page: result.page ?? page, totalItems: result.totalItems ?? 0 });
    } catch (error) {
      if (error?.response?.status === 403) {
        setForbidden(true);
      } else {
        setErrorMessage(complaintErrorMessage(error, 'Không thể tải danh sách phản ánh.'));
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(0, status);
  }, [load, status]);

  const handleCreate = async (values) => {
    setSubmitting(true);
    try {
      await createMyComplaint(values);
      message.success('Đã gửi phản ánh tới Ban quản trị');
      setCreateOpen(false);
      if (status && status !== 'OPEN') {
        setStatus(undefined);
      } else {
        load(0, status);
      }
    } catch (error) {
      if (error?.response?.status === 403) {
        setCreateOpen(false);
        setForbidden(true);
      } else {
        message.error(complaintErrorMessage(error, 'Không thể gửi phản ánh.'));
      }
    } finally {
      setSubmitting(false);
    }
  };

  const openDetail = async (id) => {
    try {
      setDetail(await getMyComplaint(id));
    } catch (error) {
      message.error(complaintErrorMessage(error, 'Không thể tải chi tiết phản ánh.'));
    }
  };

  if (forbidden) {
    return (
      <Card>
        <Result status="403" title="Chưa liên kết căn hộ" subTitle={FORBIDDEN_MESSAGE} />
      </Card>
    );
  }

  const columns = [
    { title: 'Tiêu đề', dataIndex: 'title', ellipsis: true },
    { title: 'Phân loại', dataIndex: 'category', render: (v) => COMPLAINT_CATEGORY_META[v] ?? v },
    { title: 'Trạng thái', dataIndex: 'status', render: (v) => <ComplaintStatusTag status={v} /> },
    {
      title: 'Phản hồi BQT',
      dataIndex: 'adminResponse',
      ellipsis: true,
      render: (v) => v || <Text type="secondary">Chưa có</Text>,
    },
    { title: 'Ngày gửi', dataIndex: 'createdAt', render: formatDateTime },
    {
      title: '',
      key: 'actions',
      render: (_, row) => (
        <Button size="small" onClick={() => openDetail(row.id)}>
          Xem
        </Button>
      ),
    },
  ];

  return (
    <div>
      <Space style={{ width: '100%', justifyContent: 'space-between', marginBottom: 16 }} wrap>
        <div>
          <Title level={3} style={{ margin: 0 }}>
            Phản ánh của tôi
          </Title>
          <Text type="secondary">Gửi ý kiến, sự cố tới Ban quản trị và theo dõi phản hồi.</Text>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
          Gửi phản ánh
        </Button>
      </Space>
      {errorMessage ? <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} /> : null}
      <Card>
        <Space style={{ marginBottom: 12 }}>
          <Text>Trạng thái:</Text>
          <Select
            allowClear
            placeholder="Tất cả"
            style={{ width: 200 }}
            options={STATUS_OPTIONS}
            value={status}
            onChange={setStatus}
          />
        </Space>
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          columns={columns}
          dataSource={data.items}
          pagination={{
            current: data.page + 1,
            pageSize: PAGE_SIZE,
            total: data.totalItems,
            showSizeChanger: false,
            onChange: (page) => load(page - 1, status),
          }}
        />
      </Card>
      <CreateComplaintModal
        open={createOpen}
        submitting={submitting}
        onCancel={() => setCreateOpen(false)}
        onSubmit={handleCreate}
      />
      <Modal
        title="Chi tiết phản ánh"
        open={Boolean(detail)}
        onCancel={() => setDetail(null)}
        footer={<Button onClick={() => setDetail(null)}>Đóng</Button>}
        width={680}
      >
        <ComplaintDetail complaint={detail} />
      </Modal>
    </div>
  );
}
