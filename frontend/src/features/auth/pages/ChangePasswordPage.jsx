import { LockOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Form, Input, Typography } from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { changePassword } from '../../../api/authApi.js';
import { clearAuthSession } from '../../../utils/authStorage.js';
import { applyFormFieldErrors, parseAuthApiError } from '../utils/authError.js';

const { Paragraph } = Typography;

export default function ChangePasswordPage() {
  const [form] = Form.useForm();
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const handleFinish = async (values) => {
    setErrorMessage(null);
    setSubmitting(true);
    try {
      await changePassword({
        oldPassword: values.oldPassword,
        newPassword: values.newPassword,
      });
      clearAuthSession();
      navigate('/login', {
        replace: true,
        state: {
          notice: 'Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.',
        },
      });
    } catch (error) {
      const parsed = parseAuthApiError(error, 'changePassword');
      setErrorMessage(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Card title="Đổi mật khẩu">
      <Paragraph type="secondary">
        Sau khi đổi mật khẩu thành công, toàn bộ phiên đăng nhập cũ sẽ bị vô hiệu hóa và bạn cần
        đăng nhập lại bằng mật khẩu mới.
      </Paragraph>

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
        style={{ maxWidth: 460 }}
        autoComplete="off"
      >
        <Form.Item
          name="oldPassword"
          label="Mật khẩu hiện tại"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập mật khẩu hiện tại.' },
            { max: 100, message: 'Mật khẩu hiện tại tối đa 100 ký tự.' },
          ]}
        >
          <Input.Password
            prefix={<LockOutlined />}
            placeholder="Nhập mật khẩu hiện tại"
            autoComplete="current-password"
          />
        </Form.Item>

        <Form.Item
          name="newPassword"
          label="Mật khẩu mới"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập mật khẩu mới.' },
            { min: 8, max: 72, message: 'Mật khẩu mới phải từ 8 đến 72 ký tự.' },
          ]}
        >
          <Input.Password
            prefix={<LockOutlined />}
            placeholder="Nhập mật khẩu mới (tối thiểu 8 ký tự)"
            autoComplete="new-password"
          />
        </Form.Item>

        <Form.Item
          name="confirmNewPassword"
          label="Xác nhận mật khẩu mới"
          dependencies={['newPassword']}
          rules={[
            { required: true, message: 'Vui lòng xác nhận mật khẩu mới.' },
            ({ getFieldValue }) => ({
              validator(_, value) {
                if (!value || getFieldValue('newPassword') === value) {
                  return Promise.resolve();
                }
                return Promise.reject(new Error('Mật khẩu xác nhận không khớp.'));
              },
            }),
          ]}
        >
          <Input.Password
            prefix={<LockOutlined />}
            placeholder="Nhập lại mật khẩu mới"
            autoComplete="new-password"
          />
        </Form.Item>

        <Form.Item style={{ marginBottom: 0 }}>
          <Button type="primary" htmlType="submit" loading={submitting}>
            Cập nhật mật khẩu
          </Button>
        </Form.Item>
      </Form>
    </Card>
  );
}
