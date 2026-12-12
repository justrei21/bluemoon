import { useEffect, useMemo, useState } from 'react';
import { Alert, DatePicker, Form, Input, Modal, Select } from 'antd';
import dayjs from 'dayjs';
import { recordResidencyChange } from '../../../api/residentApi.js';
import {
  applyResidentFormFieldErrors,
  filterSelectOptionByLabel,
  formatHouseholdOptionLabel,
  formatIsoDateInput,
  formatResidentOptionLabel,
  parseResidentError,
  RESIDENCY_CHANGE_TYPE_OPTIONS,
  RESIDENT_STATUS_META,
} from '../utils/residentError.js';

const TYPES_WITH_TARGET_HOUSEHOLD = new Set(['MOVE_IN', 'TRANSFER']);
const TYPES_CHECKING_CURRENT_HOUSEHOLD_START = new Set(['MOVE_OUT', 'BIRTH', 'HEAD_CHANGE']);

export default function RecordResidencyChangeModal({
  open,
  resident,
  residents,
  households,
  onClose,
  onRecorded,
}) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const watchedResidentId = Form.useWatch('residentId', form);
  const watchedType = Form.useWatch('type', form);
  const watchedToHouseholdId = Form.useWatch('toHouseholdId', form);

  const needsTargetHousehold = TYPES_WITH_TARGET_HOUSEHOLD.has(watchedType);

  const activeResident = useMemo(() => {
    if (resident) {
      return resident;
    }
    if (!watchedResidentId || !Array.isArray(residents)) {
      return null;
    }
    return residents.find((item) => item.id === watchedResidentId) || null;
  }, [resident, watchedResidentId, residents]);

  const residentOptions = useMemo(() => {
    const list = Array.isArray(residents) ? residents : [];
    const options = list.map((item) => ({
      value: item.id,
      label: formatResidentOptionLabel(item),
    }));
    if (resident && !options.some((opt) => opt.value === resident.id)) {
      options.unshift({ value: resident.id, label: formatResidentOptionLabel(resident) });
    }
    return options;
  }, [residents, resident]);

  const activeHouseholds = useMemo(
    () => (Array.isArray(households) ? households.filter((item) => item.status === 'ACTIVE') : []),
    [households],
  );

  const targetHouseholdOptions = useMemo(
    () =>
      activeHouseholds
        .filter((item) => !(watchedType === 'TRANSFER' && activeResident?.householdId === item.id))
        .map((item) => ({ value: item.id, label: formatHouseholdOptionLabel(item) })),
    [activeHouseholds, watchedType, activeResident],
  );

  const currentHousehold = useMemo(() => {
    if (!activeResident?.householdId || !Array.isArray(households)) {
      return null;
    }
    return households.find((item) => item.id === activeResident.householdId) || null;
  }, [activeResident, households]);

  const targetHousehold = useMemo(
    () => activeHouseholds.find((item) => item.id === watchedToHouseholdId) || null,
    [activeHouseholds, watchedToHouseholdId],
  );

  useEffect(() => {
    if (open) {
      form.resetFields();
      form.setFieldsValue({
        residentId: resident ? resident.id : undefined,
        type: resident?.status === 'ACTIVE' ? 'MOVE_OUT' : 'MOVE_IN',
        effectiveDate: dayjs(),
      });
      setErrorMessage(null);
    }
  }, [open, resident, form]);

  function handleTypeChange(nextType) {
    if (!TYPES_WITH_TARGET_HOUSEHOLD.has(nextType)) {
      form.setFieldValue('toHouseholdId', undefined);
      form.setFieldValue('relationshipToHead', undefined);
    }
  }

  async function handleSubmit() {
    try {
      const values = await form.validateFields();
      setSubmitting(true);
      setErrorMessage(null);

      const recorded = await recordResidencyChange({
        residentId: resident ? resident.id : values.residentId,
        type: values.type,
        toHouseholdId: TYPES_WITH_TARGET_HOUSEHOLD.has(values.type) ? values.toHouseholdId : null,
        relationshipToHead: TYPES_WITH_TARGET_HOUSEHOLD.has(values.type)
          ? values.relationshipToHead
          : null,
        effectiveDate: formatIsoDateInput(values.effectiveDate),
        reason: values.reason,
      });
      onRecorded?.(recorded);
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
      title="Ghi nhận biến đổi nhân khẩu"
      open={open}
      onCancel={onClose}
      onOk={handleSubmit}
      okText="Ghi nhận biến đổi"
      cancelText="Hủy"
      confirmLoading={submitting}
      width={600}
    >
      {resident ? (
        <Alert
          type="info"
          showIcon
          style={{ marginBottom: 16 }}
          message={`Nhân khẩu: ${resident.fullName} · Hộ: ${resident.householdCode || '—'} · Trạng thái: ${RESIDENT_STATUS_META[resident.status]?.label || resident.status}`}
        />
      ) : null}

      {errorMessage ? (
        <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} />
      ) : null}

      <Form form={form} name="recordResidencyChangeForm" layout="vertical" autoComplete="off">
        <Form.Item
          name="residentId"
          label="Nhân khẩu"
          rules={[{ required: true, message: 'Vui lòng chọn nhân khẩu.' }]}
        >
          <Select
            disabled={Boolean(resident)}
            showSearch
            optionFilterProp="label"
            filterOption={filterSelectOptionByLabel}
            options={residentOptions}
            placeholder="Tìm theo tên nhân khẩu, mã hộ hoặc mã căn..."
          />
        </Form.Item>

        <Form.Item
          name="type"
          label="Loại biến đổi"
          rules={[{ required: true, message: 'Vui lòng chọn loại biến đổi.' }]}
        >
          <Select options={RESIDENCY_CHANGE_TYPE_OPTIONS} onChange={handleTypeChange} />
        </Form.Item>

        {needsTargetHousehold ? (
          <>
            <Form.Item
              name="toHouseholdId"
              label="Hộ gia đình đích (ACTIVE)"
              rules={[{ required: true, message: 'Vui lòng chọn hộ gia đình đích.' }]}
            >
              <Select
                showSearch
                optionFilterProp="label"
                filterOption={filterSelectOptionByLabel}
                options={targetHouseholdOptions}
                placeholder="Chọn hộ gia đình đích..."
                notFoundContent="Không có hộ đích ACTIVE phù hợp"
              />
            </Form.Item>

            <Form.Item
              name="relationshipToHead"
              label="Quan hệ với chủ hộ mới (tùy chọn)"
              rules={[{ max: 50, message: 'Quan hệ với chủ hộ tối đa 50 ký tự.' }]}
            >
              <Input
                maxLength={50}
                placeholder='Để trống sẽ giữ quan hệ cũ (nếu đang là "Chủ hộ" sẽ tự đổi về "Thành viên")'
              />
            </Form.Item>
          </>
        ) : null}

        <Form.Item
          name="effectiveDate"
          label="Ngày hiệu lực"
          dependencies={['residentId', 'type', 'toHouseholdId']}
          rules={[
            { required: true, message: 'Vui lòng chọn ngày hiệu lực.' },
            {
              validator: (_, value) => {
                if (!value) {
                  return Promise.resolve();
                }
                if (
                  activeResident?.dateOfBirth &&
                  dayjs(value).isBefore(dayjs(activeResident.dateOfBirth), 'day')
                ) {
                  return Promise.reject(
                    new Error(
                      `Ngày hiệu lực không được trước ngày sinh (${activeResident.dateOfBirth}).`,
                    ),
                  );
                }
                if (
                  needsTargetHousehold &&
                  targetHousehold?.startDate &&
                  dayjs(value).isBefore(dayjs(targetHousehold.startDate), 'day')
                ) {
                  return Promise.reject(
                    new Error(
                      `Ngày hiệu lực không được trước ngày bắt đầu của hộ đích (${targetHousehold.startDate}).`,
                    ),
                  );
                }
                if (
                  TYPES_CHECKING_CURRENT_HOUSEHOLD_START.has(watchedType) &&
                  currentHousehold?.startDate &&
                  dayjs(value).isBefore(dayjs(currentHousehold.startDate), 'day')
                ) {
                  return Promise.reject(
                    new Error(
                      `Ngày hiệu lực không được trước ngày bắt đầu của hộ (${currentHousehold.startDate}).`,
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

        <Form.Item
          name="reason"
          label="Lý do / Ghi chú (tùy chọn)"
          rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
        >
          <Input.TextArea rows={2} maxLength={500} placeholder="Nhập lý do biến đổi nhân khẩu..." />
        </Form.Item>
      </Form>
    </Modal>
  );
}
