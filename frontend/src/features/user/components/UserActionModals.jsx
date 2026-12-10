import { Alert, Form, Input, InputNumber, Modal, Typography } from 'antd';
import { useEffect, useState } from 'react';
import { approveUser, linkResident, lockUser, rejectUser } from '../../../api/userApi.js';
import { applyFormFieldErrors, parseAdminUserError } from '../utils/adminUserError.js';

const { Paragraph, Text } = Typography;

const MODAL_CONFIG = {
  approve: {
    title: 'Duyệt tài khoản cư dân',
    okText: 'Duyệt tài khoản',
    okDanger: false,
  },
  reject: {
    title: 'Từ chối đăng ký tài khoản',
    okText: 'Xác nhận từ chối',
    okDanger: true,
  },
  link: {
    title: 'Liên kết nhân khẩu với tài khoản',
    okText: 'Lưu liên kết',
    okDanger: false,
  },
  lock: {
    title: 'Khóa tài khoản',
    okText: 'Khóa tài khoản',
    okDanger: true,
  },
};

function createPositiveIntRule(required) {
  return {
    validator(_, value) {
      if (value === null || value === undefined || String(value).trim() === '') {
        return required
          ? Promise.reject(new Error('Vui lòng nhập ID nhân khẩu.'))
          : Promise.resolve();
      }
      const numeric = Number(value);
      if (!Number.isInteger(numeric) || numeric < 1) {
        return Promise.reject(new Error('ID nhân khẩu phải là số nguyên dương (>= 1).'));
      }
      return Promise.resolve();
    },
  };
}

export default function UserActionModals({ actionState, onClose, onCompleted }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const mode = actionState?.mode ?? null;
  const targetUser = actionState?.user ?? null;
  const open = Boolean(mode && targetUser && MODAL_CONFIG[mode]);
  const config = mode ? MODAL_CONFIG[mode] : null;

  useEffect(() => {
    if (open) {
      setErrorMessage(null);
      form.resetFields();
    }
  }, [form, open, mode, targetUser?.id]);

  const handleCancel = () => {
    if (!submitting) {
      setErrorMessage(null);
      onClose();
    }
  };

  const handleFinish = async (values) => {
    if (!targetUser || !mode) {
      return;
    }
    setErrorMessage(null);
    setSubmitting(true);
    try {
      let updated = null;
      if (mode === 'approve') {
        updated = await approveUser(targetUser.id, values.residentId);
      } else if (mode === 'reject') {
        updated = await rejectUser(targetUser.id, values.reason);
      } else if (mode === 'link') {
        updated = await linkResident(targetUser.id, values.residentId);
      } else if (mode === 'lock') {
        updated = await lockUser(targetUser.id, values.reason);
      }
      onCompleted(mode, updated);
    } catch (error) {
      const parsed = parseAdminUserError(error);
      setErrorMessage(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  const showResidentField = mode === 'approve' || mode === 'link';
  const showReasonField = mode === 'reject' || mode === 'lock';

  return (
    <Modal
      title={config?.title || 'Thao tác tài khoản'}
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText={config?.okText || 'Xác nhận'}
      okButtonProps={{ danger: Boolean(config?.okDanger) }}
      cancelText="Hủy"
      confirmLoading={submitting}
    >
      {targetUser ? (
        <Paragraph style={{ marginBottom: 12 }}>
          Tài khoản: <Text strong>{targetUser.username}</Text> ({targetUser.fullName})
          {mode === 'link' && targetUser.residentId != null ? (
            <>
              {' '}
              — Hiện đang gắn nhân khẩu <Text code>#{targetUser.residentId}</Text>
            </>
          ) : null}
        </Paragraph>
      ) : null}

      {mode === 'lock' ? (
        <Paragraph type="secondary" style={{ marginBottom: 12 }}>
          Khi khóa tài khoản, toàn bộ phiên đăng nhập hiện tại của tài khoản này sẽ bị vô hiệu hóa
          ngay lập tức.
        </Paragraph>
      ) : null}

      {errorMessage ? (
        <Alert
          type="error"
          showIcon
          message={errorMessage}
          style={{ marginBottom: 16 }}
        />
      ) : null}

      <Form form={form} layout="vertical" onFinish={handleFinish} requiredMark={false}>
        {showResidentField ? (
          <Form.Item
            name="residentId"
            label={
              mode === 'link'
                ? 'ID nhân khẩu liên kết (bắt buộc)'
                : 'ID nhân khẩu liên kết (tùy chọn)'
            }
            rules={[createPositiveIntRule(mode === 'link')]}
          >
            <InputNumber
              style={{ width: '100%' }}
              min={1}
              precision={0}
              step={1}
              placeholder="Nhập ID nhân khẩu (số nguyên dương >= 1)"
            />
          </Form.Item>
        ) : null}

        {showReasonField ? (
          <Form.Item
            name="reason"
            label="Lý do (tùy chọn)"
            rules={[{ max: 500, message: 'Lý do tối đa 500 ký tự.' }]}
          >
            <Input.TextArea
              rows={3}
              maxLength={500}
              showCount
              placeholder="Nhập lý do ghi nhận vào nhật ký hệ thống (nếu có)"
            />
          </Form.Item>
        ) : null}
      </Form>
    </Modal>
  );
}
