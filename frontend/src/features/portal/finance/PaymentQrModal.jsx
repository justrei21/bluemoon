import { useEffect, useState } from 'react';
import { ReloadOutlined } from '@ant-design/icons';
import { Alert, Button, Descriptions, Image, Modal, Space, Tag, Typography } from 'antd';
import { formatCurrencyVnd } from '../../../utils/format.js';
import { apiErrorMessage, statusMeta } from './financeLabels.js';

const { Text, Paragraph } = Typography;

const TARGET_LABELS = {
  BILL: 'Khoản thu',
  INVOICE: 'Hóa đơn tổng',
  CONTRIBUTION: 'Đóng góp tự nguyện',
};

/**
 * Hiển thị QR chuyển khoản SePay.
 * Trạng thái CHỈ được cập nhật từ kết quả `checkStatus()` (đọc lại từ server);
 * modal không bao giờ tự đổi sang PAID ở phía FE.
 *
 * @param {{
 *   open: boolean,
 *   qr: object | null,
 *   onClose: () => void,
 *   checkStatus?: () => Promise<string | null | undefined>,
 * }} props
 */
export default function PaymentQrModal({ open, qr, onClose, checkStatus }) {
  const [status, setStatus] = useState(qr?.status ?? null);
  const [checking, setChecking] = useState(false);
  const [checkError, setCheckError] = useState(null);
  const [checkedOnce, setCheckedOnce] = useState(false);

  useEffect(() => {
    setStatus(qr?.status ?? null);
    setCheckError(null);
    setCheckedOnce(false);
  }, [qr]);

  const handleCheck = async () => {
    if (!checkStatus) return;
    setChecking(true);
    setCheckError(null);
    try {
      const serverStatus = await checkStatus();
      if (serverStatus) {
        setStatus(serverStatus);
      }
      setCheckedOnce(true);
    } catch (error) {
      setCheckError(apiErrorMessage(error, 'Không kiểm tra được trạng thái, vui lòng thử lại.'));
    } finally {
      setChecking(false);
    }
  };

  const meta = statusMeta(status);
  const isPaid = status === 'PAID';

  return (
    <Modal
      title="Thanh toán chuyển khoản QR"
      open={open}
      onCancel={onClose}
      destroyOnClose
      footer={[
        <Button
          key="check"
          icon={<ReloadOutlined />}
          loading={checking}
          disabled={!checkStatus || isPaid}
          onClick={handleCheck}
        >
          Kiểm tra lại trạng thái
        </Button>,
        <Button key="close" type="primary" onClick={onClose}>
          Đóng
        </Button>,
      ]}
    >
      {qr ? (
        <Space direction="vertical" size="middle" style={{ width: '100%' }}>
          <div style={{ textAlign: 'center' }}>
            <Image
              src={qr.qrCodeUrl}
              alt={`Mã QR thanh toán ${qr.paymentReferenceCode}`}
              width={260}
              preview={false}
            />
          </div>
          <Descriptions column={1} size="small" bordered>
            <Descriptions.Item label="Loại">{TARGET_LABELS[qr.targetType] ?? qr.targetType}</Descriptions.Item>
            <Descriptions.Item label="Số tiền">
              <Text strong>{formatCurrencyVnd(qr.amount)}</Text>
            </Descriptions.Item>
            <Descriptions.Item label="Ngân hàng">{qr.bankCode}</Descriptions.Item>
            <Descriptions.Item label="Số tài khoản">
              <Text copyable>{qr.accountNumber}</Text>
            </Descriptions.Item>
            {qr.accountName ? (
              <Descriptions.Item label="Chủ tài khoản">{qr.accountName}</Descriptions.Item>
            ) : null}
            <Descriptions.Item label="Nội dung chuyển khoản">
              <Text code copyable={{ text: qr.paymentReferenceCode, tooltips: ['Sao chép mã', 'Đã sao chép'] }}>
                {qr.paymentReferenceCode}
              </Text>
            </Descriptions.Item>
            <Descriptions.Item label="Trạng thái">
              <Tag color={meta.color} data-testid="qr-status">
                {meta.label}
              </Tag>
            </Descriptions.Item>
          </Descriptions>
          <Paragraph type="secondary" style={{ marginBottom: 0 }}>
            Vui lòng chuyển <b>đúng số tiền</b> và ghi <b>đúng nội dung {qr.paymentReferenceCode}</b>. Hệ thống tự
            gạch nợ khi nhận được xác nhận từ ngân hàng; nếu sai nội dung hoặc số tiền, Ban quản trị sẽ đối soát thủ công.
          </Paragraph>
          {isPaid ? <Alert type="success" showIcon message="Hệ thống đã ghi nhận thanh toán." /> : null}
          {!isPaid && checkedOnce && !checkError ? (
            <Alert type="info" showIcon message="Chưa nhận được thanh toán. Vui lòng kiểm tra lại sau ít phút." />
          ) : null}
          {checkError ? <Alert type="error" showIcon message={checkError} /> : null}
        </Space>
      ) : null}
    </Modal>
  );
}
