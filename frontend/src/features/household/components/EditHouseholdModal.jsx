import { Alert, DatePicker, Form, Input, Modal } from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import { updateHousehold } from '../../../api/householdApi.js';
import {
  applyHouseholdFormFieldErrors,
  formatIsoDateInput,
  parseHouseholdError,
} from '../utils/householdError.js';

export default function EditHouseholdModal({ household, onClose, onSaved }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const open = Boolean(household);

  useEffect(() => {
    if (open && household) {
      setErrorMessage(null);
      form.resetFields();
      form.setFieldsValue({
        code: household.code,
        startDate: household.startDate ? dayjs(household.startDate) : null,
      });
    }
  }, [form, household, open]);

  const handleCancel = () => {
    if (!submitting) {
      setErrorMessage(null);
      onClose();
    }
  };

  const handleFinish = async (values) => {
    if (!household) {
      return;
    }
    setErrorMessage(null);
    setSubmitting(true);
    try {
      const updated = await updateHousehold(household.id, {
        code: values.code,
        startDate: formatIsoDateInput(values.startDate),
      });
      onSaved(updated);
    } catch (error) {
      const parsed = parseHouseholdError(error);
      setErrorMessage(parsed.message);
      applyHouseholdFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={`Cập nhật hộ gia đình ${household?.code || ''}`}
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText="Lưu cập nhật"
      cancelText="Hủy"
      confirmLoading={submitting}
    >
      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form
        form={form}
        name="editHouseholdForm"
        layout="vertical"
        onFinish={handleFinish}
        requiredMark={false}
      >
        <Form.Item
          name="code"
          label="Mã hộ gia đình"
          rules={[
            {
              validator(_, value) {
                const trimmed = typeof value === 'string' ? value.trim() : '';
                if (!trimmed) {
                  return Promise.reject(new Error('Vui lòng nhập mã hộ gia đình.'));
                }
                if (trimmed.length > 30) {
                  return Promise.reject(new Error('Mã hộ gia đình tối đa 30 ký tự.'));
                }
                return Promise.resolve();
              },
            },
          ]}
        >
          <Input placeholder="Nhập mã hộ gia đình (tối đa 30 ký tự)" maxLength={30} />
        </Form.Item>

        <Form.Item
          name="startDate"
          label="Ngày bắt đầu cư trú"
          rules={[
            { required: true, message: 'Vui lòng chọn ngày bắt đầu.' },
            {
              validator(_, value) {
                if (!value || !household?.endDate) {
                  return Promise.resolve();
                }
                if (dayjs(value).isAfter(dayjs(household.endDate), 'day')) {
                  return Promise.reject(
                    new Error('Ngày bắt đầu không được lớn hơn ngày kết thúc của hộ.'),
                  );
                }
                return Promise.resolve();
              },
            },
          ]}
        >
          <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" style={{ width: '100%' }} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
