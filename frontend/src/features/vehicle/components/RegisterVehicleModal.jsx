import { Alert, DatePicker, Form, Input, Modal, Select, Typography } from 'antd';
import dayjs from 'dayjs';
import { useEffect, useMemo, useState } from 'react';
import { registerVehicle } from '../../../api/vehicleApi.js';
import { formatDate } from '../../../utils/format.js';
import {
  applyVehicleFormFieldErrors,
  formatIsoDateInput,
  normalizePlateInput,
  parseVehicleError,
  VEHICLE_TYPE_OPTIONS,
} from '../utils/vehicleError.js';

const { Text } = Typography;

export default function RegisterVehicleModal({
  open,
  households,
  householdsLoading,
  onCancel,
  onSuccess,
}) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  const selectedHouseholdId = Form.useWatch('householdId', form);
  const plateInput = Form.useWatch('plate', form);

  const activeHouseholds = useMemo(
    () => (Array.isArray(households) ? households : []).filter((h) => h && h.status === 'ACTIVE' && !h.deleted),
    [households],
  );

  const householdOptions = useMemo(
    () =>
      activeHouseholds.map((h) => ({
        value: h.id,
        label: `${h.code} — Căn ${h.apartmentCode || '—'} (Từ ${formatDate(h.startDate)})`,
      })),
    [activeHouseholds],
  );

  const selectedHousehold = useMemo(
    () => activeHouseholds.find((h) => h.id === selectedHouseholdId) || null,
    [activeHouseholds, selectedHouseholdId],
  );

  const normalizedPreview = useMemo(() => {
    if (typeof plateInput !== 'string') {
      return '';
    }
    const trimmed = plateInput.trim();
    if (!trimmed) {
      return '';
    }
    const normalized = normalizePlateInput(trimmed);
    return normalized && normalized !== trimmed ? normalized : '';
  }, [plateInput]);

  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue({ type: 'MOTORBIKE' });
      setSubmitError(null);
    }
  }, [open, form]);

  const handleFinish = async (values) => {
    setSubmitting(true);
    setSubmitError(null);
    try {
      const created = await registerVehicle({
        householdId: values.householdId,
        plate: values.plate,
        type: values.type,
        registeredFrom: formatIsoDateInput(values.registeredFrom),
      });
      onSuccess(created);
    } catch (error) {
      const parsed = parseVehicleError(error);
      setSubmitError(parsed.message);
      applyVehicleFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      open={open}
      title="Đăng ký phương tiện mới"
      okText="Đăng ký phương tiện"
      cancelText="Hủy"
      confirmLoading={submitting}
      onCancel={onCancel}
      onOk={() => form.submit()}
      width={560}
    >
      {submitError && (
        <Alert type="error" showIcon message={submitError} style={{ marginBottom: 16 }} />
      )}
      {!householdsLoading && activeHouseholds.length === 0 && (
        <Alert
          type="warning"
          showIcon
          message="Hiện không có hộ gia đình đang cư trú (ACTIVE) khả dụng để đăng ký phương tiện."
          style={{ marginBottom: 16 }}
        />
      )}
      <Form form={form} name="registerVehicleForm" layout="vertical" onFinish={handleFinish}>
        <Form.Item
          name="householdId"
          label="Hộ gia đình (ACTIVE)"
          rules={[{ required: true, message: 'Vui lòng chọn hộ gia đình.' }]}
          extra={
            selectedHousehold?.startDate
              ? `Ngày bắt đầu hộ: ${formatDate(selectedHousehold.startDate)} — ngày bắt đầu gửi xe phải từ ngày này trở đi.`
              : null
          }
        >
          <Select
            showSearch
            optionFilterProp="label"
            filterOption={(input, option) =>
              String(option?.label ?? '').toLowerCase().includes(input.trim().toLowerCase())
            }
            loading={householdsLoading}
            placeholder="Chọn hộ gia đình đang cư trú"
            options={householdOptions}
          />
        </Form.Item>

        <Form.Item
          name="plate"
          label="Biển số xe"
          rules={[
            {
              validator: (_, value) => {
                const raw = typeof value === 'string' ? value : '';
                const trimmed = raw.trim();
                if (!trimmed) {
                  return Promise.reject(new Error('Vui lòng nhập biển số xe.'));
                }
                if (trimmed.length > 20) {
                  return Promise.reject(new Error('Biển số tối đa 20 ký tự.'));
                }
                const normalized = normalizePlateInput(trimmed);
                if (normalized.length < 3 || normalized.length > 20) {
                  return Promise.reject(
                    new Error('Biển số sau khi chuẩn hóa phải dài từ 3 đến 20 ký tự.'),
                  );
                }
                return Promise.resolve();
              },
            },
          ]}
          extra={
            normalizedPreview ? (
              <Text type="secondary">
                Biển số chuẩn hóa khi lưu: <Text strong>{normalizedPreview}</Text>
              </Text>
            ) : (
              'Hệ thống tự động bỏ khoảng trắng và chuyển chữ in hoa khi lưu.'
            )
          }
        >
          <Input placeholder="VD: 29B1-12345 hoặc 30A-99999" maxLength={20} />
        </Form.Item>

        <Form.Item
          name="type"
          label="Loại phương tiện"
          rules={[{ required: true, message: 'Vui lòng chọn loại phương tiện.' }]}
        >
          <Select options={VEHICLE_TYPE_OPTIONS} placeholder="Chọn loại phương tiện" />
        </Form.Item>

        <Form.Item
          name="registeredFrom"
          label="Ngày bắt đầu gửi xe"
          dependencies={['householdId']}
          rules={[
            {
              validator: (_, value) => {
                if (!value) {
                  return Promise.reject(new Error('Vui lòng chọn ngày bắt đầu gửi xe.'));
                }
                if (
                  selectedHousehold?.startDate &&
                  dayjs(value).isBefore(dayjs(selectedHousehold.startDate), 'day')
                ) {
                  return Promise.reject(
                    new Error('Ngày bắt đầu gửi xe không được trước ngày bắt đầu của hộ gia đình.'),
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
