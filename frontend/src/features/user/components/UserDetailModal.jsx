import { Alert, Button, Descriptions, Modal, Space, Spin, Tag, Typography } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getUserById } from '../../../api/userApi.js';
import { formatDateTime } from '../../../utils/format.js';
import {
  USER_ROLE_META,
  USER_STATUS_META,
  parseAdminUserError,
} from '../utils/adminUserError.js';

const { Text } = Typography;

function renderResidencySummary(detail) {
  const hasAny =
    detail.residentId != null ||
    Boolean(detail.residentName) ||
    detail.householdId != null ||
    Boolean(detail.apartmentCode);

  if (!hasAny) {
    return <Text type="secondary">Chưa liên kết căn hộ / nhân khẩu</Text>;
  }

  return (
    <Space wrap>
      {detail.residentName ? (
        <Tag color="cyan">
          {detail.residentName}
          {detail.residentId != null ? ` (#${detail.residentId})` : ''}
        </Tag>
      ) : detail.residentId != null ? (
        <Tag color="cyan">Nhân khẩu #{detail.residentId}</Tag>
      ) : null}
      {detail.apartmentCode ? <Tag color="geekblue">Căn hộ: {detail.apartmentCode}</Tag> : null}
      {detail.householdId != null ? <Tag>Hộ #{detail.householdId}</Tag> : null}
    </Space>
  );
}

export default function UserDetailModal({ userId, onClose }) {
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const open = userId !== null && userId !== undefined;

  const fetchDetail = useCallback(async () => {
    if (userId === null || userId === undefined) {
      return;
    }
    setLoading(true);
    setErrorMessage(null);
    try {
      const data = await getUserById(userId);
      setDetail(data);
    } catch (error) {
      const parsed = parseAdminUserError(error);
      setErrorMessage(parsed.message);
    } finally {
      setLoading(false);
    }
  }, [userId]);

  useEffect(() => {
    if (open) {
      fetchDetail();
    } else {
      setDetail(null);
      setErrorMessage(null);
    }
  }, [fetchDetail, open]);

  const roleMeta = detail ? USER_ROLE_META[detail.role] : null;
  const statusMeta = detail ? USER_STATUS_META[detail.status] : null;

  return (
    <Modal
      title="Chi tiết tài khoản"
      open={open}
      onCancel={onClose}
      footer={
        <Button type="primary" onClick={onClose}>
          Đóng
        </Button>
      }
      width={620}
    >
      {loading ? (
        <Spin tip="Đang tải chi tiết tài khoản...">
          <div style={{ minHeight: 140 }} />
        </Spin>
      ) : errorMessage ? (
        <Alert
          type="error"
          showIcon
          message={errorMessage}
          action={
            <Button size="small" onClick={fetchDetail}>
              Thử lại
            </Button>
          }
        />
      ) : detail ? (
        <Descriptions bordered column={1} size="small">
          <Descriptions.Item label="ID tài khoản">#{detail.id}</Descriptions.Item>
          <Descriptions.Item label="Tên đăng nhập">{detail.username}</Descriptions.Item>
          <Descriptions.Item label="Họ và tên">{detail.fullName}</Descriptions.Item>
          <Descriptions.Item label="Email">{detail.email}</Descriptions.Item>
          <Descriptions.Item label="Số điện thoại">{detail.phone}</Descriptions.Item>
          <Descriptions.Item label="Vai trò">
            <Tag color={roleMeta?.color || 'default'}>{roleMeta?.label || detail.role}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Trạng thái">
            <Tag color={statusMeta?.color || 'default'}>
              {statusMeta?.label || detail.status}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Phiên bản Token (tokenVersion)">
            {detail.tokenVersion}
          </Descriptions.Item>
          <Descriptions.Item label="Liên kết cư trú">
            {renderResidencySummary(detail)}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày tạo">
            {formatDateTime(detail.createdAt)}
          </Descriptions.Item>
          <Descriptions.Item label="Cập nhật gần nhất">
            {formatDateTime(detail.updatedAt)}
          </Descriptions.Item>
        </Descriptions>
      ) : null}
    </Modal>
  );
}
