import { useEffect, useMemo, useState } from 'react';
import { Alert, Col, DatePicker, Form, Input, Modal, Radio, Row, Select } from 'antd';
import dayjs from 'dayjs';
import { createTemporaryResidence } from '../../../api/temporaryStayApi.js';
import {
  applyTemporaryStayFormFieldErrors,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  formatIsoDateInput,
  formatResidentOptionLabel,
  GENDER_OPTIONS,
  parseTemporaryStayError,
  validateDateNotBefore,
  validateDateNotFuture,
  validateRangeOrder,
} from '../utils/temporaryStayError.js';

export default function CreateTemporaryResidenceModal({
  open,
  households,
  residents,
  onClose,
  onCreated,
}) {
  const [form] = Form.useForm();
  const [mode, setMode] = useState('NEW');
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const watchedHouseholdId = Form.useWatch('householdId', form);
  const watchedResidentId = Form.useWatch('residentId', form);
  const watchedDob = Form.useWatch('dateOfBirth', form);

  const activeHouseholds = useMemo(
    () => (Array.isArray(households) ? households.filter((item) => item.status === 'ACTIVE') : []),
    [households],
  );
  const householdOptions = useMemo(
    () => activeHouseholds.map((item) => ({ value: item.id, label: formatHouseholdOptionLabel(item) })),
    [activeHouseholds],
  );
  const eligibleResidents = useMemo(
    () =>
      Array.isArray(residents)
        ? residents.filter((r) => r.residenceType === 'TEMPORARY' && r.status !== 'DECEASED' && !r.deleted)
        : [],
    [residents],
  );
  const residentOptions = useMemo(
    () => eligibleResidents.map((item) => ({ value: item.id, label: formatResidentOptionLabel(item) })),
    [eligibleResidents],
  );

  const selectedHousehold = useMemo(
    () => activeHouseholds.find((item) => item.id === watchedHouseholdId) || null,
    [activeHouseholds, watchedHouseholdId],
  );
  const selectedResident = useMemo(
    () => eligibleResidents.find((item) => item.id === watchedResidentId) || null,
    [eligibleResidents, watchedResidentId],
  );

  useEffect(() => {
    if (open) {
      setMode('NEW');
      setErrorMessage(null);
      form.resetFields();
      form.setFieldsValue({ gender: 'MALE', fromDate: dayjs() });
    }
  }, [open, form]);

  function handleModeChange(event) {
    const nextMode = event.target.value;
    setMode(nextMode);
    setErrorMessage(null);
    if (nextMode === 'NEW') {
      form.setFieldValue('residentId', undefined);
      form.setFieldValue('gender', form.getFieldValue('gender') || 'MALE');
    } else {
      form.setFieldsValue({
        fullName: undefined,
        dateOfBirth: undefined,
        gender: undefined,
        identityNumber: undefined,
        phone: undefined,
      });
    }
  }

  async function handleSubmit() {
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const basePayload = {
        householdId: values.householdId,
        relationshipToHead: values.relationshipToHead,
        fromDate: formatIsoDateInput(values.fromDate),
        toDate: formatIsoDateInput(values.toDate),
        permanentAddress: values.permanentAddress,
        reason: values.reason,
      };
      const payload =
        mode === 'EXISTING'
          ? { ...basePayload, residentId: values.residentId }
          : {
              ...basePayload,
              residentId: null,
              fullName: values.fullName,
              dateOfBirth: formatIsoDateInput(values.dateOfBirth),
              gender: values.gender,
              identityNumber: values.identityNumber,
              phone: values.phone,
            };
      const created = await createTemporaryResidence(payload);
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
      title="Đăng ký tạm trú"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Lưu đăng ký tạm trú"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={700}
    >
      <div style={{ marginBottom: 16 }}>
        <Radio.Group value={mode} onChange={handleModeChange} optionType="button" buttonStyle="solid">
          <Radio.Button value="NEW">Tạo nhân khẩu tạm trú mới</Radio.Button>
          <Radio.Button value="EXISTING">Nhân khẩu tạm trú đã có</Radio.Button>
        </Radio.Group>
      </div>
      {errorMessage ? <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} name="createTempResidenceForm" layout="vertical" autoComplete="off">
        {mode === 'EXISTING' ? (
          <Form.Item name="residentId" label="Nhân khẩu tạm trú (TEMPORARY)" rules={[{ required: true, message: 'Vui lòng chọn nhân khẩu tạm trú.' }]}>
            <Select showSearch optionFilterProp="label" filterOption={filterSelectOptionByLabel} options={residentOptions} placeholder="Tìm nhân khẩu tạm trú theo tên, mã hộ hoặc mã căn..." notFoundContent="Chưa có nhân khẩu tạm trú khả dụng" />
          </Form.Item>
        ) : null}

        <Row gutter={16}>
          <Col xs={24} sm={14}>
            <Form.Item name="householdId" label="Hộ gia đình nơi tạm trú (ACTIVE)" rules={[{ required: true, message: 'Vui lòng chọn hộ gia đình.' }]}>
              <Select showSearch optionFilterProp="label" filterOption={filterSelectOptionByLabel} options={householdOptions} placeholder="Tìm theo mã hộ hoặc mã căn hộ..." notFoundContent="Không có hộ gia đình ACTIVE khả dụng" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={10}>
            <Form.Item name="relationshipToHead" label="Quan hệ với chủ hộ (tùy chọn)" rules={[{ max: 50, message: 'Tối đa 50 ký tự.' }]}>
              <Input maxLength={50} placeholder={mode === 'NEW' ? 'Mặc định: Người tạm trú' : 'Để trống sẽ giữ quan hệ cũ'} />
            </Form.Item>
          </Col>
        </Row>

        {mode === 'NEW' ? (
          <>
            <Row gutter={16}>
              <Col xs={24} sm={12}>
                <Form.Item name="fullName" label="Họ và tên" rules={[{ required: true, message: 'Vui lòng nhập họ và tên.' }, { whitespace: true, message: 'Họ và tên không được chỉ chứa khoảng trắng.' }, { max: 150, message: 'Họ và tên tối đa 150 ký tự.' }]}>
                  <Input placeholder="VD: Nguyễn Minh Anh" maxLength={150} />
                </Form.Item>
              </Col>
              <Col xs={24} sm={12}>
                <Form.Item name="dateOfBirth" label="Ngày sinh" rules={[{ required: true, message: 'Vui lòng chọn ngày sinh.' }, { validator: validateDateNotFuture }]}>
                  <DatePicker format="YYYY-MM-DD" style={{ width: '100%' }} placeholder="Chọn ngày sinh" />
                </Form.Item>
              </Col>
            </Row>
            <Row gutter={16}>
              <Col xs={24} sm={8}>
                <Form.Item name="gender" label="Giới tính" rules={[{ required: true, message: 'Vui lòng chọn giới tính.' }]}>
                  <Select options={GENDER_OPTIONS} placeholder="Chọn giới tính" />
                </Form.Item>
              </Col>
              <Col xs={24} sm={8}>
                <Form.Item name="identityNumber" label="CCCD/CMND (tùy chọn)" rules={[{ max: 30, message: 'Tối đa 30 ký tự.' }]}>
                  <Input placeholder="VD: 001098001234" maxLength={30} />
                </Form.Item>
              </Col>
              <Col xs={24} sm={8}>
                <Form.Item name="phone" label="Số điện thoại (tùy chọn)" rules={[{ max: 20, message: 'Tối đa 20 ký tự.' }]}>
                  <Input placeholder="VD: 0912345678" maxLength={20} />
                </Form.Item>
              </Col>
            </Row>
          </>
        ) : null}

        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="fromDate"
              label="Từ ngày"
              dependencies={['householdId', 'residentId', 'dateOfBirth']}
              rules={[
                { required: true, message: 'Vui lòng chọn từ ngày.' },
                {
                  validator: async (_, value) => {
                    const dob = mode === 'NEW' ? watchedDob : selectedResident?.dateOfBirth;
                    await validateDateNotBefore(value, dob, 'Từ ngày không được trước ngày sinh của nhân khẩu.');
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

        <Form.Item name="permanentAddress" label="Địa chỉ thường trú" rules={[{ required: true, message: 'Vui lòng nhập địa chỉ thường trú.' }, { whitespace: true, message: 'Địa chỉ thường trú không được để trống.' }, { max: 500, message: 'Tối đa 500 ký tự.' }]}>
          <Input placeholder="VD: 12 Lê Lợi, Ngô Quyền, Hải Phòng" maxLength={500} />
        </Form.Item>
        <Form.Item name="reason" label="Lý do tạm trú" rules={[{ required: true, message: 'Vui lòng nhập lý do tạm trú.' }, { whitespace: true, message: 'Lý do tạm trú không được để trống.' }, { max: 500, message: 'Tối đa 500 ký tự.' }]}>
          <Input.TextArea rows={2} maxLength={500} placeholder="VD: Công tác / Học tập ngắn hạn tại Hà Nội" />
        </Form.Item>
      </Form>
    </Modal>
  );
}
