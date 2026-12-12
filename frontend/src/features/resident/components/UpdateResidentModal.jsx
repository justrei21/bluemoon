import { useEffect, useState } from 'react';
import { Alert, Col, DatePicker, Form, Input, Modal, Row, Select } from 'antd';
import dayjs from 'dayjs';
import { updateResident } from '../../../api/residentApi.js';
import {
  applyResidentFormFieldErrors,
  formatIsoDateInput,
  GENDER_OPTIONS,
  parseResidentError,
  RESIDENCE_TYPE_OPTIONS,
  RESIDENT_STATUS_META,
} from '../utils/residentError.js';

export default function UpdateResidentModal({ open, resident, onClose, onUpdated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  useEffect(() => {
    if (open && resident) {
      form.setFieldsValue({
        fullName: resident.fullName || '',
        dateOfBirth: resident.dateOfBirth ? dayjs(resident.dateOfBirth) : null,
        gender: resident.gender || 'MALE',
        identityNumber: resident.identityNumber || '',
        phone: resident.phone || '',
        relationshipToHead: resident.relationshipToHead || '',
        residenceType: resident.residenceType || 'PERMANENT',
      });
      setErrorMessage(null);
    } else if (!open) {
      setErrorMessage(null);
    }
  }, [open, resident, form]);

  async function handleSubmit() {
    if (!resident) {
      return;
    }
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const updated = await updateResident(resident.id, {
        fullName: values.fullName,
        dateOfBirth: formatIsoDateInput(values.dateOfBirth),
        gender: values.gender,
        identityNumber: values.identityNumber,
        phone: values.phone,
        relationshipToHead: values.relationshipToHead,
        residenceType: values.residenceType,
      });
      onUpdated?.(updated);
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

  const statusLabel = resident ? RESIDENT_STATUS_META[resident.status]?.label || resident.status : '';

  return (
    <Modal
      title="Cập nhật thông tin nhân khẩu"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Lưu thay đổi"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={640}
    >
      {resident ? (
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message={`Hộ: ${resident.householdCode || '—'} · Căn hộ: ${resident.apartmentCode || '—'} · Trạng thái: ${statusLabel}`}
        />
      ) : null}

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form form={form} name="updateResidentForm" layout="vertical" autoComplete="off">
        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="fullName"
              label="Họ và tên"
              rules={[
                { required: true, message: 'Vui lòng nhập họ và tên.' },
                { whitespace: true, message: 'Họ và tên không được để trống.' },
                { max: 150, message: 'Họ và tên tối đa 150 ký tự.' },
              ]}
            >
              <Input maxLength={150} />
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
              <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} />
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
              <Select options={GENDER_OPTIONS} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="identityNumber"
              label="CCCD/CMND"
              rules={[{ max: 30, message: 'CCCD/CMND tối đa 30 ký tự.' }]}
            >
              <Input maxLength={30} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="phone"
              label="Số điện thoại"
              rules={[{ max: 20, message: 'Số điện thoại tối đa 20 ký tự.' }]}
            >
              <Input maxLength={20} />
            </Form.Item>
          </Col>
        </Row>

        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="relationshipToHead"
              label="Quan hệ với chủ hộ"
              rules={[
                { required: true, message: 'Vui lòng nhập quan hệ với chủ hộ.' },
                { whitespace: true, message: 'Quan hệ với chủ hộ không được để trống.' },
                { max: 50, message: 'Tối đa 50 ký tự.' },
              ]}
            >
              <Input maxLength={50} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item
              name="residenceType"
              label="Loại cư trú"
              rules={[{ required: true, message: 'Vui lòng chọn loại cư trú.' }]}
            >
              <Select options={RESIDENCE_TYPE_OPTIONS} />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  );
}
