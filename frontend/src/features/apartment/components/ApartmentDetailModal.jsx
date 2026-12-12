import { Alert, Button, Descriptions, Modal, Spin, Tag, Typography } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getApartmentById } from '../../../api/apartmentApi.js';
import { formatDateTime } from '../../../utils/format.js';
import {
  APARTMENT_STATUS_META,
  APARTMENT_TYPE_META,
  formatAreaM2,
  parseApartmentError,
} from '../utils/apartmentError.js';

const { Text } = Typography;

export default function ApartmentDetailModal({ apartmentId, onClose }) {
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const open = apartmentId !== null && apartmentId !== undefined;

  const fetchDetail = useCallback(async () => {
    if (apartmentId === null || apartmentId === undefined) {
      return;
    }
    setLoading(true);
    setErrorMessage(null);
    try {
      const data = await getApartmentById(apartmentId);
      setDetail(data);
    } catch (error) {
      setErrorMessage(parseApartmentError(error).message);
    } finally {
      setLoading(false);
    }
  }, [apartmentId]);

  useEffect(() => {
    if (open) {
      fetchDetail();
    } else {
      setDetail(null);
      setErrorMessage(null);
    }
  }, [fetchDetail, open]);

  const typeMeta = detail ? APARTMENT_TYPE_META[detail.type] : null;
  const statusMeta = detail ? APARTMENT_STATUS_META[detail.status] : null;

  return (
    <Modal
      title="Chi tiết căn hộ"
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
        <Spin tip="Đang tải chi tiết căn hộ...">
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
          <Descriptions.Item label="ID căn hộ">#{detail.id}</Descriptions.Item>
          <Descriptions.Item label="Mã căn hộ">
            <Text strong>{detail.code}</Text>
          </Descriptions.Item>
          <Descriptions.Item label="Tầng">
            Tầng {detail.floorNumber} (ID tầng #{detail.floorId})
          </Descriptions.Item>
          <Descriptions.Item label="Diện tích">{formatAreaM2(detail.area)}</Descriptions.Item>
          <Descriptions.Item label="Loại căn hộ">
            <Tag color={typeMeta?.color || 'default'}>{typeMeta?.label || detail.type}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Trạng thái bàn giao / sử dụng">
            <Tag color={statusMeta?.color || 'default'}>{statusMeta?.label || detail.status}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Trạng thái bản ghi">
            {detail.deleted ? (
              <Tag color="red">Đã xóa mềm</Tag>
            ) : (
              <Tag color="green">Đang hoạt động</Tag>
            )}
          </Descriptions.Item>
          <Descriptions.Item label="Hộ gia đình đang cư trú">
            {detail.activeHouseholdId != null ? (
              <Tag color="blue">
                {detail.activeHouseholdCode || 'Hộ gia đình'} (#{detail.activeHouseholdId})
              </Tag>
            ) : (
              <Text type="secondary">Chưa có hộ cư trú (ACTIVE)</Text>
            )}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày tạo">{formatDateTime(detail.createdAt)}</Descriptions.Item>
          <Descriptions.Item label="Cập nhật gần nhất">
            {formatDateTime(detail.updatedAt)}
          </Descriptions.Item>
        </Descriptions>
      ) : null}
    </Modal>
  );
}
