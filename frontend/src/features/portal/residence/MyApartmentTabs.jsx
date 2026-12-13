import { Card, Table, Tabs, Tag, Typography } from 'antd';
import { formatDate } from '../../../utils/format.js';

const { Title } = Typography;

const GENDER_LABEL = { MALE: 'Nam', FEMALE: 'Nữ', OTHER: 'Khác' };
const RESIDENCE_TYPE_LABEL = { PERMANENT: 'Thường trú', TEMPORARY: 'Tạm trú' };
const RESIDENT_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang cư trú' },
  MOVED_OUT: { color: 'default', label: 'Đã chuyển đi' },
  DECEASED: { color: 'red', label: 'Đã mất' },
  INACTIVE: { color: 'orange', label: 'Ngưng hiệu lực' },
};
const VEHICLE_TYPE_LABEL = { MOTORBIKE: 'Xe máy', CAR: 'Ô tô' };
const VEHICLE_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang sử dụng' },
  CANCELLED: { color: 'default', label: 'Đã hủy' },
};
const STAY_STATUS_META = {
  ACTIVE: { color: 'green', label: 'Đang hiệu lực' },
  ENDED: { color: 'default', label: 'Đã kết thúc' },
  CANCELLED: { color: 'red', label: 'Đã hủy' },
};

const RESIDENT_COLUMNS = [
  { title: 'Họ và tên', dataIndex: 'fullName', key: 'fullName' },
  { title: 'Ngày sinh', dataIndex: 'dateOfBirth', key: 'dateOfBirth', render: formatDate },
  { title: 'Giới tính', dataIndex: 'gender', key: 'gender', render: (v) => GENDER_LABEL[v] || v || '—' },
  { title: 'Quan hệ chủ hộ', dataIndex: 'relationshipToHead', key: 'relationshipToHead', render: (v) => v || '—' },
  { title: 'Loại cư trú', dataIndex: 'residenceType', key: 'residenceType', render: (v) => RESIDENCE_TYPE_LABEL[v] || v || '—' },
  {
    title: 'Trạng thái',
    dataIndex: 'status',
    key: 'status',
    render: (v) => {
      const meta = RESIDENT_STATUS_META[v] || { color: 'default', label: v || '—' };
      return <Tag color={meta.color}>{meta.label}</Tag>;
    },
  },
];

const VEHICLE_COLUMNS = [
  { title: 'Biển số', dataIndex: 'plate', key: 'plate' },
  { title: 'Loại xe', dataIndex: 'type', key: 'type', render: (v) => VEHICLE_TYPE_LABEL[v] || v || '—' },
  { title: 'Ngày đăng ký', dataIndex: 'registeredFrom', key: 'registeredFrom', render: formatDate },
  { title: 'Ngày hủy', dataIndex: 'registeredTo', key: 'registeredTo', render: formatDate },
  {
    title: 'Trạng thái',
    dataIndex: 'status',
    key: 'status',
    render: (v) => {
      const meta = VEHICLE_STATUS_META[v] || { color: 'default', label: v || '—' };
      return <Tag color={meta.color}>{meta.label}</Tag>;
    },
  },
];

const TEMP_RESIDENCE_COLUMNS = [
  { title: 'Nhân khẩu', dataIndex: 'residentName', key: 'residentName' },
  { title: 'Từ ngày', dataIndex: 'fromDate', key: 'fromDate', render: formatDate },
  { title: 'Đến ngày', dataIndex: 'toDate', key: 'toDate', render: formatDate },
  { title: 'Địa chỉ thường trú', dataIndex: 'permanentAddress', key: 'permanentAddress' },
  { title: 'Lý do', dataIndex: 'reason', key: 'reason' },
  {
    title: 'Trạng thái',
    dataIndex: 'status',
    key: 'status',
    render: (v) => {
      const meta = STAY_STATUS_META[v] || { color: 'default', label: v || '—' };
      return <Tag color={meta.color}>{meta.label}</Tag>;
    },
  },
];

const TEMP_ABSENCE_COLUMNS = [
  { title: 'Nhân khẩu', dataIndex: 'residentName', key: 'residentName' },
  { title: 'Từ ngày', dataIndex: 'fromDate', key: 'fromDate', render: formatDate },
  { title: 'Đến ngày', dataIndex: 'toDate', key: 'toDate', render: formatDate },
  { title: 'Nơi đến', dataIndex: 'destination', key: 'destination' },
  { title: 'Lý do', dataIndex: 'reason', key: 'reason' },
  {
    title: 'Trạng thái',
    dataIndex: 'status',
    key: 'status',
    render: (v) => {
      const meta = STAY_STATUS_META[v] || { color: 'default', label: v || '—' };
      return <Tag color={meta.color}>{meta.label}</Tag>;
    },
  },
];

export default function MyApartmentTabs({ residents, vehicles, temporaryStays }) {
  const residences = temporaryStays?.temporaryResidences ?? [];
  const absences = temporaryStays?.temporaryAbsences ?? [];

  const tabItems = [
    {
      key: 'residents',
      label: `Thành viên (${residents.length})`,
      children: (
        <Table
          rowKey="id"
          dataSource={residents}
          columns={RESIDENT_COLUMNS}
          pagination={false}
          size="small"
          locale={{ emptyText: 'Chưa có thành viên nào trong hộ.' }}
        />
      ),
    },
    {
      key: 'vehicles',
      label: `Phương tiện (${vehicles.length})`,
      children: (
        <Table
          rowKey="id"
          dataSource={vehicles}
          columns={VEHICLE_COLUMNS}
          pagination={false}
          size="small"
          locale={{ emptyText: 'Hộ gia đình chưa đăng ký phương tiện.' }}
        />
      ),
    },
    {
      key: 'temporary-stays',
      label: `Tạm trú / Tạm vắng (${residences.length + absences.length})`,
      children: (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          <div>
            <Title level={5} style={{ marginTop: 0 }}>Tạm trú</Title>
            <Table
              rowKey="id"
              dataSource={residences}
              columns={TEMP_RESIDENCE_COLUMNS}
              pagination={false}
              size="small"
              locale={{ emptyText: 'Không có hồ sơ tạm trú.' }}
            />
          </div>
          <div>
            <Title level={5} style={{ marginTop: 0 }}>Tạm vắng</Title>
            <Table
              rowKey="id"
              dataSource={absences}
              columns={TEMP_ABSENCE_COLUMNS}
              pagination={false}
              size="small"
              locale={{ emptyText: 'Không có hồ sơ tạm vắng.' }}
            />
          </div>
        </div>
      ),
    },
  ];

  return (
    <Card>
      <Tabs items={tabItems} />
    </Card>
  );
}
