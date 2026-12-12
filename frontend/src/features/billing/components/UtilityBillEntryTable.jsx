import { Button, Input, InputNumber, Select, Space, Table, Typography } from 'antd';

const { Text } = Typography;
const UTILITY_TYPES = [
  { value: 'ELECTRICITY', label: 'Điện' },
  { value: 'WATER', label: 'Nước' },
  { value: 'INTERNET', label: 'Internet' },
];

export default function UtilityBillEntryTable({
  rows,
  onRowChange,
  onAddRow,
  onRemoveRow,
  onImportFile,
  fileInputRef,
}) {
  const columns = [
    {
      title: 'Dòng',
      dataIndex: 'rowNumber',
      width: 64,
      render: (_, __, index) => index + 1,
    },
    {
      title: 'Mã căn',
      dataIndex: 'apartmentCode',
      width: 130,
      render: (_, row) => (
        <Input
          aria-label={`Mã căn dòng ${row.id}`}
          value={row.apartmentCode}
          maxLength={20}
          onChange={(event) => onRowChange(row.id, 'apartmentCode', event.target.value)}
        />
      ),
    },
    {
      title: 'Loại tiện ích',
      dataIndex: 'feeTypeCode',
      width: 180,
      render: (_, row) => (
        <Select
          aria-label={`Loại tiện ích dòng ${row.id}`}
          value={row.feeTypeCode}
          options={UTILITY_TYPES}
          placeholder="Chọn loại phí"
          style={{ width: '100%' }}
          onChange={(value) => onRowChange(row.id, 'feeTypeCode', value)}
        />
      ),
    },
    {
      title: 'Số tiền (đ)',
      dataIndex: 'amount',
      width: 150,
      render: (_, row) => (
        <InputNumber
          aria-label={`Số tiền dòng ${row.id}`}
          value={row.amount === '' ? null : row.amount}
          min={0}
          precision={2}
          stringMode
          style={{ width: '100%' }}
          onChange={(value) => onRowChange(row.id, 'amount', value ?? '')}
        />
      ),
    },
    {
      title: 'Sản lượng',
      dataIndex: 'usageQuantity',
      width: 130,
      render: (_, row) => (
        <InputNumber
          aria-label={`Sản lượng dòng ${row.id}`}
          value={row.usageQuantity === '' ? null : row.usageQuantity}
          min={0}
          precision={2}
          stringMode
          style={{ width: '100%' }}
          onChange={(value) => onRowChange(row.id, 'usageQuantity', value ?? '')}
        />
      ),
    },
    {
      title: 'Mã thông báo',
      dataIndex: 'providerNoticeCode',
      width: 180,
      render: (_, row) => (
        <Input
          aria-label={`Mã thông báo dòng ${row.id}`}
          value={row.providerNoticeCode}
          maxLength={100}
          onChange={(event) => onRowChange(row.id, 'providerNoticeCode', event.target.value)}
        />
      ),
    },
    {
      title: 'Thao tác',
      width: 90,
      render: (_, row) => (
        <Button type="link" danger disabled={rows.length === 1} onClick={() => onRemoveRow(row.id)}>
          Xóa
        </Button>
      ),
    },
  ];

  return (
    <>
      <Space wrap style={{ marginBottom: 16 }}>
        <Button onClick={onAddRow}>Thêm dòng</Button>
        <Button onClick={() => fileInputRef.current?.click()}>Tải CSV</Button>
        <input
          ref={fileInputRef}
          type="file"
          accept=".csv,text/csv"
          aria-label="Tải tệp CSV"
          style={{ display: 'none' }}
          onChange={onImportFile}
        />
        <Text type="secondary">
          CSV: apartmentCode,feeTypeCode,amount,usageQuantity,providerNoticeCode (có thể có dòng tiêu đề).
        </Text>
      </Space>
      <Table
        rowKey="id"
        dataSource={rows}
        columns={columns}
        pagination={false}
        scroll={{ x: 900 }}
        size="small"
      />
    </>
  );
}
