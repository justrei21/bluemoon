import { useEffect } from 'react';
import { Descriptions, Form, Input, InputNumber, Modal, Select } from 'antd';
import { formatCurrencyVnd, formatDateTime } from '../../../utils/format.js';

const TARGET_OPTIONS = [
  { value: 'INVOICE', label: 'Hóa đơn tổng (Invoice)' },
  { value: 'BILL', label: 'Khoản thu lẻ (Bill)' },
  { value: 'CONTRIBUTION', label: 'Khoản đóng góp (ResidentContribution)' },
];

/**
 * Modal xử lý giao dịch NEEDS_REVIEW.
 * mode = 'resolve' → gán vào Bill/Invoice/ResidentContribution; mode = 'ignore' → bỏ qua kèm lý do.
 */
export default function ReviewTransactionModal({ mode, transaction, submitting, onCancel, onSubmit }) {
  const [form] = Form.useForm();
  const open = Boolean(mode && transaction);
  const isResolve = mode === 'resolve';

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
    const reviewNote = values.reviewNote.trim();
    onSubmit(isResolve ? { targetType: values.targetType, targetId: values.targetId, reviewNote } : { reviewNote });
  };

  return (
    <Modal
      title={isResolve ? 'Xử lý giao dịch (gạch nợ thủ công)' : 'Bỏ qua giao dịch'}
      open={open}
      okText={isResolve ? 'Xác nhận xử lý' : 'Bỏ qua giao dịch'}
      okButtonProps={{ danger: !isResolve }}
      cancelText="Hủy"
      confirmLoading={submitting}
      onOk={handleOk}
      onCancel={onCancel}
    >
      {transaction ? (
        <Descriptions column={1} size="small" bordered style={{ marginBottom: 16 }}>
          <Descriptions.Item label="Mã giao dịch">{transaction.providerTransactionId}</Descriptions.Item>
          <Descriptions.Item label="Thời gian">{formatDateTime(transaction.transactionTime)}</Descriptions.Item>
          <Descriptions.Item label="Số tiền">{formatCurrencyVnd(transaction.amount)}</Descriptions.Item>
          <Descriptions.Item label="Nội dung">{transaction.content || '—'}</Descriptions.Item>
        </Descriptions>
      ) : null}
      <Form form={form} layout="vertical" initialValues={{ targetType: 'INVOICE' }}>
        {isResolve ? (
          <>
            <Form.Item name="targetType" label="Loại khoản cần gạch nợ" rules={[{ required: true }]}>
              <Select options={TARGET_OPTIONS} />
            </Form.Item>
            <Form.Item
              name="targetId"
              label="ID khoản cần gạch nợ"
              rules={[{ required: true, message: 'Vui lòng nhập ID' }]}
            >
              <InputNumber min={1} precision={0} style={{ width: '100%' }} />
            </Form.Item>
          </>
        ) : null}
        <Form.Item
          name="reviewNote"
          label={isResolve ? 'Ghi chú đối soát' : 'Lý do bỏ qua'}
          rules={[
            { required: true, whitespace: true, message: 'Vui lòng nhập ghi chú' },
            { max: 500, message: 'Tối đa 500 ký tự' },
          ]}
        >
          <Input.TextArea rows={3} maxLength={500} showCount />
        </Form.Item>
      </Form>
    </Modal>
  );
}
