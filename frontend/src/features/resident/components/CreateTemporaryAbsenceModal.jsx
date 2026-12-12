import { useEffect, useMemo, useState } from 'react';
import { Alert, Col, DatePicker, Form, Input, Modal, Row, Select } from 'antd';
import dayjs from 'dayjs';
import { createTemporaryAbsence } from '../../../api/temporaryStayApi.js';
import {
  applyTemporaryStayFormFieldErrors,
  filterSelectOptionByLabel,
  formatIsoDateInput,
  parseTemporaryStayError,
  validateDateNotBefore,
  validateRangeOrder,
} from '../utils/temporaryStayError.js';

export default function CreateTemporaryAbsenceModal({
  open,
  residents,
  households,
  onClose,
  onCreated,
}) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const watchedResidentId = Form.useWatch('residentId', form);

  const activeHouseholdMap = useMemo(() => {
    const map = new Map();
    if (Array.isArray(households)) {
      for (const item of households) {
        if (item.status === 'ACTIVE') {
          map.set(item.id, item);
        }
      }
    }
    return map;
  }, [households]);

  const hasHouseholdLookup = Array.isArray(households) && households.length > 0;

  const eligibleResidents = useMemo(() => {
    if (!Array.isArray(residents)) {
      return [];
    }
    return residents.filter((r) => {
      if (r.residenceType !== 'PERMANENT' || r.status !== 'ACTIVE' || r.deleted) {
        return false;
      }
      return hasHouseholdLookup ? activeHouseholdMap.has(r.householdId) : true;
    });
  }, [residents, hasHouseholdLookup, activeHouseholdMap]);

  const residentOptions = useMemo(
    () =>
      eligibleResidents.map((r) => {
        const hh = activeHouseholdMap.get(r.householdId);
        const apt = r.apartmentCode || hh?.apartmentCode || '—';
        const startInfo = hh?.startDate ? ` · hộ từ ${hh.startDate}` : '';
        return {
          value: r.id,
          label: `${r.fullName} (${apt}${startInfo})`,
        };
      }),
    [eligibleResidents, activeHouseholdMap],
  );

  const selectedResident = useMemo(
    () => eligibleResidents.find((r) => r.id === watchedResidentId) || null,
    [eligibleResidents, watchedResidentId],
  );
  const selectedHousehold = useMemo(
    () => (selectedResident ? activeHouseholdMap.get(selectedResident.householdId) || null : null),
    [selectedResident, activeHouseholdMap],
  );

  useEffect(() => {
    if (open) {
      setErrorMessage(null);
      form.resetFields();
      form.setFieldsValue({ fromDate: dayjs() });
    }
  }, [open, form]);

  async function handleSubmit() {
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const created = await createTemporaryAbsence({
        residentId: values.residentId,
        fromDate: formatIsoDateInput(values.fromDate),
        toDate: formatIsoDateInput(values.toDate),
        destination: values.destination,
        reason: values.reason,
      });
      onCreated?.(created);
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
      title="Đăng ký tạm vắng"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Lưu đăng ký tạm vắng"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={620}
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        message="Tạm vắng chỉ áp dụng cho nhân khẩu thường trú (PERMANENT) đang cư trú (ACTIVE) và không làm thay đổi trạng thái cư trú hay phí dịch vụ."
      />

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form form={form} name="createTempAbsenceForm" layout="vertical" autoComplete="off">
        <Form.Item
          name="residentId"
          label="Nhân khẩu thường trú (PERMANENT · ACTIVE)"
          rules={[{ required: true, message: 'Vui lòng chọn nhân khẩu.' }]}
        >
          <Select
            showSearch
            optionFilterProp="label"
            filterOption={filterSelectOptionByLabel}
            options={residentOptions}
            placeholder="Tìm nhân khẩu thường trú theo tên hoặc mã căn hộ..."
            notFoundContent="Không có nhân khẩu thường trú ACTIVE khả dụng"
          />
        </Form.Item>

        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="fromDate"
              label="Từ ngày"
              dependencies={['residentId']}
              rules={[
                { required: true, message: 'Vui lòng chọn từ ngày.' },
                {
                  validator: async (_, value) => {
                    await validateDateNotBefore(
                      value,
                      selectedResident?.dateOfBirth,
                      'Từ ngày không được trước ngày sinh của nhân khẩu.',
                    );
                    await validateDateNotBefore(
                      value,
                      selectedHousehold?.startDate,
                      `Từ ngày không được trước ngày bắt đầu của hộ (${selectedHousehold?.startDate || ''}).`,
                    );
                  },
                },
              ]}
            >
              <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn từ ngày" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item
              name="toDate"
              label="Đến ngày"
              dependencies={['fromDate']}
              rules={[
                { required: true, message: 'Vui lòng chọn đến ngày.' },
                { validator: (_, value) => validateRangeOrder(form.getFieldValue('fromDate'), value) },
              ]}
            >
              <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn đến ngày" />
            </Form.Item>
          </Col>
        </Row>

        <Form.Item
          name="destination"
          label="Nơi đến"
          rules={[
            { required: true, message: 'Vui lòng nhập nơi đến.' },
            { whitespace: true, message: 'Nơi đến không được để trống.' },
            { max: 500, message: 'Tối đa 500 ký tự.' },
          ]}
        >
          <Input placeholder="VD: Quận Hải Châu, TP. Đà Nẵng" maxLength={500} />
        </Form.Item>

        <Form.Item
          name="reason"
          label="Lý do tạm vắng"
          rules={[
            { required: true, message: 'Vui lòng nhập lý do tạm vắng.' },
            { whitespace: true, message: 'Lý do tạm vắng không được để trống.' },
            { max: 500, message: 'Tối đa 500 ký tự.' },
          ]}
        >
          <Input.TextArea rows={2} maxLength={500} placeholder="VD: Đi công tác dài hạn / Về quê" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
