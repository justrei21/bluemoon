import { LockOutlined, UserOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, Typography } from 'antd';
import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { login } from '../../../api/authApi.js';
import { getAuthSession, setAuthSession } from '../../../utils/authStorage.js';
import {
  applyFormFieldErrors,
  getDefaultHomePath,
  parseAuthApiError,
  resolvePostLoginPath,
} from '../utils/authError.js';

const { Title } = Typography;

export default function LoginPage() {
  const [form] = Form.useForm();
  const navigate = useNavigate();
  const location = useLocation();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const existingSession = getAuthSession();
  if (existingSession) {
    return <Navigate to={getDefaultHomePath(existingSession.role)} replace />;
  }

  const notice =
    typeof location.state?.notice === 'string' && location.state.notice.trim()
      ? location.state.notice
      : null;

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      const data = await login({
        username: values.username,
        password: values.password,
      });

      const accessToken = data?.accessToken;
      if (!accessToken) {
        setErrorMessage('Phản hồi đăng nhập không hợp lệ. Vui lòng thử lại.');
        return;
      }

      const user = data?.user ?? null;
      setAuthSession(accessToken, user);
      const role = user?.role || getAuthSession()?.role;
      const targetPath = resolvePostLoginPath(location.state?.from, role);
      navigate(targetPath, { replace: true });
    } catch (error) {
      const parsed = parseAuthApiError(error, 'login');
      setErrorMessage(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div>
      <Title level={4} style={{ textAlign: 'center', marginTop: 0, marginBottom: 16 }}>
        Đăng nhập
      </Title>

      {notice ? (
        <Alert
          type="success"
          showIcon
          message={notice}
          style={{ marginBottom: 16 }}
        />
      ) : null}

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
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập tên đăng nhập.' },
            { max: 50, message: 'Tên đăng nhập tối đa 50 ký tự.' },
          ]}
        >
          <Input
            prefix={<UserOutlined />}
            placeholder="Nhập tên đăng nhập"
            autoComplete="username"
          />
        </Form.Item>

        <Form.Item
          name="password"
          label="Mật khẩu"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập mật khẩu.' },
            { max: 100, message: 'Mật khẩu tối đa 100 ký tự.' },
          ]}
        >
          <Input.Password
            prefix={<LockOutlined />}
            placeholder="Nhập mật khẩu"
            autoComplete="current-password"
          />
        </Form.Item>

        <div style={{ textAlign: 'right', marginTop: -8, marginBottom: 16 }}>
          <Link to="/forgot-password">Quên mật khẩu?</Link>
        </div>

        <Form.Item style={{ marginBottom: 0 }}>
          <Button type="primary" htmlType="submit" loading={submitting} block>
            Đăng nhập
          </Button>
        </Form.Item>
      </Form>
    </div>
  );
}
