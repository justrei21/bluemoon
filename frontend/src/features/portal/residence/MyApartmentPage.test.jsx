import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import * as portalApi from '../../../api/portalResidenceApi.js';
import MyApartmentPage from './MyApartmentPage.jsx';

describe('MyApartmentPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false,
          media: query,
          onchange: null,
          addListener() {},
          removeListener() {},
          addEventListener() {},
          removeEventListener() {},
          dispatchEvent: () => false,
        }),
      });
    }
    if (typeof globalThis.ResizeObserver !== 'function') {
      globalThis.ResizeObserver = class ResizeObserver {
        observe() {}
        unobserve() {}
        disconnect() {}
      };
    }
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders apartment overview and switches across residents, vehicles, and temporary stays tabs', async () => {
    vi.spyOn(portalApi, 'getMyPortalApartment').mockResolvedValue({
      apartmentId: 11,
      apartmentCode: 'T06-01',
      floorNumber: 6,
      apartmentType: 'STANDARD',
      area: 65,
      apartmentStatus: 'OCCUPIED',
      householdId: 21,
      householdCode: 'HO-T0601',
      householdStartDate: '2026-11-01',
      headResidentName: 'Lê Minh Châu',
    });
    vi.spyOn(portalApi, 'listMyPortalResidents').mockResolvedValue([
      {
        id: 1,
        fullName: 'Lê Minh Châu',
        dateOfBirth: '1988-05-10',
        gender: 'FEMALE',
        relationshipToHead: 'Chủ hộ',
        residenceType: 'PERMANENT',
        status: 'ACTIVE',
      },
    ]);
    vi.spyOn(portalApi, 'listMyPortalVehicles').mockResolvedValue([
      {
        id: 2,
        plate: '30K-12345',
        type: 'CAR',
        registeredFrom: '2026-11-01',
        registeredTo: null,
        status: 'ACTIVE',
      },
    ]);
    vi.spyOn(portalApi, 'listMyPortalTemporaryStays').mockResolvedValue({
      temporaryResidences: [
        {
          id: 3,
          residentName: 'Nguyễn Khách',
          fromDate: '2026-12-01',
          toDate: '2026-12-31',
          permanentAddress: 'Nam Định',
          reason: 'Thăm thân',
          status: 'ACTIVE',
        },
      ],
      temporaryAbsences: [
        {
          id: 4,
          residentName: 'Lê Minh Châu',
          fromDate: '2026-12-05',
          toDate: '2026-12-10',
          destination: 'Đà Nẵng',
          reason: 'Công tác',
          status: 'ACTIVE',
        },
      ],
    });

    render(<MyApartmentPage />);

    await waitFor(() => {
      expect(screen.queryByText('Căn hộ T06-01')).not.toBeNull();
    });
    expect(screen.queryByText('HO-T0601')).not.toBeNull();
    expect(screen.queryByText('65 m²')).not.toBeNull();
    expect(screen.queryAllByText('Lê Minh Châu').length).toBeGreaterThan(0);

    fireEvent.click(screen.getByRole('tab', { name: /Phương tiện \(1\)/i }));
    await waitFor(() => {
      expect(screen.queryByText('30K-12345')).not.toBeNull();
    });

    fireEvent.click(screen.getByRole('tab', { name: /Tạm trú \/ Tạm vắng \(2\)/i }));
    await waitFor(() => {
      expect(screen.queryByText('Nam Định')).not.toBeNull();
      expect(screen.queryByText('Đà Nẵng')).not.toBeNull();
    });
  });

  it('shows friendly 403 notice when user is not linked to an active household', async () => {
    const err403 = { response: { status: 403 } };
    vi.spyOn(portalApi, 'getMyPortalApartment').mockRejectedValue(err403);
    vi.spyOn(portalApi, 'listMyPortalResidents').mockRejectedValue(err403);
    vi.spyOn(portalApi, 'listMyPortalVehicles').mockRejectedValue(err403);
    vi.spyOn(portalApi, 'listMyPortalTemporaryStays').mockRejectedValue(err403);

    render(<MyApartmentPage />);

    await waitFor(() => {
      expect(screen.queryByText('Chưa liên kết căn hộ')).not.toBeNull();
    });
  });
});
