import { Alert, Form, Input, InputNumber, Modal, Select, Typography } from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { createApartment, updateApartment } from '../../../api/apartmentApi.js';
import {
  APARTMENT_STATUS_OPTIONS,
  APARTMENT_TYPE_OPTIONS,
  FLOOR_TYPE_LABELS,
  FLOOR_TYPE_TO_APARTMENT_TYPE,
  applyApartmentFormFieldErrors,
  parseApartmentError,
} from '../utils/apartmentError.js';

const { Text } = Typography;

const MAX_SAFE_AREA = 99999999999.99;

const positiveAreaRule = {
  validator(_, value) {
    if (value === null || value === undefined || String(value).trim() === '') {
      return Promise.reject(new Error('Vui lòng nhập diện tích căn hộ.'));
    }
    const numeric = Number(value);
    if (!Number.isFinite(numeric) || numeric <= 0) {
      return Promise.reject(new Error('Diện tích căn hộ phải lớn hơn 0 m².'));
    }
    if (numeric > MAX_SAFE_AREA) {
      return Promise.reject(new Error('Diện tích vượt quá giới hạn cho phép.'));
    }
    return Promise.resolve();
  },
};

const codeRule = {
  validator(_, value) {
    const trimmed = typeof value === 'string' ? value.trim() : '';
    if (!trimmed) {
      return Promise.reject(new Error('Vui lòng nhập mã căn hộ.'));
    }
    if (trimmed.length > 20) {
      return Promise.reject(new Error('Mã căn hộ tối đa 20 ký tự.'));
    }
    return Promise.resolve();
  },
};

export default function ApartmentFormModal({ open, mode, apartment, floors, onClose, onSaved }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const isEdit = mode === 'edit';

  const floorOptions = useMemo(
    () =>
      (Array.isArray(floors) ? floors : []).map((floor) => {
        const isPodium = floor.type === 'PODIUM';
        const typeLabel = FLOOR_TYPE_LABELS[floor.type] || floor.type;
        return {
          value: floor.id,
          disabled: isPodium,
          label: isPodium
            ? `Tầng ${floor.number} — ${typeLabel} (Không chứa căn hộ)`
            : `Tầng ${floor.number} — ${typeLabel}`,
        };
      }),
    [floors],
  );

  useEffect(() => {
    if (!open) {
      return;
    }
    setErrorMessage(null);
    form.resetFields();
    if (isEdit && apartment) {
      form.setFieldsValue({
        area: Number(apartment.area),
        type: apartment.type,
        status: apartment.status,
      });
    } else {
      form.setFieldsValue({
        status: 'VACANT',
      });
    }
  }, [apartment, form, isEdit, open]);

  const handleFloorChange = (selectedFloorId) => {
    const found = (Array.isArray(floors) ? floors : []).find((f) => f.id === selectedFloorId);
    const autoType = found ? FLOOR_TYPE_TO_APARTMENT_TYPE[found.type] : undefined;
    form.setFieldsValue({ type: autoType });
  };

  const handleCancel = () => {
    if (!submitting) {
      setErrorMessage(null);
      onClose();
    }
  };

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      if (isEdit && apartment) {
        const updated = await updateApartment(apartment.id, {
          area: values.area,
          type: values.type ?? apartment.type,
          status: values.status,
        });
        onSaved(updated, 'edit');
      } else {
        const created = await createApartment({
          floorId: values.floorId,
          code: values.code,
          area: values.area,
          type: values.type,
          status: values.status,
        });
        onSaved(created, 'create');
      }
    } catch (error) {
      const parsed = parseApartmentError(error);
      setErrorMessage(parsed.message);
      applyApartmentFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={isEdit ? `Cập nhật căn hộ ${apartment?.code || ''}` : 'Tạo mới căn hộ'}
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText={isEdit ? 'Lưu cập nhật' : 'Tạo căn hộ'}
      cancelText="Hủy"
      confirmLoading={submitting}
    >
      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      {isEdit && apartment ? (
        <div style={{ marginBottom: 16 }}>
          <Text strong>Mã căn: {apartment.code}</Text>
          <Text type="secondary"> · Tầng {apartment.floorNumber}</Text>
          {apartment.activeHouseholdId != null ? (
            <Alert
              type="warning"
              showIcon
              style={{ marginTop: 10 }}
              message={`Căn hộ đang có hộ cư trú (${apartment.activeHouseholdCode || `#${apartment.activeHouseholdId}`}). Không thể đổi trạng thái sang Trống hoặc Chưa bàn giao.`}
            />
          ) : null}
        </div>
      ) : null}

      <Form form={form} layout="vertical" onFinish={handleFinish} requiredMark={false}>
        {!isEdit ? (
          <>
            <Form.Item
              name="floorId"
              label="Tầng"
              rules={[{ required: true, message: 'Vui lòng chọn tầng.' }]}
            >
              <Select
                placeholder="Chọn tầng (tầng khối đế PODIUM không chứa căn hộ)"
                options={floorOptions}
                onChange={handleFloorChange}
                showSearch
                optionFilterProp="label"
              />
            </Form.Item>

            <Form.Item name="code" label="Mã căn hộ" rules={[codeRule]}>
              <Input placeholder="Ví dụ: T06-07 (tối đa 20 ký tự)" maxLength={20} />
            </Form.Item>
          </>
        ) : null}

        <Form.Item name="area" label="Diện tích (m²)" rules={[positiveAreaRule]}>
          <InputNumber
            min={0.01}
            max={MAX_SAFE_AREA}
            precision={2}
            step={0.5}
            style={{ width: '100%' }}
            placeholder="Nhập diện tích (ví dụ: 75.50)"
          />
        </Form.Item>

        <Form.Item
          name="type"
          label="Loại căn hộ"
          rules={[{ required: true, message: 'Loại căn hộ được xác định theo tầng.' }]}
        >
          <Select
            disabled
            options={APARTMENT_TYPE_OPTIONS}
            placeholder="Tự động khớp theo loại tầng"
          />
        </Form.Item>

        <Form.Item
          name="status"
          label="Trạng thái"
          rules={[{ required: true, message: 'Vui lòng chọn trạng thái căn hộ.' }]}
        >
          <Select options={APARTMENT_STATUS_OPTIONS} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
