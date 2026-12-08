import {
  Alert,
  Button,
  Card,
  Descriptions,
  Form,
  Input,
  Space,
  Spin,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useState } from 'react';
import { getMe, updateMe } from '../../../api/authApi.js';
import { getAccessToken, setAuthSession } from '../../../utils/authStorage.js';
import { formatDateTime } from '../../../utils/format.js';
import { applyFormFieldErrors, parseAuthApiError } from '../utils/authError.js';

const { Text } = Typography;

const STATUS_TAG_META = {
  ACTIVE: { color: 'green', label: 'Đang hoạt động (ACTIVE)' },
  PENDING: { color: 'gold', label: 'Chờ duyệt (PENDING)' },
  LOCKED: { color: 'red', label: 'Đã khóa (LOCKED)' },
  REJECTED: { color: 'default', label: 'Từ chối (REJECTED)' },
};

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

function renderResidencyInfo(profile) {
  const hasAnyLink =
    profile.residentId !== null && profile.residentId !== undefined
      ? true
      : profile.householdId !== null && profile.householdId !== undefined
        ? true
        : Boolean(profile.apartmentCode);

  if (!hasAnyLink) {
    return <Text type="secondary">Chưa liên kết căn hộ / nhân khẩu</Text>;
  }

  return (
    <Space wrap>
      {profile.apartmentCode ? <Tag color="geekblue">Căn hộ: {profile.apartmentCode}</Tag> : null}
      {profile.householdId != null ? <Tag>Hộ #{profile.householdId}</Tag> : null}
      {profile.residentId != null ? <Tag>Nhân khẩu #{profile.residentId}</Tag> : null}
    </Space>
  );
}

export default function ProfilePage() {
  const [form] = Form.useForm();
  const [profile, setProfile] = useState(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const [saveSuccess, setSaveSuccess] = useState(null);

  const loadProfile = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const data = await getMe();
      setProfile(data);
    } catch (error) {
      const parsed = parseAuthApiError(error, 'profile');
      setLoadError(parsed.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  useEffect(() => {
    if (!loading && profile) {
      form.setFieldsValue({
        fullName: profile.fullName ?? '',
        email: profile.email ?? '',
        phone: profile.phone ?? '',
      });
    }
  }, [form, loading, profile]);

  const handleFinish = async (values) => {
    setSaveError(null);
    setSaveSuccess(null);
    setSaving(true);
    try {
      const updated = await updateMe({
        fullName: values.fullName,
        email: values.email,
        phone: values.phone,
      });
      setProfile(updated);
      const token = getAccessToken();
      if (token) {
        setAuthSession(token, updated);
      }
      setSaveSuccess('Cập nhật hồ sơ cá nhân thành công.');
    } catch (error) {
      const parsed = parseAuthApiError(error, 'profile');
      setSaveError(parsed.message);
      applyFormFieldErrors(form, parsed.fieldErrors);
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <Card title="Hồ sơ cá nhân">
        <Spin tip="Đang tải hồ sơ cá nhân...">
          <div style={{ minHeight: 140 }} />
        </Spin>
      </Card>
    );
  }

  if (loadError || !profile) {
    return (
      <Card title="Hồ sơ cá nhân">
        <Alert
          type="error"
          showIcon
          message={loadError || 'Không thể tải thông tin hồ sơ cá nhân.'}
          action={
            <Button size="small" onClick={loadProfile}>
              Thử lại
            </Button>
          }
        />
      </Card>
    );
  }

  const statusMeta = STATUS_TAG_META[profile.status] || {
    color: 'default',
    label: profile.status || '—',
  };

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Card title="Thông tin tài khoản">
        <Descriptions bordered column={{ xs: 1, sm: 2 }} size="middle">
          <Descriptions.Item label="Tên đăng nhập">{profile.username}</Descriptions.Item>
          <Descriptions.Item label="Vai trò">
            <Tag color={profile.role === 'ADMIN' ? 'blue' : 'green'}>
              {profile.role === 'ADMIN' ? 'Ban quản trị (ADMIN)' : 'Cư dân (USER)'}
            </Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Trạng thái">
            <Tag color={statusMeta.color}>{statusMeta.label}</Tag>
          </Descriptions.Item>
          <Descriptions.Item label="Thông tin cư trú">
            {renderResidencyInfo(profile)}
          </Descriptions.Item>
          <Descriptions.Item label="Ngày tạo">
            {formatDateTime(profile.createdAt)}
          </Descriptions.Item>
          <Descriptions.Item label="Cập nhật gần nhất">
            {formatDateTime(profile.updatedAt)}
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <Card title="Cập nhật thông tin liên hệ">
        {saveSuccess ? (
          <Alert
            type="success"
            showIcon
            message={saveSuccess}
            style={{ marginBottom: 16 }}
          />
        ) : null}

        {saveError ? (
          <Alert
            type="error"
            showIcon
            message={saveError}
            style={{ marginBottom: 16 }}
          />
        ) : null}

        <Form
          form={form}
          layout="vertical"
          onFinish={handleFinish}
          requiredMark={false}
          style={{ maxWidth: 520 }}
        >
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

          <Form.Item style={{ marginBottom: 0 }}>
            <Button type="primary" htmlType="submit" loading={saving}>
              Lưu thay đổi
            </Button>
          </Form.Item>
        </Form>
      </Card>
    </Space>
  );
}
