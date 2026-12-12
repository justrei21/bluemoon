import { Alert, DatePicker, Descriptions, Form, Modal, Tag } from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import { cancelVehicle } from '../../../api/vehicleApi.js';
import { formatDate } from '../../../utils/format.js';
import {
  applyVehicleFormFieldErrors,
  formatIsoDateInput,
  parseVehicleError,
  VEHICLE_TYPE_META,
} from '../utils/vehicleError.js';

export default function CancelVehicleModal({ open, vehicle, onCancel, onSuccess }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  useEffect(() => {
    if (open) {
      form.resetFields();
      setSubmitError(null);
    }
  }, [open, vehicle, form]);

  const handleFinish = async (values) => {
    if (!vehicle?.id) {
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      const updated = await cancelVehicle(vehicle.id, {
        registeredTo: formatIsoDateInput(values.registeredTo),
      });
      onSuccess(updated);
    } catch (error) {
      const parsed = parseVehicleError(error);
      setSubmitError(parsed.message);
      applyVehicleFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  const typeMeta = vehicle ? VEHICLE_TYPE_META[vehicle.type] : null;

  return (
    <Modal
      open={open}
      title="Hủy đăng ký phương tiện"
      okText="Xác nhận hủy đăng ký"
      okButtonProps={{ danger: true }}
      cancelText="Đóng"
      confirmLoading={submitting}
      onCancel={onCancel}
      onOk={() => form.submit()}
      width={540}
    >
      <Alert
        type="warning"
        showIcon
        message="Phương tiện sẽ chuyển sang trạng thái Đã hủy (CANCELLED)"
        description="Lịch sử tính phí các kỳ trước vẫn được bảo toàn; biển số sẽ được giải phóng để có thể đăng ký lại khi cần."
        style={{ marginBottom: 16 }}
      />
      {submitError && (
        <Alert type="error" showIcon message={submitError} style={{ marginBottom: 16 }} />
      )}
      {vehicle && (
        <Descriptions bordered size="small" column={2} style={{ marginBottom: 16 }}>
          <Descriptions.Item label="Biển số">{vehicle.plate || '—'}</Descriptions.Item>
          <Descriptions.Item label="Loại xe">
            <Tag color={typeMeta?.color || 'default'}>{typeMeta?.label || vehicle.type || '—'}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Hộ gia đình">{vehicle.householdCode || '—'}</Descriptions.Item>
          <Descriptions.Item label="Căn hộ">{vehicle.apartmentCode || '—'}</Descriptions.Item>
          <Descriptions.Item label="Ngày đăng ký" span={2}>
            {formatDate(vehicle.registeredFrom)}
          </Descriptions.Item>
        </Descriptions>
      )}
      <Form form={form} name="cancelVehicleForm" layout="vertical" onFinish={handleFinish}>
        <Form.Item
          name="registeredTo"
          label="Ngày hủy đăng ký"
          rules={[
            {
              validator: (_, value) => {
                if (!value) {
                  return Promise.reject(new Error('Vui lòng chọn ngày hủy đăng ký.'));
                }
                if (
                  vehicle?.registeredFrom &&
                  dayjs(value).isBefore(dayjs(vehicle.registeredFrom), 'day')
                ) {
                  return Promise.reject(
                    new Error('Ngày hủy đăng ký không được trước ngày bắt đầu gửi xe.'),
                  );
                }
                return Promise.resolve();
              },
            },
          ]}
        >
          <DatePicker style={{ width: '100%' }} format="YYYY-MM-DD" placeholder="YYYY-MM-DD" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
