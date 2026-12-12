import { useEffect, useMemo, useState } from 'react';
import { Alert, DatePicker, Form, Input, Modal } from 'antd';
import dayjs from 'dayjs';
import { convertTemporaryResidenceToPermanent } from '../../../api/temporaryStayApi.js';
import { formatDate } from '../../../utils/format.js';
import {
  applyTemporaryStayFormFieldErrors,
  formatIsoDateInput,
  parseTemporaryStayError,
  validateDateNotBefore,
} from '../utils/temporaryStayError.js';

export default function ConvertPermanentModal({
  open,
  stay,
  residents,
  households,
  onClose,
  onConverted,
}) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const resident = useMemo(
    () => (stay && Array.isArray(residents) ? residents.find((r) => r.id === stay.residentId) || null : null),
    [stay, residents],
  );
  const household = useMemo(
    () => (stay && Array.isArray(households) ? households.find((h) => h.id === stay.householdId) || null : null),
    [stay, households],
  );

  useEffect(() => {
    if (open && stay) {
      setErrorMessage(null);
      form.resetFields();
      form.setFieldsValue({
        relationshipToHead: 'Thành viên',
        effectiveDate: dayjs(),
      });
    }
  }, [open, stay, form]);

  async function handleSubmit() {
    if (!stay) {
      return;
    }
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const result = await convertTemporaryResidenceToPermanent(stay.id, {
        relationshipToHead: values.relationshipToHead,
        effectiveDate: formatIsoDateInput(values.effectiveDate),
        reason: values.reason,
      });
      onConverted?.(result);
    } catch (error) {
      if (error?.errorFields) {
        return;
      }
      const parsed = parseTemporaryStayError(error);
      setErrorMessage(parsed.message);
      applyTemporaryStayFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      title="Chuyển nhân khẩu tạm trú sang thường trú"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Xác nhận chuyển thường trú"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={560}
    >
      {stay ? (
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message={`Nhân khẩu: ${stay.residentName} · Hộ: ${stay.householdCode} (${stay.apartmentCode}) · Tạm trú: ${formatDate(stay.fromDate)} → ${formatDate(stay.toDate)}`}
          description="Thao tác sẽ kết thúc đợt tạm trú hiện hành, chuyển loại cư trú sang PERMANENT và tự động ghi biến đổi MOVE_IN vào lịch sử nhân khẩu."
        />
      ) : null}

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form form={form} name="convertPermanentForm" layout="vertical" autoComplete="off">
        <Form.Item
          name="relationshipToHead"
          label="Quan hệ với chủ hộ"
          rules={[
            { required: true, message: 'Vui lòng nhập quan hệ với chủ hộ.' },
            { whitespace: true, message: 'Quan hệ với chủ hộ không được để trống.' },
            { max: 50, message: 'Tối đa 50 ký tự.' },
          ]}
        >
          <Input maxLength={50} placeholder="VD: Thành viên, Con, Cháu..." />
        </Form.Item>

        <Form.Item
          name="effectiveDate"
          label="Ngày hiệu lực thường trú"
          rules={[
            { required: true, message: 'Vui lòng chọn ngày hiệu lực.' },
            {
              validator: async (_, value) => {
                await validateDateNotBefore(
                  value,
                  resident?.dateOfBirth,
                  'Ngày hiệu lực không được trước ngày sinh của nhân khẩu.',
                );
                await validateDateNotBefore(
                  value,
                  household?.startDate,
                  `Ngày hiệu lực không được trước ngày bắt đầu của hộ (${household?.startDate || ''}).`,
                );
              },
            },
          ]}
        >
          <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn ngày hiệu lực" />
        </Form.Item>

        <Form.Item
          name="reason"
          label="Lý do / Ghi chú (tùy chọn)"
          rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
        >
          <Input.TextArea
            rows={2}
            maxLength={500}
            placeholder='Để trống sẽ ghi mặc định "Chuyển từ tạm trú sang thường trú"'
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
