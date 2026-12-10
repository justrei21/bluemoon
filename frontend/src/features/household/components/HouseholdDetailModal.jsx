import {
  Alert,
  Button,
  Descriptions,
  Divider,
  Modal,
  Space,
  Spin,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { getHouseholdById } from '../../../api/householdApi.js';
import { formatDate, formatDateTime } from '../../../utils/format.js';
import {
  GENDER_LABELS,
  HOUSEHOLD_STATUS_META,
  RESIDENCE_TYPE_META,
  RESIDENT_STATUS_META,
  parseHouseholdError,
} from '../utils/householdError.js';

const { Text } = Typography;

export default function HouseholdDetailModal({ householdId, onClose }) {
  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState(null);

  const open = householdId !== null && householdId !== undefined;

  const fetchDetail = useCallback(async () => {
    if (householdId === null || householdId === undefined) {
      return;
    }
    setLoading(true);
    setErrorMessage(null);
    try {
      const data = await getHouseholdById(householdId);
      setDetail(data);
    } catch (error) {
      setErrorMessage(parseHouseholdError(error).message);
    } finally {
      setLoading(false);
    }
  }, [householdId]);

  useEffect(() => {
    if (open) {
      fetchDetail();
    } else {
      setDetail(null);
      setErrorMessage(null);
    }
  }, [fetchDetail, open]);

  const memberColumns = useMemo(
    () => [
      {
        title: 'Họ và tên',
        dataIndex: 'fullName',
        key: 'fullName',
        render: (name, member) => (
          <Space size={6}>
            <Text strong>{name}</Text>
            {detail && member.id === detail.headResidentId ? (
              <Tag color="gold">Chủ hộ</Tag>
            ) : null}
          </Space>
        ),
      },
      {
        title: 'Ngày sinh',
        dataIndex: 'dateOfBirth',
        key: 'dateOfBirth',
        render: (val) => formatDate(val),
      },
      {
        title: 'Giới tính',
        dataIndex: 'gender',
        key: 'gender',
        render: (val) => GENDER_LABELS[val] || val,
      },
      {
        title: 'Số giấy tờ',
        dataIndex: 'identityNumber',
        key: 'identityNumber',
        render: (val) => val || '—',
      },
      {
        title: 'SĐT',
        dataIndex: 'phone',
        key: 'phone',
        render: (val) => val || '—',
      },
      {
        title: 'Quan hệ',
        dataIndex: 'relationshipToHead',
        key: 'relationshipToHead',
      },
      {
        title: 'Loại cư trú',
        dataIndex: 'residenceType',
        key: 'residenceType',
        render: (val) => {
          const meta = RESIDENCE_TYPE_META[val];
          return <Tag color={meta?.color || 'default'}>{meta?.label || val}</Tag>;
        },
      },
      {
        title: 'Trạng thái',
        dataIndex: 'status',
        key: 'status',
        render: (val) => {
          const meta = RESIDENT_STATUS_META[val];
          return <Tag color={meta?.color || 'default'}>{meta?.label || val}</Tag>;
        },
      },
    ],
    [detail],
  );

  const statusMeta = detail ? HOUSEHOLD_STATUS_META[detail.status] : null;

  return (
    <Modal
      title="Chi tiết hộ gia đình và danh sách thành viên"
      open={open}
      onCancel={onClose}
      footer={
        <Button type="primary" onClick={onClose}>
          Đóng
        </Button>
      }
      width={880}
    >
      {loading ? (
        <Spin tip="Đang tải chi tiết hộ gia đình...">
          <div style={{ minHeight: 160 }} />
        </Spin>
      ) : errorMessage ? (
        <Alert
          type="error"
          showIcon
          message={errorMessage}
          action={
            <Button size="small" onClick={fetchDetail}>
              Thử lại
            </Button>
          }
        />
      ) : detail ? (
        <>
          <Descriptions bordered column={2} size="small">
            <Descriptions.Item label="Mã hộ">
              <Text strong>{detail.code}</Text> (#{detail.id})
            </Descriptions.Item>
            <Descriptions.Item label="Căn hộ">
              <Tag color="geekblue">{detail.apartmentCode}</Tag> (ID #{detail.apartmentId})
            </Descriptions.Item>
            <Descriptions.Item label="Chủ hộ hiện tại">
              {detail.headResidentName ? (
                `${detail.headResidentName} (#${detail.headResidentId})`
              ) : (
                <Text type="secondary">—</Text>
              )}
            </Descriptions.Item>
            <Descriptions.Item label="Trạng thái">
              <Tag color={statusMeta?.color || 'default'}>{statusMeta?.label || detail.status}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="Ngày bắt đầu">
              {formatDate(detail.startDate)}
            </Descriptions.Item>
            <Descriptions.Item label="Ngày kết thúc">
              {formatDate(detail.endDate)}
            </Descriptions.Item>
            <Descriptions.Item label="Ngày tạo">
              {formatDateTime(detail.createdAt)}
            </Descriptions.Item>
            <Descriptions.Item label="Cập nhật gần nhất">
              {formatDateTime(detail.updatedAt)}
            </Descriptions.Item>
          </Descriptions>

          <Divider orientation="left" plain style={{ margin: '16px 0 12px' }}>
            Danh sách thành viên ({Array.isArray(detail.members) ? detail.members.length : 0})
          </Divider>

          <Table
            rowKey="id"
            size="small"
            columns={memberColumns}
            dataSource={Array.isArray(detail.members) ? detail.members : []}
            pagination={false}
          />
        </>
      ) : null}
    </Modal>
  );
}
