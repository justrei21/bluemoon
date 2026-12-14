import { useCallback, useEffect, useState } from 'react';
import { CalendarOutlined, PlusOutlined } from '@ant-design/icons';
import { Alert, Button, Space, Tabs, Typography } from 'antd';
import {
  listAllApartments,
  listAllHouseholds,
  listAllResidents,
} from '../../../api/residentApi.js';
import { exportTemporaryStaysReport } from '../../../api/reportApi.js';
import ExportReportButton from '../../../components/ExportReportButton.jsx';
import ConvertPermanentModal from '../components/ConvertPermanentModal.jsx';
import CreateTemporaryAbsenceModal from '../components/CreateTemporaryAbsenceModal.jsx';
import CreateTemporaryResidenceModal from '../components/CreateTemporaryResidenceModal.jsx';
import TemporaryAbsencesTab from '../components/TemporaryAbsencesTab.jsx';
import TemporaryResidencesTab from '../components/TemporaryResidencesTab.jsx';

const { Title, Text } = Typography;

const HEADER_STYLE = {
  display: 'flex',
  justifyContent: 'space-between',
  alignItems: 'center',
  flexWrap: 'wrap',
  gap: 12,
  marginBottom: 16,
};

export default function TemporaryStayPage() {
  const [activeTab, setActiveTab] = useState('residences');
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [feedback, setFeedback] = useState(null);

  const [households, setHouseholds] = useState([]);
  const [apartments, setApartments] = useState([]);
  const [residents, setResidents] = useState([]);

  const [createResidenceOpen, setCreateResidenceOpen] = useState(false);
  const [createAbsenceOpen, setCreateAbsenceOpen] = useState(false);
  const [convertingStay, setConvertingStay] = useState(null);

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

  const handleMutated = useCallback(
    (message) => {
      setFeedback(message);
      setRefreshVersion((prev) => prev + 1);
      loadResidents();
    },
    [loadResidents],
  );

  const handleResidenceCreated = useCallback(
    (created) => {
      setCreateResidenceOpen(false);
      handleMutated(`Đã đăng ký tạm trú cho "${created?.residentName || ''}" thành công.`);
    },
    [handleMutated],
  );

  const handleAbsenceCreated = useCallback(
    (created) => {
      setCreateAbsenceOpen(false);
      handleMutated(`Đã đăng ký tạm vắng cho "${created?.residentName || ''}" thành công.`);
    },
    [handleMutated],
  );

  const handleConverted = useCallback(
    (converted) => {
      setConvertingStay(null);
      handleMutated(
        `Đã chuyển nhân khẩu "${converted?.residentName || ''}" sang thường trú (PERMANENT) thành công.`,
      );
    },
    [handleMutated],
  );

  const tabItems = [
    {
      key: 'residences',
      label: 'Tạm trú (Temporary Residence)',
      children: (
        <TemporaryResidencesTab
          households={households}
          apartments={apartments}
          residents={residents}
          refreshVersion={refreshVersion}
          onConvertPermanent={setConvertingStay}
          onMutated={handleMutated}
        />
      ),
    },
    {
      key: 'absences',
      label: 'Tạm vắng (Temporary Absence)',
      children: (
        <TemporaryAbsencesTab
          households={households}
          apartments={apartments}
          residents={residents}
          refreshVersion={refreshVersion}
          onMutated={handleMutated}
        />
      ),
    },
  ];

  return (
    <div>
      <div style={HEADER_STYLE}>
        <div>
          <Title level={3} style={{ margin: 0 }}>
            Quản lý Tạm trú & Tạm vắng
          </Title>
          <Text type="secondary">
            Đăng ký, kết thúc, hủy, chuyển thường trú và tra cứu theo khoảng thời gian phục vụ cơ quan chức năng.
          </Text>
        </div>
        <Space wrap>
          <ExportReportButton onExport={(format) => exportTemporaryStaysReport({ format })} />
          <Button icon={<CalendarOutlined />} onClick={() => setCreateAbsenceOpen(true)}>
            Đăng ký tạm vắng
          </Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreateResidenceOpen(true)}>
            Đăng ký tạm trú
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

      <CreateTemporaryResidenceModal
        open={createResidenceOpen}
        households={households}
        residents={residents}
        onClose={() => setCreateResidenceOpen(false)}
        onCreated={handleResidenceCreated}
      />

      <ConvertPermanentModal
        open={convertingStay !== null}
        stay={convertingStay}
        residents={residents}
        households={households}
        onClose={() => setConvertingStay(null)}
        onConverted={handleConverted}
      />

      <CreateTemporaryAbsenceModal
        open={createAbsenceOpen}
        residents={residents}
        households={households}
        onClose={() => setCreateAbsenceOpen(false)}
        onCreated={handleAbsenceCreated}
      />
    </div>
  );
}
