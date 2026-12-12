import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as vehicleApi from '../../../api/vehicleApi.js';
import VehicleManagementPage from './VehicleManagementPage.jsx';

const BASE_START = dayjs().date(10).format('YYYY-MM-DD');
const EARLY_DATE = dayjs().date(5).format('YYYY-MM-DD');
const LATE_DATE = dayjs().date(18).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_HOUSEHOLDS = [
  { id: 1, code: 'HO-T0601', apartmentCode: 'T06-01', status: 'ACTIVE', startDate: BASE_START, deleted: false },
  { id: 2, code: 'HO-T0701-CU', apartmentCode: 'T07-01', status: 'ENDED', startDate: '2026-01-01', deleted: false },
];

const SAMPLE_VEHICLES = [
  {
    id: 1, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01',
    plate: '29B1-11111', type: 'MOTORBIKE', registeredFrom: BASE_START, registeredTo: null,
    status: 'ACTIVE', deleted: false, createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z',
  },
  {
    id: 2, householdId: 2, householdCode: 'HO-T0701-CU', apartmentCode: 'T07-01',
    plate: '30A-22222', type: 'CAR', registeredFrom: BASE_START, registeredTo: null,
    status: 'ACTIVE', deleted: false, createdAt: '2026-12-02T08:00:00Z', updatedAt: '2026-12-02T08:00:00Z',
  },
  {
    id: 3, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01',
    plate: '29C1-33333', type: 'MOTORBIKE', registeredFrom: '2026-06-01', registeredTo: '2026-09-30',
    status: 'CANCELLED', deleted: false, createdAt: '2026-06-01T08:00:00Z', updatedAt: '2026-09-30T08:00:00Z',
  },
];

function getButtonByText(container, text) {
  const found = Array.from(container.querySelectorAll('button')).find(
    (btn) => btn.textContent.replace(/\s+/g, ' ').trim() === text,
  );
  if (!found) {
    throw new Error(`Button "${text}" not found`);
  }
  return found;
}

async function pickDateInCurrentMonth(inputElement, dateStr) {
  fireEvent.mouseDown(inputElement);
  fireEvent.click(inputElement);
  let targetCell = null;
  await waitFor(() => {
    const dropdowns = document.querySelectorAll('.ant-picker-dropdown:not(.ant-picker-dropdown-hidden)');
    const activeDropdown = dropdowns[dropdowns.length - 1];
    targetCell = activeDropdown?.querySelector(`.ant-picker-cell-in-view[title="${dateStr}"]`) ?? null;
    expect(targetCell).not.toBeNull();
  }, WAIT_OPTS);
  fireEvent.click(targetCell);
}

