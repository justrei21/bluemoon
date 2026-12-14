import { useCallback, useEffect, useState } from 'react';
import { HistoryOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Space, Tabs, Typography } from 'antd';
import {
  listAllApartments,
  listAllHouseholds,
  listAllResidents,
} from '../../../api/residentApi.js';
import { exportResidentsReport } from '../../../api/reportApi.js';
import ExportReportButton from '../../../components/ExportReportButton.jsx';
import CreateResidentModal from '../components/CreateResidentModal.jsx';
import RecordResidencyChangeModal from '../components/RecordResidencyChangeModal.jsx';
import ResidencyChangesTab from '../components/ResidencyChangesTab.jsx';
import ResidentDetailModal from '../components/ResidentDetailModal.jsx';
import ResidentsTab from '../components/ResidentsTab.jsx';
import UpdateResidentModal from '../components/UpdateResidentModal.jsx';
import { RESIDENCY_CHANGE_TYPE_META } from '../utils/residentError.js';

const { Title, Text } = Typography;

const HEADER_STYLE = {
  display: 'flex',
  justifyContent: 'space-between',
  alignItems: 'center',
  flexWrap: 'wrap',
  gap: 12,
  marginBottom: 16,
};

export default function ResidentManagementPage() {
  const [activeTab, setActiveTab] = useState('residents');
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [feedback, setFeedback] = useState(null);

  const [households, setHouseholds] = useState([]);
  const [apartments, setApartments] = useState([]);
  const [residents, setResidents] = useState([]);

  const [createOpen, setCreateOpen] = useState(false);
  const [detailResidentId, setDetailResidentId] = useState(null);
  const [editingResident, setEditingResident] = useState(null);
  const [recordingState, setRecordingState] = useState({ open: false, resident: null });
  const [focusHistory, setFocusHistory] = useState({ resident: null, token: 0 });

  const loadHouseholds = useCallback(async () => {
    try {
      const list = await listAllHouseholds();
      setHouseholds(list);
    } catch {
      // Lỗi nạp dropdown hộ không chặn bảng chính
    }
  }, []);

  const loadApartments = useCallback(async () => {
    try {
      const list = await listAllApartments();
      setApartments(list);
    } catch {
      // Lỗi nạp dropdown căn hộ không chặn bảng chính
    }
  }, []);

  const loadResidents = useCallback(async () => {
    try {
      const list = await listAllResidents();
      setResidents(list);
    } catch {
      // Lỗi nạp dropdown nhân khẩu không chặn bảng chính
    }
  }, []);

  useEffect(() => {
    loadHouseholds();
    loadApartments();
    loadResidents();
  }, [loadHouseholds, loadApartments, loadResidents]);

  const handleViewDetail = useCallback((record) => {
    setDetailResidentId(record.id);
  }, []);

  const handleEdit = useCallback((record) => {
    setEditingResident(record);
  }, []);

  const handleOpenRecordForResident = useCallback((record) => {
    setDetailResidentId(null);
    setRecordingState({ open: true, resident: record });
  }, []);

  const handleViewHistoryFromDetail = useCallback((resident) => {
    setDetailResidentId(null);
    setFocusHistory((prev) => ({ resident, token: prev.token + 1 }));
    setActiveTab('changes');
  }, []);

  const handleCreated = useCallback(
    (created) => {
      setCreateOpen(false);
      setFeedback(`Đã thêm nhân khẩu "${created?.fullName || ''}" thành công.`);
      setRefreshVersion((prev) => prev + 1);
      loadResidents();
    },
    [loadResidents],
  );

  const handleUpdated = useCallback(
    (updated) => {
      setEditingResident(null);
      setFeedback(`Đã cập nhật thông tin nhân khẩu "${updated?.fullName || ''}".`);
      setRefreshVersion((prev) => prev + 1);
      loadResidents();
    },
    [loadResidents],
  );

  const handleDeleted = useCallback(
    (record) => {
      setFeedback(`Đã xóa mềm nhân khẩu "${record?.fullName || ''}".`);
      setRefreshVersion((prev) => prev + 1);
      loadResidents();
    },
    [loadResidents],
  );

  const handleRecorded = useCallback(
    (recorded) => {
      setRecordingState({ open: false, resident: null });
      const typeLabel = RESIDENCY_CHANGE_TYPE_META[recorded?.type]?.label || recorded?.type || '';
      setFeedback(
        `Đã ghi nhận biến đổi ${typeLabel} cho nhân khẩu "${recorded?.residentName || ''}".`,
      );
      setRefreshVersion((prev) => prev + 1);
      loadResidents();
      loadHouseholds();
    },
    [loadResidents, loadHouseholds],
  );

  const tabItems = [
    {
      key: 'residents',
      label: 'Danh sách Nhân khẩu',
      children: (
        <ResidentsTab
          households={households}
          refreshVersion={refreshVersion}
          onViewDetail={handleViewDetail}
          onEdit={handleEdit}
          onRecordChange={handleOpenRecordForResident}
          onDeleted={handleDeleted}
        />
      ),
    },
    {
      key: 'changes',
      label: 'Lịch sử Biến đổi nhân khẩu',
      children: (
        <ResidencyChangesTab
          households={households}
          apartments={apartments}
          residents={residents}
          refreshVersion={refreshVersion}
          focusResident={focusHistory.resident}
          focusToken={focusHistory.token}
        />
      ),
    },
  ];

  return (
    <div>
      <div style={HEADER_STYLE}>
        <div>
          <Title level={3} style={{ margin: 0 }}>
            Quản lý Nhân khẩu & Biến đổi nhân khẩu
          </Title>
          <Text type="secondary">
            Tra cứu đa tiêu chí nhân khẩu, cập nhật hồ sơ và theo dõi lịch sử biến đổi nhân khẩu.
          </Text>
        </div>
        <Space wrap>
          <ExportReportButton onExport={(format) => exportResidentsReport({ format })} />
          <Button
            icon={<HistoryOutlined />}
            onClick={() => setRecordingState({ open: true, resident: null })}
          >
            Ghi nhận biến đổi
          </Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>
            Thêm nhân khẩu
          </Button>
        </Space>
      </div>

      {feedback ? (
        <Alert
          type="success"
          showIcon
          closable
          message={feedback}
          onClose={() => setFeedback(null)}
          style={{ marginBottom: 16 }}
        />
      ) : null}

      <Tabs activeKey={activeTab} onChange={setActiveTab} items={tabItems} />

      <ResidentDetailModal
        open={detailResidentId !== null}
        residentId={detailResidentId}
        onClose={() => setDetailResidentId(null)}
        onViewHistory={handleViewHistoryFromDetail}
        onRecordChange={handleOpenRecordForResident}
      />

      <CreateResidentModal
        open={createOpen}
        households={households}
        onClose={() => setCreateOpen(false)}
        onCreated={handleCreated}
      />

      <UpdateResidentModal
        open={editingResident !== null}
        resident={editingResident}
        onClose={() => setEditingResident(null)}
        onUpdated={handleUpdated}
      />

      <RecordResidencyChangeModal
        open={recordingState.open}
        resident={recordingState.resident}
        residents={residents}
        households={households}
        onClose={() => setRecordingState({ open: false, resident: null })}
        onRecorded={handleRecorded}
      />
    </div>
  );
}
