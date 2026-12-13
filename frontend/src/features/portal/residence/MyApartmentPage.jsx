import { Alert, Card, Descriptions, Result, Spin, Tag, Typography } from 'antd';
import { useEffect, useState } from 'react';
import {
  getMyPortalApartment,
  listMyPortalResidents,
  listMyPortalTemporaryStays,
  listMyPortalVehicles,
} from '../../../api/portalResidenceApi.js';
import { formatDate } from '../../../utils/format.js';
import MyApartmentTabs from './MyApartmentTabs.jsx';

const { Title } = Typography;

const APARTMENT_TYPE_LABEL = {
  KIOT: 'Kiot',
  STANDARD: 'Căn hộ tiêu chuẩn',
  PENTHOUSE: 'Penthouse',
};

const APARTMENT_STATUS_META = {
  OCCUPIED: { color: 'green', label: 'Đang có cư dân' },
  VACANT: { color: 'blue', label: 'Đang trống' },
  NOT_HANDED_OVER: { color: 'default', label: 'Chưa bàn giao' },
};

export default function MyApartmentPage() {
  const [loading, setLoading] = useState(true);
  const [forbiddenMessage, setForbiddenMessage] = useState(null);
  const [errorMessage, setErrorMessage] = useState(null);
  const [apartment, setApartment] = useState(null);
  const [residents, setResidents] = useState([]);
  const [vehicles, setVehicles] = useState([]);
  const [temporaryStays, setTemporaryStays] = useState({
    temporaryResidences: [],
    temporaryAbsences: [],
  });

  useEffect(() => {
    let active = true;
    async function loadPortalData() {
      setLoading(true);
      setForbiddenMessage(null);
      setErrorMessage(null);
      try {
        const [aptData, resData, vehData, stayData] = await Promise.all([
          getMyPortalApartment(),
          listMyPortalResidents(),
          listMyPortalVehicles(),
          listMyPortalTemporaryStays(),
        ]);
        if (!active) {
          return;
        }
        setApartment(aptData);
        setResidents(Array.isArray(resData) ? resData : []);
        setVehicles(Array.isArray(vehData) ? vehData : []);
        setTemporaryStays(stayData ?? { temporaryResidences: [], temporaryAbsences: [] });
      } catch (err) {
        if (!active) {
          return;
        }
        if (err?.response?.status === 403) {
          setForbiddenMessage(
            'Tài khoản của bạn chưa được liên kết với nhân khẩu/hộ gia đình đang hoạt động. '
              + 'Vui lòng liên hệ Ban quản trị để được hỗ trợ liên kết căn hộ.',
          );
        } else {
          setErrorMessage(
            err?.response?.data?.error?.message || 'Không thể tải thông tin căn hộ. Vui lòng thử lại.',
          );
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }
    loadPortalData();
    return () => {
      active = false;
    };
  }, []);

  if (loading) {
    return (
      <Card>
        <div style={{ textAlign: 'center', padding: 32 }}>
          <Spin />
        </div>
      </Card>
    );
  }

  if (forbiddenMessage) {
    return (
      <Card>
        <Result
          status="403"
          title="Chưa liên kết căn hộ"
          subTitle={forbiddenMessage}
        />
      </Card>
    );
  }

  const statusMeta = APARTMENT_STATUS_META[apartment?.apartmentStatus] || {
    color: 'default',
    label: apartment?.apartmentStatus || '—',
  };

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
      <Title level={4} style={{ margin: 0 }}>
        Căn hộ của tôi
      </Title>

      {errorMessage ? <Alert type="error" showIcon message={errorMessage} /> : null}

      {apartment ? (
        <Card title={`Căn hộ ${apartment.apartmentCode}`}>
          <Descriptions bordered size="small" column={{ xs: 1, sm: 2, md: 3 }}>
            <Descriptions.Item label="Mã căn hộ">{apartment.apartmentCode}</Descriptions.Item>
            <Descriptions.Item label="Tầng">{apartment.floorNumber}</Descriptions.Item>
            <Descriptions.Item label="Loại căn">
              {APARTMENT_TYPE_LABEL[apartment.apartmentType] || apartment.apartmentType}
            </Descriptions.Item>
            <Descriptions.Item label="Diện tích">{apartment.area} m²</Descriptions.Item>
            <Descriptions.Item label="Trạng thái căn">
              <Tag color={statusMeta.color}>{statusMeta.label}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="Mã hộ gia đình">{apartment.householdCode}</Descriptions.Item>
            <Descriptions.Item label="Chủ hộ">{apartment.headResidentName || '—'}</Descriptions.Item>
            <Descriptions.Item label="Ngày bắt đầu cư trú">
              {formatDate(apartment.householdStartDate)}
            </Descriptions.Item>
          </Descriptions>
        </Card>
      ) : null}

      <MyApartmentTabs
        residents={residents}
        vehicles={vehicles}
        temporaryStays={temporaryStays}
      />
    </div>
  );
}
