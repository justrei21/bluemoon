import { Alert, Button, Descriptions, Modal, Spin, Tag } from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getVehicleById } from '../../../api/vehicleApi.js';
import { formatDate, formatDateTime } from '../../../utils/format.js';
import {
  parseVehicleError,
  VEHICLE_STATUS_META,
  VEHICLE_TYPE_META,
} from '../utils/vehicleError.js';

export default function VehicleDetailModal({ open, vehicleId, onClose }) {
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState(null);

  const loadDetail = useCallback(async (id) => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const data = await getVehicleById(id);
      setDetail(data);
    } catch (error) {
      setErrorMsg(parseVehicleError(error).message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!open || !vehicleId) {
      setDetail(null);
      setErrorMsg(null);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    setErrorMsg(null);
    getVehicleById(vehicleId)
      .then((data) => {
        if (!cancelled) {
          setDetail(data);
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setErrorMsg(parseVehicleError(error).message);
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
  }, [open, vehicleId]);

  const typeMeta = detail ? VEHICLE_TYPE_META[detail.type] : null;
  const statusMeta = detail ? VEHICLE_STATUS_META[detail.status] : null;

  return (
    <Modal
      open={open}
      title="Chi tiết phương tiện"
      onCancel={onClose}
      footer={[
        <Button key="close" onClick={onClose}>
          Đóng
        </Button>,
      ]}
      width={680}
    >
      {loading && (
        <Spin tip="Đang tải chi tiết phương tiện...">
          <div style={{ minHeight: 140 }} />
        </Spin>
      )}
      {!loading && errorMsg && (
        <Alert
          type="error"
          showIcon
          message={errorMsg}
          action={
            vehicleId ? (
              <Button size="small" onClick={() => loadDetail(vehicleId)}>
                Thử lại
              </Button>
            ) : null
          }
        />
      )}
      {!loading && !errorMsg && detail && (
        <Descriptions bordered size="small" column={2}>
          <Descriptions.Item label="ID phương tiện">{detail.id ?? '—'}</Descriptions.Item>
          <Descriptions.Item label="Biển số">{detail.plate || '—'}</Descriptions.Item>
          <Descriptions.Item label="Loại xe">
            <Tag color={typeMeta?.color || 'default'}>{typeMeta?.label || detail.type || '—'}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Trạng thái">
            <Tag color={statusMeta?.color || 'default'}>
              {statusMeta?.label || detail.status || '—'}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Mã hộ gia đình">{detail.householdCode || '—'}</Descriptions.Item>
          <Descriptions.Item label="ID hộ gia đình">{detail.householdId ?? '—'}</Descriptions.Item>
          <Descriptions.Item label="Mã căn hộ">{detail.apartmentCode || '—'}</Descriptions.Item>
          <Descriptions.Item label="Trạng thái xóa">
            {detail.deleted ? 'Đã xóa mềm' : 'Đang hoạt động'}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày bắt đầu gửi xe">
            {formatDate(detail.registeredFrom)}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày hủy đăng ký">
            {formatDate(detail.registeredTo)}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày tạo">{formatDateTime(detail.createdAt)}</Descriptions.Item>
          <Descriptions.Item label="Cập nhật gần nhất">
            {formatDateTime(detail.updatedAt)}
          </Descriptions.Item>
        </Descriptions>
      )}
    </Modal>
  );
}
