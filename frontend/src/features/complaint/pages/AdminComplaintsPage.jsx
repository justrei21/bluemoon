import { useCallback, useEffect, useState } from 'react';
import { ReloadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Input, Segmented, Space, Table, Typography, message } from 'antd';
import { getAdminComplaint, listAdminComplaints, updateAdminComplaint } from '../../../api/complaintApi.js';
import { formatDateTime } from '../../../utils/format.js';
import ComplaintStatusTag from '../components/ComplaintStatusTag.jsx';
import UpdateComplaintModal from '../components/UpdateComplaintModal.jsx';
import { COMPLAINT_CATEGORY_META, STATUS_OPTIONS, complaintErrorMessage } from '../complaintMeta.js';

const { Title, Text } = Typography;
const PAGE_SIZE = 20;
const FILTER_OPTIONS = [{ value: 'ALL', label: 'Tất cả' }, ...STATUS_OPTIONS];

export default function AdminComplaintsPage() {
  const [filter, setFilter] = useState('OPEN');
  const [keyword, setKeyword] = useState('');
  const [data, setData] = useState({ items: [], page: 0, totalItems: 0 });
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [editing, setEditing] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const load = useCallback(
    async (page = 0) => {
      setLoading(true);
      setErrorMessage(null);
      try {
        const result = await listAdminComplaints({
          page,
          size: PAGE_SIZE,
          status: filter === 'ALL' ? undefined : filter,
          keyword,
        });
        setData({ items: result.items ?? [], page: result.page ?? page, totalItems: result.totalItems ?? 0 });
      } catch (error) {
        setErrorMessage(complaintErrorMessage(error, 'Không thể tải danh sách phản ánh.'));
      } finally {
        setLoading(false);
      }
    },
    [filter, keyword],
  );

  useEffect(() => {
    load(0);
  }, [load]);

  const openEditor = async (id) => {
    try {
      setEditing(await getAdminComplaint(id));
    } catch (error) {
      message.error(complaintErrorMessage(error, 'Không thể tải chi tiết phản ánh.'));
    }
  };

  const handleSubmit = async (payload) => {
    setSubmitting(true);
    try {
      await updateAdminComplaint(editing.id, payload);
      message.success('Đã cập nhật phản ánh');
      setEditing(null);
      load(data.page);
    } catch (error) {
      message.error(complaintErrorMessage(error, 'Không thể cập nhật phản ánh.'));
    } finally {
      setSubmitting(false);
    }
  };

  const columns = [
    { title: 'Ngày gửi', dataIndex: 'createdAt', render: formatDateTime, width: 150 },
    { title: 'Căn hộ', dataIndex: 'apartmentCode', width: 110, render: (v) => v || '—' },
    { title: 'Tiêu đề', dataIndex: 'title', ellipsis: true },
    { title: 'Phân loại', dataIndex: 'category', width: 130, render: (v) => COMPLAINT_CATEGORY_META[v] ?? v },
    { title: 'Trạng thái', dataIndex: 'status', width: 130, render: (v) => <ComplaintStatusTag status={v} /> },
    { title: 'Cập nhật', dataIndex: 'handledAt', width: 150, render: formatDateTime },
    {
      title: 'Thao tác',
      key: 'actions',
      width: 110,
      render: (_, row) => (
        <Button size="small" type={row.status === 'CLOSED' ? 'default' : 'primary'} onClick={() => openEditor(row.id)}>
          {row.status === 'CLOSED' ? 'Xem' : 'Xử lý'}
        </Button>
      ),
    },
  ];

  return (
    <div>
      <Title level={3} style={{ marginTop: 0 }}>
        Phản ánh của cư dân
      </Title>
      <Text type="secondary">Tiếp nhận, cập nhật trạng thái và phản hồi phản ánh. Mọi cập nhật được ghi nhật ký.</Text>
      <Card style={{ marginTop: 16 }}>
        <Space wrap style={{ marginBottom: 16 }}>
          <Segmented options={FILTER_OPTIONS} value={filter} onChange={setFilter} />
          <Input.Search
            allowClear
            placeholder="Tìm theo tiêu đề / nội dung"
            style={{ width: 280 }}
            maxLength={100}
            onSearch={(value) => setKeyword(value.trim())}
          />
          <Button icon={<ReloadOutlined />} onClick={() => load(data.page)}>
            Tải lại
          </Button>
        </Space>
        {errorMessage ? <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} /> : null}
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          columns={columns}
          dataSource={data.items}
          scroll={{ x: 900 }}
          pagination={{
            current: data.page + 1,
            pageSize: PAGE_SIZE,
            total: data.totalItems,
            showSizeChanger: false,
            onChange: (page) => load(page - 1),
          }}
        />
      </Card>
      <UpdateComplaintModal
        complaint={editing}
        submitting={submitting}
        onCancel={() => setEditing(null)}
        onSubmit={handleSubmit}
      />
    </div>
  );
}
