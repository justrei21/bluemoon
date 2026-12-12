import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as residentApi from '../../../api/residentApi.js';
import ResidentManagementPage from './ResidentManagementPage.jsx';

const DOB_SAFE = dayjs().date(1).format('YYYY-MM-DD');
const EARLY_DATE = dayjs().date(5).format('YYYY-MM-DD');
const HOUSEHOLD_START = dayjs().date(10).format('YYYY-MM-DD');
const VALID_EFF_DATE = dayjs().date(18).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_HOUSEHOLDS = [
  { id: 1, code: 'HO-T0601', apartmentCode: 'T06-01', headResidentName: 'Nguyễn Văn An', status: 'ACTIVE', startDate: HOUSEHOLD_START },
  { id: 2, code: 'HO-T0701-CU', apartmentCode: 'T07-01', headResidentName: 'Trần Văn Cũ', status: 'ENDED', startDate: '2025-01-01' },
];

const SAMPLE_RESIDENTS = [
  {
    id: 101, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Nguyễn Văn An',
    dateOfBirth: '1990-05-15', gender: 'MALE', identityNumber: '001090001111', phone: '0901111222',
    relationshipToHead: 'Chủ hộ', residenceType: 'PERMANENT', status: 'ACTIVE', deleted: false,
    createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z',
  },
  {
    id: 102, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Lê Thị Bình',
    dateOfBirth: '1993-08-20', gender: 'FEMALE', identityNumber: '001093002222', phone: '0902222333',
    relationshipToHead: 'Vợ', residenceType: 'PERMANENT', status: 'ACTIVE', deleted: false,
    createdAt: '2026-12-02T08:00:00Z', updatedAt: '2026-12-02T08:00:00Z',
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

describe('ResidentManagementPage', () => {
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

  it('loads residents even if dropdown APIs fail, filters with page=0 reset, and paginates', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockRejectedValue(new Error('offline'));
    vi.spyOn(residentApi, 'listAllApartments').mockRejectedValue(new Error('offline'));
    vi.spyOn(residentApi, 'listAllResidents').mockRejectedValue(new Error('offline'));
    const listSpy = vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 25,
      totalPages: 2,
    });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Nguyễn Văn An')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, sort: 'createdAt,desc' }));

    fireEvent.click(document.querySelector('.ant-pagination-item-2'));
    await waitFor(() => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })), WAIT_OPTS);

    const keywordInput = screen.getByPlaceholderText('Nhập tên, SĐT hoặc CCCD...');
    fireEvent.change(keywordInput, { target: { value: 'Bình' } });
    fireEvent.click(getButtonByText(document.body, 'Tìm kiếm'));
    await waitFor(
      () =>
        expect(listSpy).toHaveBeenLastCalledWith(
          expect.objectContaining({ page: 0, keyword: 'Bình' }),
        ),
      WAIT_OPTS,
    );
  }, 30000);

  it('validates effectiveDate >= household.startDate in CreateResidentModal and refreshes resident dropdown on success', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    const listAllResSpy = vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });
    const createSpy = vi.spyOn(residentApi, 'createResident').mockResolvedValue({
      ...SAMPLE_RESIDENTS[1],
      id: 103,
      fullName: 'Phạm Gia Bảo',
    });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Nguyễn Văn An')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(document.body, 'Thêm nhân khẩu'));
    const modal = await screen.findByRole('dialog', { name: 'Thêm nhân khẩu mới' }, WAIT_OPTS);

    const householdSelect = modal.querySelector('#createResidentForm_householdId').closest('.ant-select');
    fireEvent.mouseDown(householdSelect.querySelector('.ant-select-selector'));
    const hhOpt = await screen.findByText(/HO-T0601 \(T06-01/, {}, WAIT_OPTS);
    fireEvent.click(hhOpt);

    fireEvent.change(within(modal).getByPlaceholderText('VD: Nguyễn Văn Minh'), {
      target: { value: 'Phạm Gia Bảo' },
    });
    await pickDateInCurrentMonth(modal.querySelector('#createResidentForm_dateOfBirth'), DOB_SAFE);
    await pickDateInCurrentMonth(modal.querySelector('#createResidentForm_effectiveDate'), EARLY_DATE);

    fireEvent.click(getButtonByText(modal, 'Lưu nhân khẩu'));
    await waitFor(
      () => expect(within(modal).queryByText(/không được trước ngày bắt đầu của hộ/)).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(createSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(modal.querySelector('#createResidentForm_effectiveDate'), VALID_EFF_DATE);
    fireEvent.click(getButtonByText(modal, 'Lưu nhân khẩu'));

    await waitFor(() => expect(createSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
    expect(createSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        householdId: 1,
        fullName: 'Phạm Gia Bảo',
        dateOfBirth: DOB_SAFE,
        effectiveDate: VALID_EFF_DATE,
      }),
    );
    await waitFor(() => expect(listAllResSpy.mock.calls.length).toBeGreaterThanOrEqual(2), WAIT_OPTS);
  }, 45000);

  it('updates resident and displays 409 duplicate identityNumber conflict before retrying successfully', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });
    const updateSpy = vi
      .spyOn(residentApi, 'updateResident')
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Resident identity number already exists' } } },
      })
      .mockResolvedValueOnce({ ...SAMPLE_RESIDENTS[1], fullName: 'Lê Thị Bình Mới' });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Lê Thị Bình')).not.toBeNull(), WAIT_OPTS);

    const row = screen.getByText('Lê Thị Bình').closest('tr');
    fireEvent.click(getButtonByText(row, 'Sửa'));
    const modal = await screen.findByRole('dialog', { name: 'Cập nhật thông tin nhân khẩu' }, WAIT_OPTS);

    fireEvent.change(modal.querySelector('#updateResidentForm_fullName'), {
      target: { value: 'Lê Thị Bình Mới' },
    });
    fireEvent.click(getButtonByText(modal, 'Lưu thay đổi'));
    await waitFor(
      () => expect(within(modal).queryByText(/CCCD\/CMND này đã tồn tại/)).not.toBeNull(),
      WAIT_OPTS,
    );

    fireEvent.click(getButtonByText(modal, 'Lưu thay đổi'));
    await waitFor(() => expect(updateSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
    await waitFor(() => expect(screen.queryByText(/Đã cập nhật thông tin nhân khẩu/)).not.toBeNull(), WAIT_OPTS);
  }, 30000);

  it('shows 409 active-head delete error and navigates from Detail modal to ResidencyChangesTab with fallback option', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    vi.spyOn(residentApi, 'listAllResidents').mockRejectedValue(new Error('dropdown failed'));
    vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });
    vi.spyOn(residentApi, 'deleteResident').mockRejectedValue({
      response: {
        status: 409,
        data: { error: { code: 'CONFLICT', message: 'Cannot delete the head resident of an ACTIVE household' } },
      },
    });
    const detailSpy = vi.spyOn(residentApi, 'getResidentById').mockResolvedValue(SAMPLE_RESIDENTS[0]);
    const listChangesSpy = vi.spyOn(residentApi, 'listResidencyChanges').mockResolvedValue({
      items: [],
      page: 0,
      size: 20,
      totalItems: 0,
      totalPages: 0,
    });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Nguyễn Văn An')).not.toBeNull(), WAIT_OPTS);

    const headRow = screen.getByText('Nguyễn Văn An').closest('tr');
    fireEvent.click(getButtonByText(headRow, 'Xóa'));
    const confirmBtn = await screen.findByText('Xác nhận xóa', {}, WAIT_OPTS);
    fireEvent.click(confirmBtn);
    await waitFor(
      () => expect(screen.queryByText(/Không thể xóa chủ hộ của hộ gia đình đang cư trú/)).not.toBeNull(),
      WAIT_OPTS,
    );

    const freshHeadRow = screen.getByText('Nguyễn Văn An').closest('tr');
    fireEvent.click(getButtonByText(freshHeadRow, 'Chi tiết'));
    await waitFor(() => expect(detailSpy).toHaveBeenCalledWith(101), WAIT_OPTS);
    const detailModal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((m) =>
        m.textContent.includes('Chi tiết nhân khẩu'),
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    await waitFor(() => expect(within(detailModal).queryByText('001090001111')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(detailModal, 'Xem lịch sử biến đổi'));
    await waitFor(
      () =>
        expect(listChangesSpy).toHaveBeenCalledWith(
          expect.objectContaining({ page: 0, residentId: 101 }),
        ),
      WAIT_OPTS,
    );
    await waitFor(
      () => expect(screen.queryByText('Nguyễn Văn An (HO-T0601 / T06-01)')).not.toBeNull(),
      WAIT_OPTS,
    );
  }, 30000);
});
