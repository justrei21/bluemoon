import { useState } from 'react';
import { FileExcelOutlined, FilePdfOutlined } from '@ant-design/icons';
import { Button, Space, message } from 'antd';
import { extractBlobErrorMessage } from '../api/reportApi.js';

const FORMAT_OPTIONS = [
  { format: 'xlsx', label: 'Xuất Excel', icon: <FileExcelOutlined /> },
  { format: 'pdf', label: 'Xuất PDF', icon: <FilePdfOutlined /> },
];

function saveBlob(blob, filename) {
  const url = window.URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  window.URL.revokeObjectURL(url);
}

/**
 * Nút xuất báo cáo dùng chung cho các màn hình Admin.
 * @param {{
 *   onExport: (format: 'xlsx'|'pdf') => Promise<{ blob: Blob, filename: string }>,
 *   disabled?: boolean,
 *   size?: 'small'|'middle'|'large',
 * }} props
 */
export default function ExportReportButton({ onExport, disabled = false, size = 'middle' }) {
  const [loadingFormat, setLoadingFormat] = useState(null);

  const handleExport = async (format) => {
    setLoadingFormat(format);
    try {
      const { blob, filename } = await onExport(format);
      saveBlob(blob, filename);
      message.success(`Đã tải ${filename}`);
    } catch (error) {
      message.error(await extractBlobErrorMessage(error, 'Không thể xuất báo cáo'));
    } finally {
      setLoadingFormat(null);
    }
  };

  return (
    <Space.Compact size={size}>
      {FORMAT_OPTIONS.map(({ format, label, icon }) => (
        <Button
          key={format}
          icon={icon}
          loading={loadingFormat === format}
          disabled={disabled || (loadingFormat !== null && loadingFormat !== format)}
          onClick={() => handleExport(format)}
        >
          {label}
        </Button>
      ))}
    </Space.Compact>
  );
}
