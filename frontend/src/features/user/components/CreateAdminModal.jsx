import { Alert, Form, Input, Modal } from 'antd';
import { useEffect, useState } from 'react';
import { createAdmin } from '../../../api/userApi.js';
import { applyFormFieldErrors, parseAdminUserError } from '../utils/adminUserError.js';

function createTrimmedLengthRule(min, max, label) {
  return {
    validator(_, value) {
      const trimmed = typeof value === 'string' ? value.trim() : '';
      if (!trimmed) {
        return Promise.reject(new Error(`Vui lòng nhập ${label.toLowerCase()}.`));
      }
      if (trimmed.length < min || trimmed.length > max) {
        return Promise.reject(new Error(`${label} phải từ ${min} đến ${max} ký tự.`));
      }
      return Promise.resolve();
    },
  };
}

export default function CreateAdminModal({ open, onClose, onCreated }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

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
    setErrorMessage(null);
    setSubmitting(true);
    try {
      const created = await createAdmin({
        username: values.username,
        password: values.password,
        fullName: values.fullName,
        email: values.email,
        phone: values.phone,
      });
      onCreated(created);
    } catch (error) {
      const parsed = parseAdminUserError(error);
      setErrorMessage(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Tạo tài khoản Quản trị (ADMIN)"
      open={open}
      onOk={() => form.submit()}
      onCancel={handleCancel}
      okText="Tạo tài khoản"
      cancelText="Hủy"
      confirmLoading={submitting}
    >
      {errorMessage ? (
        <Alert
          type="error"
          showIcon
          message={errorMessage}
          style={{ marginBottom: 16 }}
        />
      ) : null}

      <Form
        form={form}
        layout="vertical"
        onFinish={handleFinish}
        requiredMark={false}
        autoComplete="off"
      >
        <Form.Item
          name="username"
          label="Tên đăng nhập"
          rules={[createTrimmedLengthRule(3, 50, 'Tên đăng nhập')]}
        >
          <Input placeholder="Nhập tên đăng nhập (3–50 ký tự)" />
        </Form.Item>

        <Form.Item
          name="fullName"
          label="Họ và tên"
          rules={[createTrimmedLengthRule(1, 150, 'Họ và tên')]}
        >
          <Input placeholder="Nhập họ và tên" />
        </Form.Item>

        <Form.Item
          name="email"
          label="Email"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập email.' },
            { type: 'email', message: 'Email không đúng định dạng.' },
            { max: 254, message: 'Email tối đa 254 ký tự.' },
          ]}
        >
          <Input placeholder="Nhập địa chỉ email" />
        </Form.Item>

        <Form.Item
          name="phone"
          label="Số điện thoại"
          rules={[createTrimmedLengthRule(8, 20, 'Số điện thoại')]}
        >
          <Input placeholder="Nhập số điện thoại (8–20 ký tự)" />
        </Form.Item>

        <Form.Item
          name="password"
          label="Mật khẩu khởi tạo"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập mật khẩu.' },
            { min: 8, max: 72, message: 'Mật khẩu phải từ 8 đến 72 ký tự.' },
          ]}
        >
          <Input.Password
            placeholder="Nhập mật khẩu (tối thiểu 8 ký tự)"
            autoComplete="new-password"
          />
        </Form.Item>

        <Form.Item
          name="confirmPassword"
          label="Xác nhận mật khẩu"
          dependencies={['password']}
          rules={[
            { required: true, message: 'Vui lòng xác nhận mật khẩu.' },
            ({ getFieldValue }) => ({
              validator(_, value) {
                if (!value || getFieldValue('password') === value) {
                  return Promise.resolve();
                }
                return Promise.reject(new Error('Mật khẩu xác nhận không khớp.'));
              },
            }),
          ]}
        >
          <Input.Password
            placeholder="Nhập lại mật khẩu"
            autoComplete="new-password"
          />
        </Form.Item>
      </Form>
    </Modal>
  );
}
