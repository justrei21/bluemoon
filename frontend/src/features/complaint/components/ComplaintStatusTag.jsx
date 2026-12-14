import { Tag } from 'antd';
import { COMPLAINT_STATUS_META } from '../complaintMeta.js';

export default function ComplaintStatusTag({ status }) {
  const meta = COMPLAINT_STATUS_META[status] ?? { color: 'default', label: status ?? '—' };
  return <Tag color={meta.color}>{meta.label}</Tag>;
}