describe('VehicleManagementPage', () => {
  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false, media: query, onchange: null,
          addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
          dispatchEvent() { return false; },
        }),
      });
    }
    if (typeof globalThis.ResizeObserver !== 'function') {
      globalThis.ResizeObserver = class ResizeObserver { observe() {} unobserve() {} disconnect() {} };
    }
    const origGetComputedStyle = window.getComputedStyle.bind(window);
    window.getComputedStyle = (elt) => origGetComputedStyle(elt);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('loads vehicles even if household dropdown fails, paginates to page=1, and resets page=0 on filter', async () => {
    vi.spyOn(vehicleApi, 'listAllHouseholds').mockRejectedValue(new Error('dropdown offline'));
    const listSpy = vi.spyOn(vehicleApi, 'listVehicles').mockResolvedValue({
      items: SAMPLE_VEHICLES, page: 0, size: 20, totalItems: 25, totalPages: 2,
    });

    render(<VehicleManagementPage />);
    await waitFor(() => expect(screen.queryByText('29B1-11111')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, sort: 'createdAt,desc' }));
    expect(screen.queryAllByText('Xe máy').length).toBeGreaterThan(0);
    expect(screen.queryAllByText('Ô tô').length).toBeGreaterThan(0);
    expect(document.body.textContent.includes('70.000')).toBe(false);
    expect(document.body.textContent.includes('1.200.000')).toBe(false);

    fireEvent.click(screen.getByTitle('2'));
    await waitFor(() => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })), WAIT_OPTS);

    fireEvent.change(screen.getByPlaceholderText('Biển số (VD: 29B1)'), { target: { value: '29B1' } });
    fireEvent.change(screen.getByPlaceholderText('Mã căn hộ (VD: T06-01)'), { target: { value: 'T06-01' } });
    fireEvent.click(getButtonByText(document, 'Lọc'));
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 0, plate: '29B1', apartmentCode: 'T06-01' }),
      );
    }, WAIT_OPTS);
  }, 25000);

  it('registers vehicle with ACTIVE-only households, blocks registeredFrom < startDate, handles 409, and submits', async () => {
    vi.spyOn(vehicleApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    const listSpy = vi.spyOn(vehicleApi, 'listVehicles').mockResolvedValue({
      items: SAMPLE_VEHICLES, page: 0, size: 20, totalItems: 3, totalPages: 1,
    });
    const registerSpy = vi
      .spyOn(vehicleApi, 'registerVehicle')
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: { error: { code: 'CONFLICT', message: 'Vehicle plate is already registered as ACTIVE' } },
        },
      })
      .mockResolvedValueOnce({ id: 9, plate: '29B1-55555', status: 'ACTIVE' });

    render(<VehicleManagementPage />);
    await waitFor(() => expect(screen.queryByText('29B1-11111')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(document, 'Đăng ký phương tiện'));
    let modal = null;
    await waitFor(() => {
      modal = document.querySelector('.ant-modal-content');
      expect(modal).not.toBeNull();
    }, WAIT_OPTS);

    fireEvent.mouseDown(modal.querySelector('.ant-select-selector'));
    await waitFor(() => {
      const opts = Array.from(document.querySelectorAll('.ant-select-item-option')).map((o) => o.textContent);
      expect(opts.some((t) => t.includes('HO-T0601'))).toBe(true);
      expect(opts.some((t) => t.includes('HO-T0701-CU'))).toBe(false);
    }, WAIT_OPTS);
    fireEvent.click(
      Array.from(document.querySelectorAll('.ant-select-item-option')).find((o) => o.textContent.includes('HO-T0601')),
    );

    fireEvent.change(within(modal).getByLabelText('Biển số xe'), { target: { value: ' 29b1 - 55555 ' } });
    await waitFor(() => expect(within(modal).queryByText('29B1-55555')).not.toBeNull(), WAIT_OPTS);

    const dateInput = within(modal).getByPlaceholderText('YYYY-MM-DD');
    await pickDateInCurrentMonth(dateInput, EARLY_DATE);
    fireEvent.click(getButtonByText(modal, 'Đăng ký phương tiện'));
    await waitFor(
      () =>
        expect(
          within(modal).queryByText('Ngày bắt đầu gửi xe không được trước ngày bắt đầu của hộ gia đình.'),
        ).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(registerSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(dateInput, LATE_DATE);
    fireEvent.click(getButtonByText(modal, 'Đăng ký phương tiện'));
    await waitFor(() => expect(within(modal).queryByText(/đã có đăng ký đang hoạt động/i)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(modal, 'Đăng ký phương tiện'));
    await waitFor(
      () => expect(screen.queryByText(/Đã đăng ký phương tiện "29B1-55555" thành công/i)).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(registerSpy).toHaveBeenLastCalledWith({
      householdId: 1,
      plate: ' 29b1 - 55555 ',
      type: 'MOTORBIKE',
      registeredFrom: LATE_DATE,
    });
    expect(listSpy).toHaveBeenCalledTimes(2);
  }, 40000);

  it('opens VehicleDetailModal via getVehicleById', async () => {
    vi.spyOn(vehicleApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(vehicleApi, 'listVehicles').mockResolvedValue({
      items: SAMPLE_VEHICLES, page: 0, size: 20, totalItems: 3, totalPages: 1,
    });
    const detailSpy = vi.spyOn(vehicleApi, 'getVehicleById').mockResolvedValue(SAMPLE_VEHICLES[0]);

    render(<VehicleManagementPage />);
    await waitFor(() => expect(screen.queryByText('29B1-11111')).not.toBeNull(), WAIT_OPTS);

    const firstRow = screen.getByText('29B1-11111').closest('tr');
    fireEvent.click(getButtonByText(firstRow, 'Chi tiết'));

    await waitFor(() => expect(detailSpy).toHaveBeenCalledWith(1), WAIT_OPTS);
    await waitFor(() => expect(screen.queryByText('Chi tiết phương tiện')).not.toBeNull(), WAIT_OPTS);
    expect(document.querySelector('.ant-modal-content').textContent.includes('HO-T0601')).toBe(true);
    fireEvent.click(getButtonByText(document.querySelector('.ant-modal-content'), 'Đóng'));
  }, 25000);

  it('allows cancelling ACTIVE vehicle (including ENDED household), hides cancel on CANCELLED, and blocks registeredTo < registeredFrom', async () => {
    vi.spyOn(vehicleApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(vehicleApi, 'listVehicles').mockResolvedValue({
      items: SAMPLE_VEHICLES, page: 0, size: 20, totalItems: 3, totalPages: 1,
    });
    const cancelSpy = vi.spyOn(vehicleApi, 'cancelVehicle').mockResolvedValue({
      ...SAMPLE_VEHICLES[1], status: 'CANCELLED', registeredTo: LATE_DATE,
    });

    render(<VehicleManagementPage />);
    await waitFor(() => expect(screen.queryByText('30A-22222')).not.toBeNull(), WAIT_OPTS);

    const cancelledRow = screen.getByText('29C1-33333').closest('tr');
    expect(cancelledRow.textContent.includes('Hủy đăng ký')).toBe(false);
    expect(document.body.textContent.includes('Sửa')).toBe(false);

    const endedHouseholdVehicleRow = screen.getByText('30A-22222').closest('tr');
    fireEvent.click(getButtonByText(endedHouseholdVehicleRow, 'Hủy đăng ký'));

    const modal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((m) =>
        m.textContent.includes('Hủy đăng ký phương tiện'),
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);

    const dateInput = within(modal).getByPlaceholderText('YYYY-MM-DD');
    await pickDateInCurrentMonth(dateInput, EARLY_DATE);
    fireEvent.click(getButtonByText(modal, 'Xác nhận hủy đăng ký'));
    await waitFor(
      () =>
        expect(
          within(modal).queryByText('Ngày hủy đăng ký không được trước ngày bắt đầu gửi xe.'),
        ).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(cancelSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(dateInput, LATE_DATE);
    fireEvent.click(getButtonByText(modal, 'Xác nhận hủy đăng ký'));
    await waitFor(() => expect(cancelSpy).toHaveBeenCalledWith(2, { registeredTo: LATE_DATE }), WAIT_OPTS);
    await waitFor(
      () => expect(screen.queryByText(/Đã hủy đăng ký phương tiện "30A-22222" thành công/i)).not.toBeNull(),
      WAIT_OPTS,
    );
  }, 35000);
});
