import { useEffect, useState } from 'react';
import { Alert, Button, Descriptions, Modal, Space, Spin, Tag } from 'antd';
import { getResidentById } from '../../../api/residentApi.js';
import { formatDate, formatDateTime } from '../../../utils/format.js';
import {
  GENDER_META,
  parseResidentError,
  RESIDENCE_TYPE_META,
  RESIDENT_STATUS_META,
} from '../utils/residentError.js';

export default function ResidentDetailModal({
  open,
  residentId,
  onClose,
  onViewHistory,
  onRecordChange,
}) {
  const [loading, setLoading] = useState(false);
  const [resident, setResident] = useState(null);
  const [errorMessage, setErrorMessage] = useState(null);

  useEffect(() => {
    if (!open || !residentId) {
      setResident(null);
      setErrorMessage(null);
      setLoading(false);
      return;
    }

    let cancelled = false;
    setLoading(true);
    setErrorMessage(null);

    getResidentById(residentId)
      .then((data) => {
        if (!cancelled) {
          setResident(data);
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setErrorMessage(parseResidentError(error).message);
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [open, residentId]);

  const genderMeta = resident ? GENDER_META[resident.gender] : null;
  const residenceTypeMeta = resident ? RESIDENCE_TYPE_META[resident.residenceType] : null;
  const statusMeta = resident ? RESIDENT_STATUS_META[resident.status] : null;

  return (
    <Modal
      title="Chi tiết nhân khẩu"
      open={open}
      onCancel={onClose}
      width={720}
      footer={
        <Space>
          {resident ? (
            <>
              <Button onClick={() => onViewHistory?.(resident)}>Xem lịch sử biến đổi</Button>
              <Button type="primary" ghost onClick={() => onRecordChange?.(resident)}>
                Ghi nhận biến đổi
              </Button>
            </>
          ) : null}
          <Button type="primary" onClick={onClose}>
            Đóng
          </Button>
        </Space>
      }
    >
      {loading ? (
        <Spin tip="Đang tải thông tin nhân khẩu...">
          <div style={{ minHeight: 140 }} />
        </Spin>
      ) : errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} />
      ) : resident ? (
        <Descriptions bordered column={2} size="small">
          <Descriptions.Item label="ID nhân khẩu">{resident.id}</Descriptions.Item>
          <Descriptions.Item label="Trạng thái">
            <Tag color={statusMeta?.color || 'default'}>{statusMeta?.label || resident.status}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Họ và tên" span={2}>
            {resident.fullName}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày sinh">{formatDate(resident.dateOfBirth)}</Descriptions.Item>
          <Descriptions.Item label="Giới tính">
            <Tag color={genderMeta?.color || 'default'}>{genderMeta?.label || resident.gender}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="CCCD/CMND">{resident.identityNumber || '—'}</Descriptions.Item>
          <Descriptions.Item label="Số điện thoại">{resident.phone || '—'}</Descriptions.Item>
          <Descriptions.Item label="Hộ gia đình">{resident.householdCode || '—'}</Descriptions.Item>
          <Descriptions.Item label="Căn hộ">
            {resident.apartmentCode ? <Tag color="blue">{resident.apartmentCode}</Tag> : '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Quan hệ với chủ hộ">
            {resident.relationshipToHead || '—'}
          </Descriptions.Item>
          <Descriptions.Item label="Loại cư trú">
            <Tag color={residenceTypeMeta?.color || 'default'}>
              {residenceTypeMeta?.label || resident.residenceType}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Ngày tạo">{formatDateTime(resident.createdAt)}</Descriptions.Item>
          <Descriptions.Item label="Cập nhật gần nhất">
            {formatDateTime(resident.updatedAt)}
          </Descriptions.Item>
        </Descriptions>
      ) : null}
    </Modal>
  );
}
