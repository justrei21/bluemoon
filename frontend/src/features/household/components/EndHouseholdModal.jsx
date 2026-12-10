import { Alert, DatePicker, Form, Input, Modal, Typography } from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import { endHousehold } from '../../../api/householdApi.js';
import { formatDate } from '../../../utils/format.js';
import {
  applyHouseholdFormFieldErrors,
  formatIsoDateInput,
  parseHouseholdError,
} from '../utils/householdError.js';

const { Text } = Typography;

export default function EndHouseholdModal({ household, onClose, onSaved }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const open = Boolean(household);

  useEffect(() => {
    if (open) {
      setErrorMessage(null);
      form.resetFields();
    }
  }, [form, open]);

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
      const ended = await endHousehold(household.id, {
        endDate: formatIsoDateInput(values.endDate),
        reason: values.reason,
      });
      onSaved(ended);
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
      title={`Kết thúc hộ gia đình — ${household?.code || ''}`}
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText="Xác nhận kết thúc hộ"
      okButtonProps={{ danger: true }}
      cancelText="Hủy"
      confirmLoading={submitting}
    >
      <Alert
        type="warning"
        showIcon
        style={{ marginBottom: 14 }}
        message="Thao tác này sẽ chuyển hộ gia đình sang Đã kết thúc (ENDED) và cập nhật căn hộ về trạng thái Đang trống (VACANT)."
      />

      {household ? (
        <div style={{ marginBottom: 14 }}>
          <Text>Căn hộ: </Text>
          <Text strong>{household.apartmentCode}</Text>
          <Text type="secondary"> · Ngày bắt đầu: {formatDate(household.startDate)}</Text>
        </div>
      ) : null}

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form
        form={form}
        name="endHouseholdForm"
        layout="vertical"
        onFinish={handleFinish}
        requiredMark={false}
      >
        <Form.Item
          name="endDate"
          label="Ngày kết thúc hộ"
          rules={[
            { required: true, message: 'Vui lòng chọn ngày kết thúc.' },
            {
              validator(_, value) {
                if (!value || !household?.startDate) {
                  return Promise.resolve();
                }
                if (dayjs(value).isBefore(dayjs(household.startDate), 'day')) {
                  return Promise.reject(
                    new Error('Ngày kết thúc không được nhỏ hơn ngày bắt đầu của hộ.'),
                  );
                }
                return Promise.resolve();
              },
            },
          ]}
        >
          <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" style={{ width: '100%' }} />
        </Form.Item>

        <Form.Item
          name="reason"
          label="Lý do kết thúc hộ (tùy chọn)"
          rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
        >
          <Input.TextArea
            rows={2}
            maxLength={500}
            placeholder="Nhập lý do kết thúc cư trú của hộ gia đình (nếu có)"
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
