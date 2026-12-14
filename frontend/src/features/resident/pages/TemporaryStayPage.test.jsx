import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as residentApi from '../../../api/residentApi.js';
import * as temporaryStayApi from '../../../api/temporaryStayApi.js';
import TemporaryStayPage from './TemporaryStayPage.jsx';

const DOB_SAFE = dayjs().date(1).format('YYYY-MM-DD');
const EARLY_DATE = dayjs().date(5).format('YYYY-MM-DD');
const HOUSEHOLD_START = dayjs().date(10).format('YYYY-MM-DD');
const VALID_FROM = dayjs().date(14).format('YYYY-MM-DD');
const VALID_TO = dayjs().date(22).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_HOUSEHOLDS = [
  { id: 1, code: 'HO-T0601', apartmentCode: 'T06-01', status: 'ACTIVE', startDate: HOUSEHOLD_START },
  { id: 2, code: 'HO-T0701-CU', apartmentCode: 'T07-01', status: 'ENDED', startDate: '2025-01-01' },
];

const SAMPLE_RESIDENTS = [
  {
    id: 101, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Nguyễn Thường Trú',
    dateOfBirth: '1990-05-15', residenceType: 'PERMANENT', status: 'ACTIVE', deleted: false,
  },
  {
    id: 102, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Lê Tạm Trú',
    dateOfBirth: '1996-03-10', residenceType: 'TEMPORARY', status: 'ACTIVE', deleted: false,
  },
];

