import { Form, Input, InputNumber, Modal, message } from 'antd';
import dayjs from 'dayjs';
import { useState } from 'react';
import {
  createAdminNotification,
  sendBillingMonthlyNotification,
} from '../../../api/notificationApi.js';

export function CreateGeneralNotificationModal({ open, onClose, onSuccess }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);

  const handleOk = async () => {
    const values = await form.validateFields();
    setSubmitting(true);
    try {
      await createAdminNotification({
        title: values.title,
        content: values.content,
      });
      message.success('Đã gửi thông báo chung tới cư dân');
      form.resetFields();
      onSuccess();
    } catch (err) {
      message.error(err?.response?.data?.error?.message || 'Lỗi gửi thông báo chung');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Gửi thông báo chung"
      open={open}
      onOk={handleOk}
      onCancel={() => {
        form.resetFields();
        onClose();
      }}
      okText="Gửi thông báo"
      cancelText="Hủy"
      confirmLoading={submitting}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" id="generalNotificationForm">
        <Form.Item
          name="title"
          label="Tiêu đề"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập tiêu đề' },
            { max: 200, message: 'Tiêu đề tối đa 200 ký tự' },
          ]}
        >
          <Input placeholder="Ví dụ: Thông báo bảo trì hệ thống điện" maxLength={200} />
        </Form.Item>
        <Form.Item
          name="content"
          label="Nội dung"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập nội dung' },
            { max: 5000, message: 'Nội dung tối đa 5000 ký tự' },
          ]}
        >
          <Input.TextArea rows={4} placeholder="Nhập nội dung gửi tới cư dân..." maxLength={5000} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

export function SendBillingMonthlyModal({ open, onClose, onSuccess }) {
  const [form] = Form.useForm();
  const [submitting, setSubmitting] = useState(false);
  const now = dayjs();

  const handleOk = async () => {
    const values = await form.validateFields();
    setSubmitting(true);
    try {
      await sendBillingMonthlyNotification({
        year: values.year,
        month: values.month,
        title: values.title,
        content: values.content,
      });
      message.success('Đã gửi thông báo thu phí tháng');
      form.resetFields();
      onSuccess();
    } catch (err) {
      message.error(err?.response?.data?.error?.message || 'Lỗi gửi thông báo thu phí tháng');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal
      title="Gửi thông báo thu phí tháng"
      open={open}
      onOk={handleOk}
      onCancel={() => {
        form.resetFields();
        onClose();
      }}
      okText="Gửi thông báo thu phí"
      cancelText="Hủy"
      confirmLoading={submitting}
      destroyOnHidden
    >
      <Form
        form={form}
        layout="vertical"
        id="billingMonthlyNotificationForm"
        initialValues={{ year: now.year(), month: now.month() + 1 }}
      >
        <Form.Item
          name="month"
          label="Tháng"
          rules={[{ required: true, message: 'Vui lòng nhập tháng (1–12)' }]}
        >
          <InputNumber min={1} max={12} style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item
          name="year"
          label="Năm"
          rules={[{ required: true, message: 'Vui lòng nhập năm (2000–2100)' }]}
        >
          <InputNumber min={2000} max={2100} style={{ width: '100%' }} />
        </Form.Item>
        <Form.Item
          name="title"
          label="Tiêu đề tùy chỉnh (để trống để dùng mẫu mặc định)"
          rules={[{ max: 200, message: 'Tiêu đề tối đa 200 ký tự' }]}
        >
          <Input placeholder="Thông báo thu phí tháng..." maxLength={200} />
        </Form.Item>
        <Form.Item
          name="content"
          label="Nội dung tùy chỉnh (để trống để dùng mẫu mặc định)"
          rules={[{ max: 5000, message: 'Nội dung tối đa 5000 ký tự' }]}
        >
          <Input.TextArea rows={3} placeholder="Nội dung nhắc đóng phí..." maxLength={5000} />
        </Form.Item>
      </Form>
    </Modal>
  );
}
