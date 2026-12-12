import { Alert, Button, DatePicker, Form, Input, Modal, Select, Spin, Typography } from 'antd';
import dayjs from 'dayjs';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { changeHouseholdHead, getHouseholdById } from '../../../api/householdApi.js';
import { formatDate } from '../../../utils/format.js';
import {
  applyHouseholdFormFieldErrors,
  formatIsoDateInput,
  parseHouseholdError,
} from '../utils/householdError.js';

const { Text } = Typography;

export default function ChangeHeadModal({ household, onClose, onSaved }) {
  const [form] = Form.useForm();
  const [detail, setDetail] = useState(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [loadError, setLoadError] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  const open = Boolean(household);
  const householdId = household?.id;

  const fetchMembers = useCallback(async () => {
    if (!householdId) {
      return;
    }
    setLoadingDetail(true);
    setLoadError(null);
    try {
      const data = await getHouseholdById(householdId);
      setDetail(data);
    } catch (error) {
      setLoadError(parseHouseholdError(error).message);
    } finally {
      setLoadingDetail(false);
    }
  }, [householdId]);

  useEffect(() => {
    if (open) {
      setSubmitError(null);
      form.resetFields();
      fetchMembers();
    } else {
      setDetail(null);
      setLoadError(null);
      setSubmitError(null);
    }
  }, [fetchMembers, form, open]);

  const candidateOptions = useMemo(() => {
    const members = Array.isArray(detail?.members) ? detail.members : [];
    return members
      .filter((m) => !m.deleted && m.status === 'ACTIVE' && m.id !== detail?.headResidentId)
      .map((m) => ({
        value: m.id,
        label: `${m.fullName} — ${m.relationshipToHead || 'Thành viên'} (#${m.id})`,
      }));
  }, [detail]);

  const effectiveStartDate = detail?.startDate || household?.startDate;

  const handleCancel = () => {
    if (!submitting) {
      setSubmitError(null);
      onClose();
    }
  };

  const handleFinish = async (values) => {
    if (!householdId) {
      return;
    }
    setSubmitError(null);
    setSubmitting(true);
    try {
      const updated = await changeHouseholdHead(householdId, {
        headResidentId: values.headResidentId,
        effectiveDate: formatIsoDateInput(values.effectiveDate),
        reason: values.reason,
      });
      onSaved(updated);
    } catch (error) {
      const parsed = parseHouseholdError(error);
      setSubmitError(parsed.message);
      applyHouseholdFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title={`Đổi chủ hộ — ${household?.code || ''}`}
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText="Xác nhận đổi chủ hộ"
      cancelText="Hủy"
      confirmLoading={submitting}
      okButtonProps={{ disabled: loadingDetail || Boolean(loadError) || candidateOptions.length === 0 }}
    >
      {loadingDetail ? (
        <Spin tip="Đang tải danh sách thành viên hộ gia đình...">
          <div style={{ minHeight: 140 }} />
        </Spin>
      ) : loadError ? (
        <Alert
          type="error"
          showIcon
          message={loadError}
          action={
            <Button size="small" onClick={fetchMembers}>
              Thử lại
            </Button>
          }
        />
      ) : (
        <>
          <div style={{ marginBottom: 14 }}>
            <Text>Chủ hộ hiện tại: </Text>
            <Text strong>{detail?.headResidentName || household?.headResidentName || '—'}</Text>
            <Text type="secondary"> · Ngày bắt đầu hộ: {formatDate(effectiveStartDate)}</Text>
          </div>

          {candidateOptions.length === 0 ? (
            <Alert
              type="warning"
              showIcon
              message="Hộ gia đình hiện chưa có thành viên Đang cư trú (ACTIVE) nào khác ngoài chủ hộ hiện tại để chuyển quyền chủ hộ."
            />
          ) : (
            <>
              {submitError ? (
                <Alert type="error" showIcon message={submitError} style={{ marginBottom: 16 }} />
              ) : null}

              <Form
                form={form}
                name="changeHeadForm"
                layout="vertical"
                onFinish={handleFinish}
                requiredMark={false}
              >
                <Form.Item
                  name="headResidentId"
                  label="Chủ hộ mới"
                  rules={[{ required: true, message: 'Vui lòng chọn chủ hộ mới.' }]}
                >
                  <Select
                    placeholder="Chọn thành viên đang cư trú trong hộ"
                    options={candidateOptions}
                  />
                </Form.Item>

                <Form.Item
                  name="effectiveDate"
                  label="Ngày hiệu lực"
                  rules={[
                    { required: true, message: 'Vui lòng chọn ngày hiệu lực.' },
                    {
                      validator(_, value) {
                        if (!value || !effectiveStartDate) {
                          return Promise.resolve();
                        }
                        if (dayjs(value).isBefore(dayjs(effectiveStartDate), 'day')) {
                          return Promise.reject(
                            new Error('Ngày hiệu lực không được nhỏ hơn ngày bắt đầu của hộ.'),
                          );
                        }
                        return Promise.resolve();
                      },
                    },
                  ]}
                >
                  <DatePicker
                    format="YYYY-MM-DD"
                    placeholder="YYYY-MM-DD"
                    style={{ width: '100%' }}
                  />
                </Form.Item>

                <Form.Item
                  name="reason"
                  label="Lý do đổi chủ hộ (tùy chọn)"
                  rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
                >
                  <Input.TextArea
                    rows={2}
                    maxLength={500}
                    placeholder="Nhập lý do ghi nhận vào lịch sử biến đổi nhân khẩu (nếu có)"
                  />
                </Form.Item>
              </Form>
            </>
          )}
        </>
      )}
    </Modal>
  );
}
