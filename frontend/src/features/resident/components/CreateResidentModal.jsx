import { useEffect, useMemo, useState } from 'react';
import { Alert, Col, DatePicker, Form, Input, Modal, Row, Select } from 'antd';
import dayjs from 'dayjs';
import { createResident } from '../../../api/residentApi.js';
import {
  applyResidentFormFieldErrors,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  formatIsoDateInput,
  GENDER_OPTIONS,
  parseResidentError,
  RESIDENCE_TYPE_OPTIONS,
} from '../utils/residentError.js';

export default function CreateResidentModal({ open, households, onClose, onCreated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const selectedHouseholdId = Form.useWatch('householdId', form);
  const watchedDob = Form.useWatch('dateOfBirth', form);
  const watchedEffectiveDate = Form.useWatch('effectiveDate', form);

  const activeHouseholds = useMemo(
    () => (Array.isArray(households) ? households.filter((item) => item.status === 'ACTIVE') : []),
    [households],
  );

  const householdOptions = useMemo(
    () =>
      activeHouseholds.map((item) => ({
        value: item.id,
        label: formatHouseholdOptionLabel(item),
      })),
    [activeHouseholds],
  );

  const selectedHousehold = useMemo(
    () => activeHouseholds.find((item) => item.id === selectedHouseholdId) || null,
    [activeHouseholds, selectedHouseholdId],
  );

  const isBirthEvent = Boolean(
    watchedDob && watchedEffectiveDate && dayjs(watchedEffectiveDate).isSame(dayjs(watchedDob), 'day'),
  );

  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue({
        gender: 'MALE',
        residenceType: 'PERMANENT',
        relationshipToHead: 'Thành viên',
        effectiveDate: dayjs(),
      });
      setErrorMessage(null);
    }
  }, [open, form]);

  async function handleSubmit() {
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const created = await createResident({
        householdId: values.householdId,
        fullName: values.fullName,
        dateOfBirth: formatIsoDateInput(values.dateOfBirth),
        gender: values.gender,
        identityNumber: values.identityNumber,
        phone: values.phone,
        relationshipToHead: values.relationshipToHead,
        residenceType: values.residenceType,
        effectiveDate: formatIsoDateInput(values.effectiveDate),
        reason: values.reason,
      });
      onCreated?.(created);
    } catch (error) {
      if (error?.errorFields) {
        return;
      }
      const parsed = parseResidentError(error);
      setErrorMessage(parsed.message);
      applyResidentFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Modal
      title="Thêm nhân khẩu mới"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Lưu nhân khẩu"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={680}
    >
      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form form={form} name="createResidentForm" layout="vertical" autoComplete="off">
        <Form.Item
          name="householdId"
          label="Hộ gia đình (đang cư trú)"
          rules={[{ required: true, message: 'Vui lòng chọn hộ gia đình.' }]}
        >
          <Select
            showSearch
            optionFilterProp="label"
            filterOption={filterSelectOptionByLabel}
            options={householdOptions}
            placeholder="Tìm theo mã hộ, mã căn hộ hoặc tên chủ hộ..."
            notFoundContent="Không có hộ gia đình ACTIVE khả dụng"
          />
        </Form.Item>

        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="fullName"
              label="Họ và tên"
              rules={[
                { required: true, message: 'Vui lòng nhập họ và tên.' },
                { whitespace: true, message: 'Họ và tên không được chỉ chứa khoảng trắng.' },
                { max: 150, message: 'Họ và tên tối đa 150 ký tự.' },
              ]}
            >
              <Input placeholder="VD: Nguyễn Văn Minh" maxLength={150} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item
              name="dateOfBirth"
              label="Ngày sinh"
              rules={[
                { required: true, message: 'Vui lòng chọn ngày sinh.' },
                {
                  validator: (_, value) => {
                    if (value && dayjs(value).isAfter(dayjs(), 'day')) {
                      return Promise.reject(new Error('Ngày sinh không được ở tương lai.'));
                    }
                    return Promise.resolve();
                  },
                },
              ]}
            >
              <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn ngày sinh" />
            </Form.Item>
          </Col>
        </Row>

        <Row gutter={16}>
          <Col xs={24} sm={8}>
            <Form.Item
              name="gender"
              label="Giới tính"
              rules={[{ required: true, message: 'Vui lòng chọn giới tính.' }]}
            >
              <Select options={GENDER_OPTIONS} placeholder="Chọn giới tính" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="identityNumber"
              label="CCCD/CMND (tùy chọn)"
              rules={[{ max: 30, message: 'CCCD/CMND tối đa 30 ký tự.' }]}
            >
              <Input placeholder="VD: 001095001234" maxLength={30} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="phone"
              label="Số điện thoại (tùy chọn)"
              rules={[{ max: 20, message: 'Số điện thoại tối đa 20 ký tự.' }]}
            >
              <Input placeholder="VD: 0912345678" maxLength={20} />
            </Form.Item>
          </Col>
        </Row>

        <Row gutter={16}>
          <Col xs={24} sm={8}>
            <Form.Item
              name="relationshipToHead"
              label="Quan hệ với chủ hộ"
              rules={[
                { required: true, message: 'Vui lòng nhập quan hệ với chủ hộ.' },
                { whitespace: true, message: 'Quan hệ với chủ hộ không được để trống.' },
                { max: 50, message: 'Tối đa 50 ký tự.' },
              ]}
            >
              <Input placeholder="VD: Con, Vợ, Thành viên..." maxLength={50} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="residenceType"
              label="Loại cư trú"
              rules={[{ required: true, message: 'Vui lòng chọn loại cư trú.' }]}
            >
              <Select options={RESIDENCE_TYPE_OPTIONS} placeholder="Chọn loại cư trú" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="effectiveDate"
              label="Ngày hiệu lực"
              dependencies={['householdId', 'dateOfBirth']}
              rules={[
                { required: true, message: 'Vui lòng chọn ngày hiệu lực.' },
                {
                  validator: (_, value) => {
                    if (!value) {
                      return Promise.resolve();
                    }
                    const dob = form.getFieldValue('dateOfBirth');
                    if (dob && dayjs(value).isBefore(dayjs(dob), 'day')) {
                      return Promise.reject(new Error('Ngày hiệu lực không được trước ngày sinh.'));
                    }
                    if (
                      selectedHousehold?.startDate &&
                      dayjs(value).isBefore(dayjs(selectedHousehold.startDate), 'day')
                    ) {
                      return Promise.reject(
                        new Error(
                          `Ngày hiệu lực không được trước ngày bắt đầu của hộ (${selectedHousehold.startDate}).`,
                        ),
                      );
                    }
                    return Promise.resolve();
                  },
                },
              ]}
            >
              <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn ngày hiệu lực" />
            </Form.Item>
          </Col>
        </Row>

        <Form.Item
          name="reason"
          label="Lý do / Ghi chú (tùy chọn)"
          rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
        >
          <Input.TextArea rows={2} maxLength={500} placeholder="VD: Chuyển đến sinh sống cùng gia đình" />
        </Form.Item>

        <Alert
          type="info"
          showIcon
          message={
            isBirthEvent
              ? 'Ngày hiệu lực trùng ngày sinh: hệ thống sẽ tự động ghi biến đổi Khai sinh (BIRTH).'
              : 'Hệ thống sẽ tự động ghi biến đổi Chuyển đến (MOVE_IN) vào lịch sử nhân khẩu.'
          }
        />
      </Form>
    </Modal>
  );
}
