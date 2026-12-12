import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as residentApi from '../../../api/residentApi.js';
import ResidentManagementPage from '../pages/ResidentManagementPage.jsx';
import ResidencyChangesTab from './ResidencyChangesTab.jsx';

const EARLY_DATE = dayjs().date(5).format('YYYY-MM-DD');
const HOUSEHOLD_START = dayjs().date(10).format('YYYY-MM-DD');
const VALID_EFF_DATE = dayjs().date(18).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_HOUSEHOLDS = [
  {
    id: 1,
    code: 'HO-T0601',
    apartmentCode: 'T06-01',
    headResidentName: 'Nguyễn Văn An',
    status: 'ACTIVE',
    startDate: HOUSEHOLD_START,
  },
  {
    id: 2,
    code: 'HO-T0602',
    apartmentCode: 'T06-02',
    headResidentName: 'Trần Minh Đức',
    status: 'ACTIVE',
    startDate: HOUSEHOLD_START,
  },
];

const SAMPLE_APARTMENTS = [{ id: 10, code: 'T06-01', floorNumber: 6 }];

const SAMPLE_RESIDENTS = [
  {
    id: 101,
    householdId: 1,
    householdCode: 'HO-T0601',
    apartmentCode: 'T06-01',
    fullName: 'Nguyễn Văn An',
    dateOfBirth: '1990-05-15',
    gender: 'MALE',
    relationshipToHead: 'Chủ hộ',
    residenceType: 'PERMANENT',
    status: 'ACTIVE',
  },
  {
    id: 102,
    householdId: 1,
    householdCode: 'HO-T0601',
    apartmentCode: 'T06-01',
    fullName: 'Lê Thị Bình',
    dateOfBirth: '1993-08-20',
    gender: 'FEMALE',
    relationshipToHead: 'Vợ',
    residenceType: 'PERMANENT',
    status: 'ACTIVE',
  },
];

