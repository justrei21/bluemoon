import { MailOutlined, UserOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, Typography } from 'antd';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { requestPasswordReset } from '../../../api/passwordResetApi.js';
import { passwordResetErrorMessage } from '../utils/passwordResetError.js';

const { Title, Paragraph } = Typography;

/** Màn hình công khai: nhập tên đăng nhập để nhận OTP qua email đã đăng ký. */
export default function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);
  const [sentTo, setSentTo] = useState(null);

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      await requestPasswordReset(values);
      setSentTo(values.username.trim());
    } catch (error) {
      setErrorMessage(passwordResetErrorMessage(error, 'Không thể gửi yêu cầu. Vui lòng thử lại.'));
    } finally {
      setSubmitting(false);
    }
  };

  if (sentTo) {
    return (
      <div>
        <Title level={4} style={{ textAlign: 'center', marginTop: 0 }}>
          Kiểm tra email của bạn
        </Title>
        <Alert
          type="success"
          showIcon
          style={{ marginBottom: 16 }}
          message="Nếu tài khoản tồn tại và đang hoạt động, mã OTP đã được gửi tới email đăng ký."
          description="Mã có hiệu lực 5 phút và chỉ dùng được một lần."
        />
        <Button type="primary" block onClick={() => navigate('/reset-password', { state: { username: sentTo } })}>
          Nhập mã OTP
        </Button>
      </div>
    );
  }

  return (
    <div>
      <Title level={4} style={{ textAlign: 'center', marginTop: 0, marginBottom: 8 }}>
        Quên mật khẩu
      </Title>
      <Paragraph type="secondary" style={{ textAlign: 'center' }}>
        Nhập tên đăng nhập, hệ thống sẽ gửi mã OTP tới email bạn đã đăng ký.
      </Paragraph>
      {errorMessage ? <Alert type="error" showIcon message={errorMessage} style={{ marginBottom: 16 }} /> : null}
      <Form layout="vertical" onFinish={handleFinish} requiredMark={false} autoComplete="off">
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
          name="email"
          label="Email đăng ký (không bắt buộc)"
          rules={[{ type: 'email', message: 'Email không hợp lệ.' }, { max: 254 }]}
        >
          <Input prefix={<MailOutlined />} placeholder="Để trống nếu không nhớ" autoComplete="email" />
        </Form.Item>
        <Form.Item style={{ marginBottom: 8 }}>
          <Button type="primary" htmlType="submit" loading={submitting} block>
            Gửi mã OTP
          </Button>
        </Form.Item>
      </Form>
      <div style={{ textAlign: 'center' }}>
        <Link to="/reset-password">Đã có mã OTP?</Link>
      </div>
    </div>
  );
}
