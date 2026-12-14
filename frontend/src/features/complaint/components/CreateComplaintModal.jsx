import { useEffect } from 'react';
import { Form, Input, Modal, Select } from 'antd';
import { CATEGORY_OPTIONS } from '../complaintMeta.js';

export default function CreateComplaintModal({ open, submitting, onCancel, onSubmit }) {
  const [form] = Form.useForm();

  useEffect(() => {
    if (open) {
      form.resetFields();
    }
  }, [open, form]);

  const handleOk = async () => {
    let values;
    try {
      values = await form.validateFields();
    } catch {
      return; // lỗi hiển thị ngay dưới trường nhập
    }
    onSubmit(values);
  };

  return (
    <Modal
      title="Gửi phản ánh mới"
      open={open}
      okText="Gửi phản ánh"
      cancelText="Hủy"
      confirmLoading={submitting}
      onOk={handleOk}
      onCancel={onCancel}
    >
      <Form form={form} layout="vertical" initialValues={{ category: 'FACILITY' }}>
        <Form.Item
          name="title"
          label="Tiêu đề"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập tiêu đề' },
            { max: 200, message: 'Tối đa 200 ký tự' },
          ]}
        >
          <Input maxLength={200} placeholder="VD: Thang máy block A kêu to" />
        </Form.Item>
        <Form.Item name="category" label="Phân loại" rules={[{ required: true }]}>
          <Select options={CATEGORY_OPTIONS} />
        </Form.Item>
        <Form.Item
          name="content"
          label="Nội dung"
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập nội dung' },
            { max: 5000, message: 'Tối đa 5000 ký tự' },
          ]}
        >
          <Input.TextArea rows={5} maxLength={5000} showCount />
        </Form.Item>
      </Form>
    </Modal>
  );
}
