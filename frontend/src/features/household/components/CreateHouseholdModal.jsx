import { Alert, Col, DatePicker, Divider, Form, Input, Modal, Row, Select } from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { createHousehold } from '../../../api/householdApi.js';
import {
  GENDER_OPTIONS,
  RESIDENCE_TYPE_OPTIONS,
  applyHouseholdFormFieldErrors,
  formatIsoDateInput,
  parseHouseholdError,
} from '../utils/householdError.js';

function createTrimmedRequiredRule(max, label) {
  return {
    validator(_, value) {
      const trimmed = typeof value === 'string' ? value.trim() : '';
      if (!trimmed) {
        return Promise.reject(new Error(`Vui lòng nhập ${label.toLowerCase()}.`));
      }
      if (trimmed.length > max) {
        return Promise.reject(new Error(`${label} tối đa ${max} ký tự.`));
      }
      return Promise.resolve();
    },
  };
}

export default function CreateHouseholdModal({ open, apartments, onClose, onCreated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const availableApartmentOptions = useMemo(
    () =>
      (Array.isArray(apartments) ? apartments : [])
        .filter(
          (apt) =>
            !apt.deleted &&
            apt.status !== 'NOT_HANDED_OVER' &&
            (apt.activeHouseholdId === null || apt.activeHouseholdId === undefined),
        )
        .map((apt) => ({
          value: apt.id,
          label: `${apt.code} — Tầng ${apt.floorNumber} (${apt.area} m²)`,
        })),
    [apartments],
  );

  useEffect(() => {
    if (open) {
      setErrorMessage(null);
      form.resetFields();
      form.setFieldsValue({
        headResident: {
          gender: 'MALE',
          residenceType: 'PERMANENT',
        },
      });
    }
  }, [form, open]);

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
      const head = values.headResident ?? {};
      const created = await createHousehold({
        apartmentId: values.apartmentId,
        code: values.code,
        startDate: formatIsoDateInput(values.startDate),
        headResident: {
          fullName: head.fullName,
          dateOfBirth: formatIsoDateInput(head.dateOfBirth),
          gender: head.gender,
          identityNumber: head.identityNumber,
          phone: head.phone,
          relationshipToHead: head.relationshipToHead,
          residenceType: head.residenceType,
        },
      });
      onCreated(created);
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
      title="Lập hộ gia đình mới kèm chủ hộ ban đầu"
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText="Lập hộ gia đình"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={680}
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        message="Lập hộ mới sẽ tự động chuyển căn hộ sang Đang có hộ ở (OCCUPIED) và không phát sinh hóa đơn hay phí thuê."
      />

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form
        form={form}
        name="createHouseholdForm"
        layout="vertical"
        onFinish={handleFinish}
        requiredMark={false}
      >
        <Row gutter={12}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="apartmentId"
              label="Căn hộ khả dụng"
              rules={[{ required: true, message: 'Vui lòng chọn căn hộ.' }]}
            >
              <Select
                placeholder="Chọn căn hộ đã bàn giao và chưa có hộ ở"
                options={availableApartmentOptions}
                showSearch
                optionFilterProp="label"
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={6}>
            <Form.Item
              name="code"
              label="Mã hộ gia đình"
              rules={[createTrimmedRequiredRule(30, 'Mã hộ gia đình')]}
            >
              <Input placeholder="VD: HO-T0601" maxLength={30} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={6}>
            <Form.Item
              name="startDate"
              label="Ngày bắt đầu"
              rules={[{ required: true, message: 'Vui lòng chọn ngày bắt đầu.' }]}
            >
              <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" style={{ width: '100%' }} />
            </Form.Item>
          </Col>
        </Row>

        <Divider orientation="left" plain style={{ margin: '8px 0 16px' }}>
          Thông tin Chủ hộ ban đầu
        </Divider>

        <Row gutter={12}>
          <Col xs={24} sm={14}>
            <Form.Item
              name={['headResident', 'fullName']}
              label="Họ và tên chủ hộ"
              rules={[createTrimmedRequiredRule(150, 'Họ và tên chủ hộ')]}
            >
              <Input placeholder="Nhập họ và tên đầy đủ" maxLength={150} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={10}>
            <Form.Item
              name={['headResident', 'dateOfBirth']}
              label="Ngày sinh"
              rules={[{ required: true, message: 'Vui lòng chọn ngày sinh.' }]}
            >
              <DatePicker format="YYYY-MM-DD" placeholder="YYYY-MM-DD" style={{ width: '100%' }} />
            </Form.Item>
          </Col>
        </Row>

        <Row gutter={12}>
          <Col xs={24} sm={8}>
            <Form.Item
              name={['headResident', 'gender']}
              label="Giới tính"
              rules={[{ required: true, message: 'Vui lòng chọn giới tính.' }]}
            >
              <Select options={GENDER_OPTIONS} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name={['headResident', 'residenceType']}
              label="Loại cư trú"
              rules={[{ required: true, message: 'Vui lòng chọn loại cư trú.' }]}
            >
              <Select options={RESIDENCE_TYPE_OPTIONS} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name={['headResident', 'relationshipToHead']}
              label="Quan hệ với chủ hộ"
              rules={[{ max: 50, message: 'Tối đa 50 ký tự.' }]}
            >
              <Input placeholder="Chủ hộ" maxLength={50} />
            </Form.Item>
          </Col>
        </Row>

        <Row gutter={12}>
          <Col xs={24} sm={12}>
            <Form.Item
              name={['headResident', 'identityNumber']}
              label="Số giấy tờ / CCCD (tùy chọn)"
              rules={[{ max: 30, message: 'Số giấy tờ tối đa 30 ký tự.' }]}
            >
              <Input placeholder="Nhập CCCD / CMND (nếu có)" maxLength={30} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item
              name={['headResident', 'phone']}
              label="Số điện thoại (tùy chọn)"
              rules={[{ max: 20, message: 'Số điện thoại tối đa 20 ký tự.' }]}
            >
              <Input placeholder="Nhập số điện thoại (nếu có)" maxLength={20} />
            </Form.Item>
          </Col>
        </Row>
      </Form>
    </Modal>
  );
}
