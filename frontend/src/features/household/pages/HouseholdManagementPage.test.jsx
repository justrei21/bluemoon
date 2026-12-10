import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as apartmentApi from '../../../api/apartmentApi.js';
import * as householdApi from '../../../api/householdApi.js';
import HouseholdManagementPage from './HouseholdManagementPage.jsx';

const BASE_START = dayjs().date(10).format('YYYY-MM-DD');
const EARLY_DATE = dayjs().date(5).format('YYYY-MM-DD');
const LATE_DATE = dayjs().date(18).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_APARTMENTS = [
  { id: 601, code: 'T06-01', floorNumber: 6, area: 65, status: 'OCCUPIED', deleted: false, activeHouseholdId: 1 },
  { id: 602, code: 'T06-02', floorNumber: 6, area: 75, status: 'VACANT', deleted: false, activeHouseholdId: null },
  { id: 603, code: 'T06-03', floorNumber: 6, area: 75, status: 'NOT_HANDED_OVER', deleted: false, activeHouseholdId: null },
];

const SAMPLE_HOUSEHOLDS = [
  {
    id: 1, apartmentId: 601, apartmentCode: 'T06-01', headResidentId: 101, headResidentName: 'Nguyễn Chủ Hộ',
    code: 'HO-T0601', status: 'ACTIVE', startDate: BASE_START, endDate: null, deleted: false,
    createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z',
  },
  {
    id: 2, apartmentId: 701, apartmentCode: 'T07-01', headResidentId: 201, headResidentName: 'Trần Cũ',
    code: 'HO-T0701-CU', status: 'ENDED', startDate: '2026-01-01', endDate: '2026-06-30', deleted: false,
    createdAt: '2026-01-01T08:00:00Z', updatedAt: '2026-06-30T08:00:00Z',
  },
];

function makeMember(id, fullName, relationshipToHead, status, overrides = {}) {
  return {
    id, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName,
    dateOfBirth: '1990-08-20', gender: 'FEMALE', identityNumber: null, phone: '0903334444',
    relationshipToHead, residenceType: 'PERMANENT', status, deleted: false, ...overrides,
  };
}

const SAMPLE_DETAIL = {
  ...SAMPLE_HOUSEHOLDS[0],
  members: [
    makeMember(101, 'Nguyễn Chủ Hộ', 'Chủ hộ', 'ACTIVE', { gender: 'MALE', identityNumber: '001085000111' }),
    makeMember(102, 'Lê Thành Viên Active', 'Vợ', 'ACTIVE'),
    makeMember(103, 'Phạm Đã Chuyển Đi', 'Em', 'MOVED_OUT', { residenceType: 'TEMPORARY' }),
  ],
};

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