const SAMPLE_RESIDENCES = [
  {
    id: 501, residentId: 102, residentName: 'Lê Tạm Trú', householdId: 1, householdCode: 'HO-T0601',
    apartmentCode: 'T06-01', fromDate: VALID_FROM, toDate: VALID_TO, permanentAddress: 'Hải Phòng',
    reason: 'Công tác', status: 'ACTIVE', createdAt: '2026-12-10T08:00:00Z', updatedAt: '2026-12-10T08:00:00Z',
  },
  {
    id: 502, residentId: 102, residentName: 'Lê Đã Kết Thúc', householdId: 1, householdCode: 'HO-T0601',
    apartmentCode: 'T06-01', fromDate: '2026-01-01', toDate: '2026-02-01', permanentAddress: 'Nam Định',
    reason: 'Học tập', status: 'ENDED', createdAt: '2026-01-01T08:00:00Z', updatedAt: '2026-02-01T08:00:00Z',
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

async function findModalByTitle(titleText) {
  return waitFor(() => {
    const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((el) =>
      el.textContent.includes(titleText),
    );
    expect(found).toBeTruthy();
    return found;
  }, WAIT_OPTS);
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

describe('TemporaryStayPage (TemporaryResidence workflows)', () => {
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

  it('loads temporary residences even when dropdowns fail, blocks toDate < fromDate, filters and paginates', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockRejectedValue(new Error('offline'));
    vi.spyOn(residentApi, 'listAllApartments').mockRejectedValue(new Error('offline'));
    vi.spyOn(residentApi, 'listAllResidents').mockRejectedValue(new Error('offline'));
    const listSpy = vi.spyOn(temporaryStayApi, 'listTemporaryResidences').mockResolvedValue({
      items: SAMPLE_RESIDENCES, page: 0, size: 20, totalItems: 25, totalPages: 2,
    });

    render(<TemporaryStayPage />);
    await waitFor(() => expect(screen.queryByText('Lê Tạm Trú')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, sort: 'fromDate,desc' }));

    fireEvent.click(document.querySelector('.ant-pagination-item-2'));
    await waitFor(() => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })), WAIT_OPTS);

    await pickDateInCurrentMonth(document.querySelector('#tempResidenceFilterForm_fromDate'), VALID_TO);
    await pickDateInCurrentMonth(document.querySelector('#tempResidenceFilterForm_toDate'), VALID_FROM);
    const callCountBeforeBadFilter = listSpy.mock.calls.length;
    fireEvent.click(getButtonByText(document.body, 'Tìm kiếm'));
    await waitFor(() => expect(screen.queryByText('Đến ngày không được trước từ ngày.')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledTimes(callCountBeforeBadFilter);

    await pickDateInCurrentMonth(document.querySelector('#tempResidenceFilterForm_fromDate'), VALID_FROM);
    await pickDateInCurrentMonth(document.querySelector('#tempResidenceFilterForm_toDate'), VALID_TO);
    fireEvent.change(screen.getByPlaceholderText('Nhập tên, CCCD, địa chỉ...'), { target: { value: 'Hải Phòng' } });
    fireEvent.click(getButtonByText(document.body, 'Tìm kiếm'));
    await waitFor(
      () => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 0, keyword: 'Hải Phòng' })),
      WAIT_OPTS,
    );
  }, 45000);

  it('supports NEW and EXISTING modes in CreateTemporaryResidenceModal, validates dates, handles 409, and refreshes residents', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    const listAllResSpy = vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(temporaryStayApi, 'listTemporaryResidences').mockResolvedValue({
      items: SAMPLE_RESIDENCES, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    const createSpy = vi
      .spyOn(temporaryStayApi, 'createTemporaryResidence')
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Resident already has an overlapping ACTIVE temporary residence' } } },
      })
      .mockResolvedValueOnce({ ...SAMPLE_RESIDENCES[0], id: 601, residentName: 'Khách Mới' });

    render(<TemporaryStayPage />);
    await waitFor(() => expect(screen.queryByText('Lê Tạm Trú')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(document.body, 'Đăng ký tạm trú'));
    const modal = await findModalByTitle('Đăng ký tạm trú');

    fireEvent.click(within(modal).getByText('Nhân khẩu tạm trú đã có'));
    await waitFor(() => expect(modal.querySelector('#createTempResidenceForm_fullName')).toBeNull(), WAIT_OPTS);
    const resSelect = modal.querySelector('#createTempResidenceForm_residentId').closest('.ant-select');
    fireEvent.mouseDown(resSelect.querySelector('.ant-select-selector'));
    const tempOption = await screen.findByText('Lê Tạm Trú (HO-T0601 / T06-01)', {}, WAIT_OPTS);
    expect(screen.queryByText('Nguyễn Thường Trú (HO-T0601 / T06-01)')).toBeNull();
    fireEvent.click(tempOption);

    const hhSelect = modal.querySelector('#createTempResidenceForm_householdId').closest('.ant-select');
    fireEvent.mouseDown(hhSelect.querySelector('.ant-select-selector'));
    fireEvent.click(await screen.findByText(/HO-T0601 \(T06-01/, {}, WAIT_OPTS));
    await pickDateInCurrentMonth(modal.querySelector('#createTempResidenceForm_fromDate'), VALID_FROM);
    await pickDateInCurrentMonth(modal.querySelector('#createTempResidenceForm_toDate'), VALID_TO);
    fireEvent.change(modal.querySelector('#createTempResidenceForm_permanentAddress'), { target: { value: 'Hải Phòng' } });
    fireEvent.change(modal.querySelector('#createTempResidenceForm_reason'), { target: { value: 'Gia hạn' } });
    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm trú'));
    await waitFor(() => expect(within(modal).queryByText(/chồng khoảng thời gian/)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(within(modal).getByText('Tạo nhân khẩu tạm trú mới'));
    await waitFor(() => expect(modal.querySelector('#createTempResidenceForm_fullName')).not.toBeNull(), WAIT_OPTS);
    fireEvent.change(modal.querySelector('#createTempResidenceForm_fullName'), { target: { value: 'Khách Mới' } });
    await pickDateInCurrentMonth(modal.querySelector('#createTempResidenceForm_dateOfBirth'), DOB_SAFE);
    await pickDateInCurrentMonth(modal.querySelector('#createTempResidenceForm_fromDate'), EARLY_DATE);
    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm trú'));
    await waitFor(() => expect(within(modal).queryByText(/không được trước ngày bắt đầu của hộ/)).not.toBeNull(), WAIT_OPTS);
    expect(createSpy).toHaveBeenCalledTimes(1);

    await pickDateInCurrentMonth(modal.querySelector('#createTempResidenceForm_fromDate'), VALID_FROM);
    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm trú'));
    await waitFor(() => expect(createSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
    expect(createSpy).toHaveBeenLastCalledWith(expect.objectContaining({ residentId: null, fullName: 'Khách Mới' }));
    await waitFor(() => expect(listAllResSpy.mock.calls.length).toBeGreaterThanOrEqual(2), WAIT_OPTS);
  }, 45000);

  it('ends and cancels ACTIVE temporary residences via Popconfirm and hides actions on ENDED rows', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(temporaryStayApi, 'listTemporaryResidences').mockResolvedValue({
      items: SAMPLE_RESIDENCES, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    const endSpy = vi.spyOn(temporaryStayApi, 'endTemporaryResidence').mockResolvedValue({ ...SAMPLE_RESIDENCES[0], status: 'ENDED' });
    const cancelSpy = vi.spyOn(temporaryStayApi, 'cancelTemporaryResidence').mockResolvedValue({ ...SAMPLE_RESIDENCES[0], status: 'CANCELLED' });

    render(<TemporaryStayPage />);
    await waitFor(() => expect(screen.queryByText('Lê Tạm Trú')).not.toBeNull(), WAIT_OPTS);

    const endedRow = screen.getByText('Lê Đã Kết Thúc').closest('tr');
    expect(endedRow.textContent.includes('Chuyển thường trú')).toBe(false);

    const activeRow = screen.getByText('Lê Tạm Trú').closest('tr');
    fireEvent.click(getButtonByText(activeRow, 'Kết thúc'));
    fireEvent.click(await screen.findByText('Xác nhận kết thúc', {}, WAIT_OPTS));
    await waitFor(() => expect(endSpy).toHaveBeenCalledWith(501), WAIT_OPTS);
    await waitFor(() => {
      const cancelBtn = getButtonByText(screen.getByText('Lê Tạm Trú').closest('tr'), 'Hủy');
      expect(cancelBtn.className.includes('ant-btn-loading')).toBe(false);
    }, WAIT_OPTS);

    fireEvent.click(getButtonByText(screen.getByText('Lê Tạm Trú').closest('tr'), 'Hủy'));
    fireEvent.click(await screen.findByText('Xác nhận hủy', {}, WAIT_OPTS));
    await waitFor(() => expect(cancelSpy).toHaveBeenCalledWith(501), WAIT_OPTS);
  }, 45000);

  it('validates effectiveDate in ConvertPermanentModal, handles 409, and converts successfully', async () => {
    vi.spyOn(residentApi, 'listAllHouseholds').mockResolvedValue(SAMPLE_HOUSEHOLDS);
    vi.spyOn(residentApi, 'listAllApartments').mockResolvedValue([]);
    const listAllResSpy = vi.spyOn(residentApi, 'listAllResidents').mockResolvedValue(SAMPLE_RESIDENTS);
    vi.spyOn(temporaryStayApi, 'listTemporaryResidences').mockResolvedValue({
      items: SAMPLE_RESIDENCES, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    const convertSpy = vi
      .spyOn(temporaryStayApi, 'convertTemporaryResidenceToPermanent')
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Resident is already PERMANENT' } } },
      })
      .mockResolvedValueOnce({ ...SAMPLE_RESIDENCES[0], status: 'ENDED' });

    render(<TemporaryStayPage />);
    await waitFor(() => expect(screen.queryByText('Lê Tạm Trú')).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(screen.getByText('Lê Tạm Trú').closest('tr'), 'Chuyển thường trú'));
    const modal = await findModalByTitle('Chuyển nhân khẩu tạm trú sang thường trú');

    await pickDateInCurrentMonth(modal.querySelector('#convertPermanentForm_effectiveDate'), EARLY_DATE);
    fireEvent.click(getButtonByText(modal, 'Xác nhận chuyển thường trú'));
    await waitFor(() => expect(within(modal).queryByText(/không được trước ngày bắt đầu của hộ/)).not.toBeNull(), WAIT_OPTS);
    expect(convertSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(modal.querySelector('#convertPermanentForm_effectiveDate'), VALID_FROM);
    fireEvent.click(getButtonByText(modal, 'Xác nhận chuyển thường trú'));
    await waitFor(() => expect(within(modal).queryByText(/đã là thường trú/)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(modal, 'Xác nhận chuyển thường trú'));
    await waitFor(() => expect(convertSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
    await waitFor(() => expect(listAllResSpy.mock.calls.length).toBeGreaterThanOrEqual(2), WAIT_OPTS);
  }, 45000);
});
