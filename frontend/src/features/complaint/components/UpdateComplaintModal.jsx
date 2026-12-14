import { useEffect } from 'react';
import { Alert, Form, Input, Modal, Select } from 'antd';
import ComplaintDetail from './ComplaintDetail.jsx';
import { STATUS_OPTIONS } from '../complaintMeta.js';

const TARGET_STATUS_OPTIONS = STATUS_OPTIONS.filter((option) => option.value !== 'OPEN');
const NEEDS_RESPONSE = new Set(['RESOLVED', 'CLOSED']);

/** Ban quản trị tiếp nhận / cập nhật trạng thái và phản hồi phản ánh. */
export default function UpdateComplaintModal({ complaint, submitting, onCancel, onSubmit }) {
  const [form] = Form.useForm();
  const open = Boolean(complaint);
  const readOnly = complaint?.status === 'CLOSED';
  const status = Form.useWatch('status', form);

  useEffect(() => {
    if (complaint) {
      form.setFieldsValue({
        status: complaint.status === 'OPEN' ? 'IN_PROGRESS' : complaint.status,
        adminResponse: complaint.adminResponse ?? '',
      });
    }
  }, [complaint, form]);

  const handleOk = async () => {
    let values;
    try {
      values = await form.validateFields();
    } catch {
      return;
    }
    onSubmit({ status: values.status, adminResponse: values.adminResponse ?? '' });
  };

  return (
    <Modal
      title="Xử lý phản ánh"
      open={open}
      width={680}
      okText="Lưu cập nhật"
      cancelText={readOnly ? 'Đóng' : 'Hủy'}
      confirmLoading={submitting}
      onOk={handleOk}
      onCancel={onCancel}
      okButtonProps={{ style: readOnly ? { display: 'none' } : undefined }}
      destroyOnClose
    >
      <ComplaintDetail complaint={complaint} showApartment />
      {readOnly ? null : (
      <Form form={form} layout="vertical" style={{ marginTop: 16 }}>
        <Form.Item name="status" label="Trạng thái mới" rules={[{ required: true }]}>
          <Select options={TARGET_STATUS_OPTIONS} />
        </Form.Item>
        <Form.Item
          name="adminResponse"
          label="Phản hồi cho cư dân"
          rules={[
            { max: 5000, message: 'Tối đa 5000 ký tự' },
            {
              validator: (_, value) =>
                NEEDS_RESPONSE.has(form.getFieldValue('status')) && !String(value ?? '').trim()
                  ? Promise.reject(new Error('Cần nhập phản hồi khi giải quyết hoặc đóng phản ánh'))
                  : Promise.resolve(),
            },
          ]}
        >
          <Input.TextArea rows={4} maxLength={5000} showCount />
        </Form.Item>
      </Form>
      )}
      {!readOnly && status === 'CLOSED' ? (
        <Alert type="warning" showIcon message="Phản ánh đã đóng sẽ không thể cập nhật thêm." />
      ) : null}
    </Modal>
  );
}
