import { Descriptions, Typography } from 'antd';
import { formatDateTime } from '../../../utils/format.js';
import { COMPLAINT_CATEGORY_META } from '../complaintMeta.js';
import ComplaintStatusTag from './ComplaintStatusTag.jsx';

const { Paragraph, Text } = Typography;

/** Chi tiết phản ánh dùng chung cho cư dân và Ban quản trị. */
export default function ComplaintDetail({ complaint, showApartment = false }) {
  if (!complaint) {
    return null;
  }
  return (
    <Descriptions column={1} size="small" bordered>
      <Descriptions.Item label="Tiêu đề">{complaint.title}</Descriptions.Item>
      {showApartment ? (
        <Descriptions.Item label="Căn hộ">{complaint.apartmentCode || '—'}</Descriptions.Item>
      ) : null}
      <Descriptions.Item label="Phân loại">
        {COMPLAINT_CATEGORY_META[complaint.category] ?? complaint.category}
      </Descriptions.Item>
      <Descriptions.Item label="Trạng thái">
        <ComplaintStatusTag status={complaint.status} />
      </Descriptions.Item>
      <Descriptions.Item label="Ngày gửi">{formatDateTime(complaint.createdAt)}</Descriptions.Item>
      <Descriptions.Item label="Nội dung">
        <Paragraph style={{ whiteSpace: 'pre-wrap', marginBottom: 0 }}>{complaint.content}</Paragraph>
      </Descriptions.Item>
      <Descriptions.Item label="Phản hồi của BQT">
        {complaint.adminResponse ? (
          <Paragraph style={{ whiteSpace: 'pre-wrap', marginBottom: 0 }} data-testid="complaint-admin-response">
            {complaint.adminResponse}
          </Paragraph>
        ) : (
          <Text type="secondary">Chưa có phản hồi</Text>
        )}
      </Descriptions.Item>
      <Descriptions.Item label="Cập nhật xử lý">{formatDateTime(complaint.handledAt)}</Descriptions.Item>
    </Descriptions>
  );
}
