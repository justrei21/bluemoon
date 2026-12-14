import { KeyOutlined, LockOutlined, UserOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, Typography } from 'antd';
import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { resetPassword } from '../../../api/passwordResetApi.js';
import { passwordResetErrorMessage } from '../utils/passwordResetError.js';

const { Title } = Typography;

/** Màn hình công khai: nhập OTP + mật khẩu mới; thành công thì quay về đăng nhập. */
export default function ResetPasswordPage() {
  const [form] = Form.useForm();
  const navigate = useNavigate();
  const location = useLocation();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const initialUsername = typeof location.state?.username === 'string' ? location.state.username : '';

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      await resetPassword({ username: values.username, otp: values.otp, newPassword: values.newPassword });
      navigate('/login', {
        replace: true,
        state: { notice: 'Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới.' },
      });
    } catch (error) {
      setErrorMessage(passwordResetErrorMessage(error, 'Không thể đặt lại mật khẩu. Vui lòng thử lại.'));
      form.setFieldsValue({ otp: '' });
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <Title level={4} style={{ textAlign: 'center', marginTop: 0, marginBottom: 16 }}>
        Đặt lại mật khẩu
      </Title>
      {errorMessage ? <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} /> : null}
      <Form
        form={form}
        layout="vertical"
        onFinish={handleFinish}
        requiredMark={false}
        autoComplete="off"
        initialValues={{ username: initialUsername }}
      >
        <Form.Item
          name="username"
          label="Tên đăng nhập"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập tên đăng nhập.' },
            { max: 50, message: 'Tên đăng nhập tối đa 50 ký tự.' },
          ]}
        >
          <Input prefix={<UserOutlined />} placeholder="Nhập tên đăng nhập" autoComplete="username" />
        </Form.Item>
        <Form.Item
          name="otp"
          label="Mã OTP (6 chữ số)"
          rules={[
            { required: true, message: 'Vui lòng nhập mã OTP.' },
            { pattern: /^\d{6}$/, message: 'Mã OTP gồm đúng 6 chữ số.' },
          ]}
        >
          <Input prefix={<KeyOutlined />} placeholder="Nhập mã trong email" maxLength={6} inputMode="numeric" />
        </Form.Item>
        <Form.Item
          name="newPassword"
          label="Mật khẩu mới"
          rules={[
            { required: true, message: 'Vui lòng nhập mật khẩu mới.' },
            { min: 8, message: 'Mật khẩu tối thiểu 8 ký tự.' },
            { max: 72, message: 'Mật khẩu tối đa 72 ký tự.' },
          ]}
          hasFeedback
        >
          <Input.Password prefix={<LockOutlined />} placeholder="Tối thiểu 8 ký tự" autoComplete="new-password" />
        </Form.Item>
        <Form.Item
          name="confirmPassword"
          label="Xác nhận mật khẩu mới"
          dependencies={['newPassword']}
          hasFeedback
          rules={[
            { required: true, message: 'Vui lòng nhập lại mật khẩu mới.' },
            ({ getFieldValue }) => ({
              validator: (_, value) =>
                !value || getFieldValue('newPassword') === value
                  ? Promise.resolve()
                  : Promise.reject(new Error('Mật khẩu xác nhận không khớp.')),
            }),
          ]}
        >
          <Input.Password prefix={<LockOutlined />} placeholder="Nhập lại mật khẩu mới" autoComplete="new-password" />
        </Form.Item>
        <Form.Item style={{ marginBottom: 8 }}>
          <Button type="primary" htmlType="submit" loading={submitting} block>
            Đặt lại mật khẩu
          </Button>
        </Form.Item>
      </Form>
      <div style={{ textAlign: 'center' }}>
        <Link to="/forgot-password">Gửi lại mã OTP</Link>
      </div>
    </div>
  );
}
