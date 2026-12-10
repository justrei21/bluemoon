import {
  IdcardOutlined,
  LockOutlined,
  MailOutlined,
  PhoneOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { Alert, Button, Form, Input, Result, Typography } from 'antd';
import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { register } from '../../../api/authApi.js';
import { getAuthSession } from '../../../utils/authStorage.js';
import {
  applyFormFieldErrors,
  getDefaultHomePath,
  parseAuthApiError,
} from '../utils/authError.js';

const { Title } = Typography;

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

export default function RegisterPage() {
  const [form] = Form.useForm();
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [createdAccount, setCreatedAccount] = useState(null);

  const existingSession = getAuthSession();
  if (existingSession) {
    return <Navigate to={getDefaultHomePath(existingSession.role)} replace />;
  }

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      const created = await register({
        username: values.username,
        password: values.password,
        fullName: values.fullName,
        email: values.email,
        phone: values.phone,
      });
      setCreatedAccount(created || { username: values.username.trim(), status: 'PENDING' });
    } catch (error) {
      const parsed = parseAuthApiError(error, 'register');
      setErrorMessage(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  if (createdAccount) {
    return (
      <Result
        status="success"
        title="Đăng ký tài khoản thành công"
        subTitle={`Tài khoản "${createdAccount.username}" đang ở trạng thái chờ Ban quản trị duyệt (PENDING). Bạn sẽ có thể đăng nhập sau khi được phê duyệt.`}
        extra={
          <Button type="primary" onClick={() => navigate('/login', { replace: true })}>
            Quay lại đăng nhập
          </Button>
        }
      />
    );
  }

  return (
    <div>
      <Title level={4} style={{ textAlign: 'center', marginTop: 0, marginBottom: 16 }}>
        Đăng ký tài khoản cư dân
      </Title>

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
          <Input prefix={<UserOutlined />} placeholder="Nhập tên đăng nhập (3–50 ký tự)" />
        </Form.Item>

        <Form.Item
          name="fullName"
          label="Họ và tên"
          rules={[createTrimmedLengthRule(1, 150, 'Họ và tên')]}
        >
          <Input prefix={<IdcardOutlined />} placeholder="Nhập họ và tên" />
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
          <Input prefix={<MailOutlined />} placeholder="Nhập địa chỉ email" />
        </Form.Item>

        <Form.Item
          name="phone"
          label="Số điện thoại"
          rules={[createTrimmedLengthRule(8, 20, 'Số điện thoại')]}
        >
          <Input prefix={<PhoneOutlined />} placeholder="Nhập số điện thoại (8–20 ký tự)" />
        </Form.Item>

        <Form.Item
          name="password"
          label="Mật khẩu"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập mật khẩu.' },
            { min: 8, max: 72, message: 'Mật khẩu phải từ 8 đến 72 ký tự.' },
          ]}
        >
          <Input.Password
            prefix={<LockOutlined />}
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
            prefix={<LockOutlined />}
            placeholder="Nhập lại mật khẩu"
            autoComplete="new-password"
          />
        </Form.Item>

        <Form.Item style={{ marginBottom: 0 }}>
          <Button type="primary" htmlType="submit" loading={submitting} block>
            Đăng ký
          </Button>
        </Form.Item>
      </Form>
    </div>
  );
}
