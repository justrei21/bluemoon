import {
  Button,
  Card,
  DatePicker,
  InputNumber,
  Space,
  Table,
  Tag,
  Typography,
  message,
} from 'antd';
import dayjs from 'dayjs';
import { useMemo, useRef, useState } from 'react';
import {
  createUtilityBill,
  createUtilityBillBatch,
  previewUtilityBillBatch,
} from '../../../api/utilityBillApi.js';
import UtilityBillEntryTable from '../components/UtilityBillEntryTable.jsx';
import { formatCurrencyVnd, formatDate } from '../../../utils/format.js';
import { parseUtilityBillCsv } from '../../../utils/utilityBillCsv.js';

const { Text, Title } = Typography;

function makeRow(id) {
  return {
    id,
    apartmentCode: '',
    feeTypeCode: undefined,
    amount: '',
    usageQuantity: '',
    providerNoticeCode: '',
  };
}

function errorMessage(error, fallback) {
  return error.response?.data?.error?.message || fallback;
}

function numericValue(value) {
  if (value === '' || value === null || value === undefined) return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

export default function UtilityBatchPage() {
  const [period, setPeriod] = useState({
    year: dayjs().year(),
    month: dayjs().month() + 1,
    dueDate: dayjs().date(15),
  });
  const [rows, setRows] = useState([makeRow(1)]);
  const [preview, setPreview] = useState(null);
  const [previewPayload, setPreviewPayload] = useState(null);
  const [savedBills, setSavedBills] = useState([]);
  const [previewing, setPreviewing] = useState(false);
  const [savingBatch, setSavingBatch] = useState(false);
  const [savingSingle, setSavingSingle] = useState(false);
  const nextId = useRef(2);
  const fileInput = useRef(null);

  const payload = useMemo(() => ({
    year: period.year,
    month: period.month,
    dueDate: period.dueDate?.format('YYYY-MM-DD'),
    items: rows.map((row) => ({
      apartmentCode: row.apartmentCode.trim(),
      feeTypeCode: row.feeTypeCode,
      amount: numericValue(row.amount),
      usageQuantity: numericValue(row.usageQuantity),
      providerNoticeCode: row.providerNoticeCode.trim() || null,
    })),
  }), [period, rows]);

  const hasCurrentPreview = preview && JSON.stringify(payload) === previewPayload;

  function updatePeriod(field, value) {
    setPeriod((current) => ({ ...current, [field]: value }));
    setPreview(null);
    setSavedBills([]);
  }

  function updateRow(id, field, value) {
    setRows((current) => current.map((row) => (
      row.id === id ? { ...row, [field]: value } : row
    )));
    setPreview(null);
    setSavedBills([]);
  }

  function addRow() {
    setRows((current) => [...current, makeRow(nextId.current++)]);
    setPreview(null);
  }

  function removeRow(id) {
    setRows((current) => current.length > 1
      ? current.filter((row) => row.id !== id)
      : current);
    setPreview(null);
  }

  async function importCsv(event) {
    const [file] = event.target.files || [];
    if (!file) return;
    try {
      const imported = parseUtilityBillCsv(await file.text(), nextId.current);
      if (!imported.length) {
        message.warning('Tệp CSV không có dòng dữ liệu');
        return;
      }
      nextId.current += imported.length;
      setRows(imported);
      setPreview(null);
      setSavedBills([]);
      message.success(`Đã tải ${imported.length} dòng từ CSV`);
    } catch (error) {
      message.error(errorMessage(error, 'Không thể đọc tệp CSV'));
    } finally {
      event.target.value = '';
    }
  }

  async function handlePreview() {
    setPreviewing(true);
    try {
      const result = await previewUtilityBillBatch(payload);
      setPreview(result);
      setPreviewPayload(JSON.stringify(payload));
      setSavedBills([]);
      if (result.allValid) message.success(`Có thể lưu ${result.validCount} dòng`);
      else message.warning(`Có ${result.invalidCount} dòng cần sửa`);
    } catch (error) {
      message.error(errorMessage(error, 'Không thể kiểm tra lô tiện ích'));
      setPreview(null);
    } finally {
      setPreviewing(false);
    }
  }

  async function handleSaveBatch() {
    if (!hasCurrentPreview || !preview.allValid) return;
    setSavingBatch(true);
    try {
      const created = await createUtilityBillBatch(payload);
      setSavedBills(created);
      setPreview(null);
      message.success(`Đã lưu ${created.length} khoản thu tiện ích`);
    } catch (error) {
      message.error(errorMessage(error, 'Không thể lưu lô tiện ích'));
    } finally {
      setSavingBatch(false);
    }
  }

  async function handleSaveSingle() {
    if (rows.length !== 1 || !hasCurrentPreview || !preview.allValid) return;
    setSavingSingle(true);
    try {
      const { items, ...periodFields } = payload;
      const created = await createUtilityBill({ ...periodFields, ...items[0] });
      setSavedBills([created]);
      setPreview(null);
      message.success('Đã lưu khoản thu tiện ích');
    } catch (error) {
      message.error(errorMessage(error, 'Không thể lưu khoản thu tiện ích'));
    } finally {
      setSavingSingle(false);
    }
  }

  return (
    <Space direction="vertical" size="middle" style={{ width: '100%' }}>
      <Title level={4} style={{ margin: 0 }}>Nhập tiện ích theo lô</Title>

      <Card title="Kỳ thu và hạn nộp">
        <Space wrap>
          <InputNumber
            aria-label="Năm"
            min={2000}
            max={2100}
            value={period.year}
            onChange={(value) => updatePeriod('year', value)}
            addonBefore="Năm"
          />
          <InputNumber
            aria-label="Tháng"
            min={1}
            max={12}
            value={period.month}
            onChange={(value) => updatePeriod('month', value)}
            addonBefore="Tháng"
          />
          <DatePicker
            aria-label="Hạn nộp"
            value={period.dueDate}
            onChange={(value) => updatePeriod('dueDate', value)}
            placeholder="Hạn nộp"
          />
        </Space>
        <div style={{ marginTop: 8 }}>
          <Text type="secondary">
            Kỳ {String(period.month || '').padStart(2, '0')}/{period.year || '—'} · Hạn nộp {formatDate(period.dueDate?.format('YYYY-MM-DD'))}
          </Text>
        </div>
      </Card>

      <Card title="Dữ liệu hóa đơn tiện ích">
        <UtilityBillEntryTable
          rows={rows}
          onRowChange={updateRow}
          onAddRow={addRow}
          onRemoveRow={removeRow}
          onImportFile={importCsv}
          fileInputRef={fileInput}
        />

        <Space wrap style={{ marginTop: 16 }}>
          <Button type="primary" onClick={handlePreview} loading={previewing}>
            Xem trước lô
          </Button>
          <Button
            type="primary"
            disabled={!hasCurrentPreview || !preview?.allValid}
            loading={savingBatch}
            onClick={handleSaveBatch}
          >
            Lưu toàn bộ lô
          </Button>
          {rows.length === 1 && (
            <Button
              disabled={!hasCurrentPreview || !preview?.allValid}
              loading={savingSingle}
              onClick={handleSaveSingle}
            >
              Lưu khoản lẻ
            </Button>
          )}
        </Space>
      </Card>

      {preview && (
        <Card title="Kết quả kiểm tra">
          <Space style={{ marginBottom: 12 }}>
            <Tag color="green">Hợp lệ: {preview.validCount}</Tag>
            <Tag color={preview.invalidCount ? 'red' : 'green'}>Không hợp lệ: {preview.invalidCount}</Tag>
          </Space>
          <Table
            rowKey="rowNumber"
            dataSource={preview.rows}
            pagination={false}
            size="small"
            columns={[
              { title: 'Dòng', dataIndex: 'rowNumber', width: 70 },
              { title: 'Mã căn', dataIndex: 'apartmentCode' },
              { title: 'Loại phí', dataIndex: 'feeTypeCode' },
              { title: 'Số tiền', dataIndex: 'amount', render: formatCurrencyVnd },
              {
                title: 'Kết quả',
                dataIndex: 'valid',
                render: (valid) => <Tag color={valid ? 'green' : 'red'}>{valid ? 'Hợp lệ' : 'Lỗi'}</Tag>,
              },
              {
                title: 'Chi tiết lỗi',
                dataIndex: 'errors',
                render: (errors) => errors.join('; ') || '—',
              },
            ]}
          />
        </Card>
      )}

      {savedBills.length > 0 && (
        <Card title="Đã lưu khoản thu">
          {savedBills.map((bill) => (
            <Text key={bill.id} style={{ display: 'block' }}>
              {bill.apartmentCode} · {bill.feeTypeCode} · {formatCurrencyVnd(bill.amount)} · hạn {formatDate(bill.dueDate)}
            </Text>
          ))}
        </Card>
      )}
    </Space>
  );
}