const SAMPLE_CHANGES = [
  {
    id: 501,
    residentId: 102,
    residentName: 'Lê Thị Bình',
    fromHouseholdId: null,
    fromHouseholdCode: null,
    toHouseholdId: 1,
    toHouseholdCode: 'HO-T0601',
    recordedByUserId: 1,
    recordedByUsername: 'admin',
    type: 'MOVE_IN',
    effectiveDate: HOUSEHOLD_START,
    reason: 'Đăng ký ban đầu',
    createdAt: '2026-12-10T08:00:00Z',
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

describe('ResidencyChangesTab and RecordResidencyChangeModal', () => {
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
          dispatchEvent() {
            return false;
          },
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
    const origGetComputedStyle = window.getComputedStyle.bind(window);
    window.getComputedStyle = (elt) => origGetComputedStyle(elt);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('loads residency changes, blocks toDate < fromDate client-side, and applies valid date filters', async () => {
    const listChangesSpy = vi.spyOn(residentApi, 'listResidencyChanges').mockResolvedValue({
      items: SAMPLE_CHANGES,
      page: 0,
      size: 20,
      totalItems: 1,
      totalPages: 1,
    });

    render(
      <ResidencyChangesTab
        households={SAMPLE_HOUSEHOLDS}
        apartments={SAMPLE_APARTMENTS}
        residents={SAMPLE_RESIDENTS}
        refreshVersion={0}
        focusResident={null}
        focusToken={0}
      />,
    );

    await waitFor(() => expect(screen.queryByText('Đăng ký ban đầu')).not.toBeNull(), WAIT_OPTS);
    expect(listChangesSpy).toHaveBeenCalledTimes(1);

    await pickDateInCurrentMonth(document.querySelector('#residencyChangeFilterForm_fromDate'), VALID_EFF_DATE);
    await pickDateInCurrentMonth(document.querySelector('#residencyChangeFilterForm_toDate'), EARLY_DATE);
    fireEvent.click(getButtonByText(document.body, 'Lọc lịch sử'));

    await waitFor(() => expect(screen.queryByText('Đến ngày không được trước từ ngày.')).not.toBeNull(), WAIT_OPTS);
    expect(listChangesSpy).toHaveBeenCalledTimes(1);

    await pickDateInCurrentMonth(document.querySelector('#residencyChangeFilterForm_fromDate'), EARLY_DATE);
    await pickDateInCurrentMonth(document.querySelector('#residencyChangeFilterForm_toDate'), VALID_EFF_DATE);
    fireEvent.click(getButtonByText(document.body, 'Lọc lịch sử'));

    await waitFor(
      () =>
        expect(listChangesSpy).toHaveBeenLastCalledWith(
          expect.objectContaining({ page: 0, fromDate: EARLY_DATE, toDate: VALID_EFF_DATE }),
        ),
      WAIT_OPTS,
    );
  }, 30000);

  it('clears toHouseholdId when switching TRANSFER -> MOVE_OUT, validates current household startDate, and reloads dropdowns', async () => {
    const listAllHhSpy = vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue(SAMPLE_APARTMENTS);
    const listAllResSpy = vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });
    const recordSpy = vi.spyOn(residentApi, 'recordResidencyChange').mockResolvedValue({
      id: 601,
      residentId: 102,
      residentName: 'Lê Thị Bình',
      type: 'MOVE_OUT',
      effectiveDate: VALID_EFF_DATE,
    });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Lê Thị Bình')).not.toBeNull(), WAIT_OPTS);

    const row = screen.getByText('Lê Thị Bình').closest('tr');
    fireEvent.click(getButtonByText(row, 'Biến đổi'));
    const modal = await screen.findByRole('dialog', { name: 'Ghi nhận biến đổi nhân khẩu' }, WAIT_OPTS);

    const typeSelect = modal.querySelector('#recordResidencyChangeForm_type').closest('.ant-select');
    fireEvent.mouseDown(typeSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText('Chuyển hộ (TRANSFER)', {}, WAIT_OPTS));
    await waitFor(() => expect(modal.querySelector('#recordResidencyChangeForm_toHouseholdId')).not.toBeNull(), WAIT_OPTS);

    const targetSelect = modal.querySelector('#recordResidencyChangeForm_toHouseholdId').closest('.ant-select');
    fireEvent.mouseDown(targetSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText(/HO-T0602 \(T06-02/, {}, WAIT_OPTS));

    fireEvent.mouseDown(typeSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText('Chuyển đi (MOVE_OUT)', {}, WAIT_OPTS));
    await waitFor(() => expect(modal.querySelector('#recordResidencyChangeForm_toHouseholdId')).toBeNull(), WAIT_OPTS);

    await pickDateInCurrentMonth(modal.querySelector('#recordResidencyChangeForm_effectiveDate'), EARLY_DATE);
    fireEvent.click(getButtonByText(modal, 'Ghi nhận biến đổi'));
    await waitFor(
      () => expect(within(modal).queryByText(/không được trước ngày bắt đầu của hộ/)).not.toBeNull(),
      WAIT_OPTS,
    );
    expect(recordSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(modal.querySelector('#recordResidencyChangeForm_effectiveDate'), VALID_EFF_DATE);
    fireEvent.click(getButtonByText(modal, 'Ghi nhận biến đổi'));

    await waitFor(() => expect(recordSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
    expect(recordSpy).toHaveBeenCalledWith(
      expect.objectContaining({
        residentId: 102,
        type: 'MOVE_OUT',
        toHouseholdId: null,
        effectiveDate: VALID_EFF_DATE,
      }),
    );
    await waitFor(() => expect(listAllResSpy.mock.calls.length).toBeGreaterThanOrEqual(2), WAIT_OPTS);
    await waitFor(() => expect(listAllHhSpy.mock.calls.length).toBeGreaterThanOrEqual(2), WAIT_OPTS);
  }, 45000);

  it('displays translated 409 conflict when attempting TRANSFER on active head resident', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue(SAMPLE_APARTMENTS);
    vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(residentApi, 'listResidents').mockResolvedValue({
      items: SAMPLE_RESIDENTS,
      page: 0,
      size: 20,
      totalItems: 2,
      totalPages: 1,
    });
    vi.spyOn(residentApi, 'recordResidencyChange').mockRejectedValue({
      response: {
        status: 409,
        data: {
          error: {
            code: 'CONFLICT',
            message: 'Cannot transfer the head resident of an ACTIVE household; change head or end household first',
          },
        },
      },
    });

    render(<ResidentManagementPage />);
    await waitFor(() => expect(screen.queryByText('Nguyễn Văn An')).not.toBeNull(), WAIT_OPTS);

    const headRow = screen.getByText('Nguyễn Văn An').closest('tr');
    fireEvent.click(getButtonByText(headRow, 'Biến đổi'));
    const modal = await screen.findByRole('dialog', { name: 'Ghi nhận biến đổi nhân khẩu' }, WAIT_OPTS);

    const typeSelect = modal.querySelector('#recordResidencyChangeForm_type').closest('.ant-select');
    fireEvent.mouseDown(typeSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText('Chuyển hộ (TRANSFER)', {}, WAIT_OPTS));
    await waitFor(() => expect(modal.querySelector('#recordResidencyChangeForm_toHouseholdId')).not.toBeNull(), WAIT_OPTS);

    const targetSelect = modal.querySelector('#recordResidencyChangeForm_toHouseholdId').closest('.ant-select');
    fireEvent.mouseDown(targetSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText(/HO-T0602 \(T06-02/, {}, WAIT_OPTS));

    await pickDateInCurrentMonth(modal.querySelector('#recordResidencyChangeForm_effectiveDate'), VALID_EFF_DATE);
    fireEvent.click(getButtonByText(modal, 'Ghi nhận biến đổi'));

    await waitFor(
      () => expect(within(modal).queryByText(/chủ hộ của hộ đang cư trú/)).not.toBeNull(),
      WAIT_OPTS,
    );
  }, 30000);
});