describe('HouseholdManagementPage', () => {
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

  it('loads households even if apartment select fails, paginates to page=1, and resets page=0 on filter', async () => {
    vi.spyOn(apartmentApi, 'listAllActiveApartments').mockRejectedValue(new Error('dropdown offline'));
    const listSpy = vi.spyOn(householdApi, 'listHouseholds').mockResolvedValue({
      items: SAMPLE_HOUSEHOLDS, page: 0, size: 20, totalItems: 28, totalPages: 2,
    });

    render(<HouseholdManagementPage />);
    await waitFor(() => expect(screen.queryByText('HO-T0601')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, sort: 'createdAt,desc' }));

    fireEvent.click(screen.getByTitle('2'));
    await waitFor(() => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })), WAIT_OPTS);

    fireEvent.change(screen.getByPlaceholderText('Mã hộ, mã căn, tên chủ hộ'), { target: { value: 'HO-T06' } });
    fireEvent.click(getButtonByText(document, 'Lọc'));
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0, keyword: 'HO-T06' }));
    }, WAIT_OPTS);
  }, 15000);

  it('creates household with only eligible apartments, shows nested/409 errors, and refreshes apartments (B103-FE-01)', async () => {
    const aptSpy = vi.spyOn(apartmentApi, 'listAllActiveApartments').mockResolvedValue(SAMPLE_APARTMENTS);
    vi.spyOn(householdApi, 'listHouseholds').mockResolvedValue({
      items: SAMPLE_HOUSEHOLDS, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    const createSpy = vi
      .spyOn(householdApi, 'createHousehold')
      .mockRejectedValueOnce({
        response: {
          status: 400,
          data: { error: { code: 'VALIDATION_ERROR', message: 'Validation failed', fields: { 'headResident.fullName': 'fullName is required' } } },
        },
      })
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Resident identity number already exists' } } },
      })
      .mockResolvedValueOnce({ id: 9, code: 'HO-T0602', status: 'ACTIVE' });

    render(<HouseholdManagementPage />);
    await waitFor(() => expect(screen.queryByText('HO-T0601')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(document, 'Lập hộ gia đình mới'));
    let modal = null;
    await waitFor(() => {
      modal = document.querySelector('.ant-modal-content');
      expect(modal).not.toBeNull();
    }, WAIT_OPTS);

    fireEvent.mouseDown(modal.querySelector('.ant-select-selector'));
    await waitFor(() => {
      const opts = Array.from(document.querySelectorAll('.ant-select-item-option')).map((o) => o.textContent);
      expect(opts.some((t) => t.includes('T06-02'))).toBe(true);
      expect(opts.some((t) => t.includes('T06-01'))).toBe(false);
      expect(opts.some((t) => t.includes('T06-03'))).toBe(false);
    }, WAIT_OPTS);
    fireEvent.click(
      Array.from(document.querySelectorAll('.ant-select-item-option')).find((o) => o.textContent.includes('T06-02')),
    );

    fireEvent.change(within(modal).getByLabelText('Mã hộ gia đình'), { target: { value: 'HO-T0602' } });
    fireEvent.change(within(modal).getByLabelText('Họ và tên chủ hộ'), { target: { value: 'Phạm Chủ Mới' } });
    const dateInputs = within(modal).getAllByPlaceholderText('YYYY-MM-DD');
    await pickDateInCurrentMonth(dateInputs[0], BASE_START);
    await pickDateInCurrentMonth(dateInputs[1], EARLY_DATE);

    fireEvent.click(getButtonByText(modal, 'Lập hộ gia đình'));
    await waitFor(() => expect(within(modal).queryByText('Trường này không được để trống.')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(modal, 'Lập hộ gia đình'));
    await waitFor(() => expect(within(modal).queryByText(/Số giấy tờ \/ CCCD đã tồn tại/i)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(modal, 'Lập hộ gia đình'));
    await waitFor(() => expect(screen.queryByText(/Đã lập hộ gia đình "HO-T0602" thành công/i)).not.toBeNull(), WAIT_OPTS);
    expect(createSpy).toHaveBeenCalledTimes(3);
    expect(aptSpy).toHaveBeenCalledTimes(2);
  }, 30000);

  it('views detail members and edits household code', async () => {
    vi.spyOn(apartmentApi, 'listAllActiveApartments').mockResolvedValue(SAMPLE_APARTMENTS);
    vi.spyOn(householdApi, 'listHouseholds').mockResolvedValue({
      items: SAMPLE_HOUSEHOLDS, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    vi.spyOn(householdApi, 'getHouseholdById').mockResolvedValue(SAMPLE_DETAIL);
    const editSpy = vi.spyOn(householdApi, 'updateHousehold').mockResolvedValue({ id: 1, code: 'HO-T0601-M' });

    render(<HouseholdManagementPage />);
    await waitFor(() => expect(screen.queryByText('HO-T0601')).not.toBeNull(), WAIT_OPTS);
    const activeRow = screen.getByText('HO-T0601').closest('tr');

    fireEvent.click(getButtonByText(activeRow, 'Chi tiết'));
    await waitFor(() => expect(screen.queryByText('Lê Thành Viên Active')).not.toBeNull(), WAIT_OPTS);
    fireEvent.click(getButtonByText(document.querySelector('.ant-modal-content'), 'Đóng'));

    fireEvent.click(getButtonByText(activeRow, 'Sửa'));
    const modal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((m) =>
        m.textContent.includes('Cập nhật hộ gia đình'),
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    fireEvent.change(within(modal).getByLabelText('Mã hộ gia đình'), { target: { value: 'HO-T0601-M' } });
    fireEvent.click(getButtonByText(modal, 'Lưu cập nhật'));
    await waitFor(() => expect(editSpy).toHaveBeenCalledWith(1, { code: 'HO-T0601-M', startDate: BASE_START }), WAIT_OPTS);
  }, 15000);

  it('changes head to ACTIVE non-head member and ends household with date validation and refresh', async () => {
    const aptSpy = vi.spyOn(apartmentApi, 'listAllActiveApartments').mockResolvedValue(SAMPLE_APARTMENTS);
    vi.spyOn(householdApi, 'listHouseholds').mockResolvedValue({
      items: SAMPLE_HOUSEHOLDS, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    vi.spyOn(householdApi, 'getHouseholdById').mockResolvedValue(SAMPLE_DETAIL);
    const headSpy = vi.spyOn(householdApi, 'changeHouseholdHead').mockResolvedValue({ id: 1, code: 'HO-T0601' });
    const endSpy = vi.spyOn(householdApi, 'endHousehold').mockResolvedValue({ id: 1, code: 'HO-T0601' });

    render(<HouseholdManagementPage />);
    await waitFor(() => expect(screen.queryByText('HO-T0601')).not.toBeNull(), WAIT_OPTS);
    const activeRow = screen.getByText('HO-T0601').closest('tr');

    fireEvent.click(getButtonByText(activeRow, 'Đổi chủ hộ'));
    const headModal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((m) =>
        m.textContent.includes('Đổi chủ hộ'),
      );
      expect(found && found.querySelector('.ant-select-selector')).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    fireEvent.mouseDown(headModal.querySelector('.ant-select-selector'));
    await waitFor(() => {
      const opts = Array.from(document.querySelectorAll('.ant-select-item-option')).map((o) => o.textContent);
      expect(opts.some((t) => t.includes('Lê Thành Viên Active'))).toBe(true);
      expect(opts.some((t) => t.includes('Nguyễn Chủ Hộ'))).toBe(false);
      expect(opts.some((t) => t.includes('Phạm Đã Chuyển Đi'))).toBe(false);
    }, WAIT_OPTS);
    fireEvent.click(
      Array.from(document.querySelectorAll('.ant-select-item-option')).find((o) =>
        o.textContent.includes('Lê Thành Viên Active'),
      ),
    );
    await pickDateInCurrentMonth(within(headModal).getByPlaceholderText('YYYY-MM-DD'), LATE_DATE);
    fireEvent.click(getButtonByText(headModal, 'Xác nhận đổi chủ hộ'));
    await waitFor(
      () => expect(headSpy).toHaveBeenCalledWith(1, { headResidentId: 102, effectiveDate: LATE_DATE, reason: undefined }),
      WAIT_OPTS,
    );

    fireEvent.click(getButtonByText(activeRow, 'Kết thúc hộ'));
    const endModal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((m) =>
        m.textContent.includes('Kết thúc hộ gia đình'),
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    await pickDateInCurrentMonth(within(endModal).getByPlaceholderText('YYYY-MM-DD'), EARLY_DATE);
    fireEvent.click(getButtonByText(endModal, 'Xác nhận kết thúc hộ'));
    await waitFor(
      () => expect(within(endModal).queryByText('Ngày kết thúc không được nhỏ hơn ngày bắt đầu của hộ.')).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(endSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(within(endModal).getByPlaceholderText('YYYY-MM-DD'), LATE_DATE);
    fireEvent.click(getButtonByText(endModal, 'Xác nhận kết thúc hộ'));
    await waitFor(() => expect(endSpy).toHaveBeenCalledWith(1, { endDate: LATE_DATE, reason: undefined }), WAIT_OPTS);
    expect(aptSpy).toHaveBeenCalledTimes(2);
  }, 30000);
});
