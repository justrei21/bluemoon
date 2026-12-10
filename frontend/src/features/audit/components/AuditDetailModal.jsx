import { Button, Descriptions, Modal, Tag, Typography } from 'antd';
import { formatDateTime } from '../../../utils/format.js';

const { Text } = Typography;

function formatDetailContent(detail) {
  if (detail === null || detail === undefined) {
    return null;
  }
  if (typeof detail === 'string') {
    return detail.trim() ? detail : null;
  }
  try {
    return JSON.stringify(detail, null, 2);
  } catch {
    return String(detail);
  }
}

export default function AuditDetailModal({ record, onClose }) {
  const open = Boolean(record);
  const formattedDetail = record ? formatDetailContent(record.detail) : null;

  const actorDisplay =
    record && record.actorUserId != null ? (
      <>
        {record.actorUsername || '—'}{' '}
        <Text type="secondary">(#{record.actorUserId})</Text>
      </>
    ) : (
      <Tag>Hệ thống</Tag>
    );

  const entityDisplay =
    record && record.entityId != null
      ? `${record.entityType || '—'} #${record.entityId}`
      : record?.entityType || '—';

  return (
    <Modal
      title="Chi tiết nhật ký thao tác"
      open={open}
      onCancel={onClose}
      footer={
        <Button type="primary" onClick={onClose}>
          Đóng
        </Button>
      }
      width={640}
    >
      {record ? (
        <Descriptions bordered column={1} size="small">
          <Descriptions.Item label="ID bản ghi">#{record.id}</Descriptions.Item>
          <Descriptions.Item label="Thời gian">
            {formatDateTime(record.createdAt)}
          </Descriptions.Item>
          <Descriptions.Item label="Người thực hiện">{actorDisplay}</Descriptions.Item>
          <Descriptions.Item label="Hành động">
            <Tag color="blue">{record.action}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Đối tượng">{entityDisplay}</Descriptions.Item>
          <Descriptions.Item label="Chi tiết (JSON)">
            {formattedDetail ? (
              <pre
                style={{
                  margin: 0,
                  padding: 12,
                  background: '#fafafa',
                  border: '1px solid #f0f0f0',
                  borderRadius: 6,
                  maxHeight: 320,
                  overflow: 'auto',
                  whiteSpace: 'pre-wrap',
                  wordBreak: 'break-word',
                  fontSize: 12,
                }}
              >
                {formattedDetail}
              </pre>
            ) : (
              <Text type="secondary">Không có chi tiết bổ sung.</Text>
            )}
          </Descriptions.Item>
        </Descriptions>
      ) : null}
    </Modal>
  );
}
