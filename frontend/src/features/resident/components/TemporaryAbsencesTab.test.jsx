import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import dayjs from 'dayjs';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as temporaryStayApi from '../../../api/temporaryStayApi.js';
import CreateTemporaryAbsenceModal from './CreateTemporaryAbsenceModal.jsx';
import TemporaryAbsencesTab from './TemporaryAbsencesTab.jsx';

const HOUSEHOLD_START = dayjs().date(10).format('YYYY-MM-DD');
const VALID_FROM = dayjs().date(14).format('YYYY-MM-DD');
const VALID_TO = dayjs().date(22).format('YYYY-MM-DD');
const WAIT_OPTS = { timeout: 5000 };

const SAMPLE_HOUSEHOLDS = [
  { id: 1, code: 'HO-T0601', apartmentCode: 'T06-01', status: 'ACTIVE', startDate: HOUSEHOLD_START },
  { id: 2, code: 'HO-T0701-CU', apartmentCode: 'T07-01', status: 'ENDED', startDate: '2025-01-01' },
];

const SAMPLE_APARTMENTS = [{ id: 10, code: 'T06-01', floorNumber: 6 }];

const SAMPLE_RESIDENTS = [
  {
    id: 101, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Nguyễn Thường Trú',
    dateOfBirth: '1990-05-15', residenceType: 'PERMANENT', status: 'ACTIVE', deleted: false,
  },
  {
    id: 102, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Lê Tạm Trú',
    dateOfBirth: '1996-03-10', residenceType: 'TEMPORARY', status: 'ACTIVE', deleted: false,
  },
  {
    id: 103, householdId: 1, householdCode: 'HO-T0601', apartmentCode: 'T06-01', fullName: 'Trần Chuyển Đi',
    dateOfBirth: '1992-01-01', residenceType: 'PERMANENT', status: 'MOVED_OUT', deleted: false,
  },
  {
    id: 104, householdId: 2, householdCode: 'HO-T0701-CU', apartmentCode: 'T07-01', fullName: 'Phạm Hộ Kết Thúc',
    dateOfBirth: '1988-01-01', residenceType: 'PERMANENT', status: 'ACTIVE', deleted: false,
  },
];

const SAMPLE_ABSENCES = [
  {
    id: 701, residentId: 101, residentName: 'Nguyễn Thường Trú', householdId: 1, apartmentCode: 'T06-01',
    fromDate: VALID_FROM, toDate: VALID_TO, destination: 'Đà Nẵng', reason: 'Công tác',
    status: 'ACTIVE', createdAt: '2026-12-10T08:00:00Z', updatedAt: '2026-12-10T08:00:00Z',
  },
  {
    id: 702, residentId: 101, residentName: 'Nguyễn Đã Hủy', householdId: 1, apartmentCode: 'T06-01',
    fromDate: '2026-01-01', toDate: '2026-01-15', destination: 'Huế', reason: 'Du lịch',
    status: 'CANCELLED', createdAt: '2026-01-01T08:00:00Z', updatedAt: '2026-01-02T08:00:00Z',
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

describe('TemporaryAbsencesTab and CreateTemporaryAbsenceModal', () => {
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

  it('loads temporary absences, blocks toDate < fromDate client-side, and applies status/apartment/date filters', async () => {
    const listSpy = vi.spyOn(temporaryStayApi, 'listTemporaryAbsences').mockResolvedValue({
      items: SAMPLE_ABSENCES, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });

    render(
      <TemporaryAbsencesTab
        households={SAMPLE_HOUSEHOLDS}
        apartments={SAMPLE_APARTMENTS}
        residents={SAMPLE_RESIDENTS}
        refreshVersion={0}
        onMutated={vi.fn()}
      />,
    );

    await waitFor(() => expect(screen.queryByText('Đà Nẵng')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledTimes(1);

    await pickDateInCurrentMonth(document.querySelector('#tempAbsenceFilterForm_fromDate'), VALID_TO);
    await pickDateInCurrentMonth(document.querySelector('#tempAbsenceFilterForm_toDate'), VALID_FROM);
    fireEvent.click(getButtonByText(document.body, 'Tìm kiếm'));
    await waitFor(() => expect(screen.queryByText('Đến ngày không được trước từ ngày.')).not.toBeNull(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledTimes(1);

    await pickDateInCurrentMonth(document.querySelector('#tempAbsenceFilterForm_fromDate'), VALID_FROM);
    await pickDateInCurrentMonth(document.querySelector('#tempAbsenceFilterForm_toDate'), VALID_TO);
    const statusSelect = document.querySelector('#tempAbsenceFilterForm_status').closest('.ant-select');
    fireEvent.mouseDown(statusSelect.querySelector('.ant-select-selector'));
    const activeStatusOpt = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-select-item-option-content')).find(
        (el) => el.textContent.trim() === 'Đang hiệu lực (ACTIVE)',
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    fireEvent.click(activeStatusOpt);
    fireEvent.click(getButtonByText(document.body, 'Tìm kiếm'));

    await waitFor(
      () =>
        expect(listSpy).toHaveBeenLastCalledWith(
          expect.objectContaining({ page: 0, status: 'ACTIVE', fromDate: VALID_FROM, toDate: VALID_TO }),
        ),
      WAIT_OPTS,
    );
  }, 40000);

  it('filters only PERMANENT ACTIVE residents in ACTIVE households, blocks toDate < fromDate, handles 409, and submits', async () => {
    const onCreated = vi.fn();
    const createSpy = vi
      .spyOn(temporaryStayApi, 'createTemporaryAbsence')
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Resident already has an overlapping ACTIVE temporary absence' } } },
      })
      .mockResolvedValueOnce({ ...SAMPLE_ABSENCES[0], id: 710 });

    render(
      <CreateTemporaryAbsenceModal
        open
        residents={SAMPLE_RESIDENTS}
        households={SAMPLE_HOUSEHOLDS}
        onClose={vi.fn()}
        onCreated={onCreated}
      />,
    );

    const modal = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((el) =>
        el.textContent.includes('Đăng ký tạm vắng'),
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);

    const resSelect = modal.querySelector('#createTempAbsenceForm_residentId').closest('.ant-select');
    fireEvent.mouseDown(resSelect.querySelector('.ant-select-selector'));
    const validOpt = await screen.findByText(/Nguyễn Thường Trú \(T06-01/, {}, WAIT_OPTS);
    expect(screen.queryByText(/Lê Tạm Trú/)).toBeNull();
    expect(screen.queryByText(/Trần Chuyển Đi/)).toBeNull();
    expect(screen.queryByText(/Phạm Hộ Kết Thúc/)).toBeNull();
    fireEvent.click(validOpt);

    await pickDateInCurrentMonth(modal.querySelector('#createTempAbsenceForm_fromDate'), VALID_TO);
    await pickDateInCurrentMonth(modal.querySelector('#createTempAbsenceForm_toDate'), VALID_FROM);
    fireEvent.change(modal.querySelector('#createTempAbsenceForm_destination'), { target: { value: 'Đà Nẵng' } });
    fireEvent.change(modal.querySelector('#createTempAbsenceForm_reason'), { target: { value: 'Công tác' } });
    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm vắng'));
    await waitFor(() => expect(within(modal).queryByText('Đến ngày không được trước từ ngày.')).not.toBeNull(), WAIT_OPTS);
    expect(createSpy).not.toHaveBeenCalled();

    await pickDateInCurrentMonth(modal.querySelector('#createTempAbsenceForm_fromDate'), VALID_FROM);
    await pickDateInCurrentMonth(modal.querySelector('#createTempAbsenceForm_toDate'), VALID_TO);
    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm vắng'));
    await waitFor(() => expect(within(modal).queryByText(/chồng khoảng thời gian/)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(modal, 'Lưu đăng ký tạm vắng'));
    await waitFor(() => expect(onCreated).toHaveBeenCalledTimes(1), WAIT_OPTS);
    expect(createSpy).toHaveBeenLastCalledWith({
      residentId: 101,
      fromDate: VALID_FROM,
      toDate: VALID_TO,
      destination: 'Đà Nẵng',
      reason: 'Công tác',
    });
  }, 40000);

  it('ends and cancels ACTIVE temporary absences via Popconfirm and displays 409 error on failure', async () => {
    const onMutated = vi.fn();
    vi.spyOn(temporaryStayApi, 'listTemporaryAbsences').mockResolvedValue({
      items: SAMPLE_ABSENCES, page: 0, size: 20, totalItems: 2, totalPages: 1,
    });
    const endSpy = vi
      .spyOn(temporaryStayApi, 'endTemporaryAbsence')
      .mockRejectedValueOnce({
        response: { status: 409, data: { error: { code: 'CONFLICT', message: 'Only ACTIVE temporary absence can be ended' } } },
      })
      .mockResolvedValueOnce({ ...SAMPLE_ABSENCES[0], status: 'ENDED' });
    const cancelSpy = vi.spyOn(temporaryStayApi, 'cancelTemporaryAbsence').mockResolvedValue({ ...SAMPLE_ABSENCES[0], status: 'CANCELLED' });

    render(
      <TemporaryAbsencesTab
        households={SAMPLE_HOUSEHOLDS}
        apartments={SAMPLE_APARTMENTS}
        residents={SAMPLE_RESIDENTS}
        refreshVersion={0}
        onMutated={onMutated}
      />,
    );

    await waitFor(() => expect(screen.queryByText('Nguyễn Thường Trú')).not.toBeNull(), WAIT_OPTS);
    expect(screen.getByText('Nguyễn Đã Hủy').closest('tr').textContent.includes('Kết thúc')).toBe(false);

    fireEvent.click(getButtonByText(screen.getByText('Nguyễn Thường Trú').closest('tr'), 'Kết thúc'));
    fireEvent.click(await screen.findByText('Xác nhận kết thúc', {}, WAIT_OPTS));
    await waitFor(() => expect(screen.queryByText(/Chỉ đợt tạm vắng đang hiệu lực/)).not.toBeNull(), WAIT_OPTS);

    fireEvent.click(getButtonByText(screen.getByText('Nguyễn Thường Trú').closest('tr'), 'Kết thúc'));
    fireEvent.click(await screen.findByText('Xác nhận kết thúc', {}, WAIT_OPTS));
    await waitFor(() => expect(endSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
    await waitFor(() => {
      expect(onMutated).toHaveBeenCalledTimes(1);
      const cancelBtn = getButtonByText(screen.getByText('Nguyễn Thường Trú').closest('tr'), 'Hủy');
      expect(cancelBtn.className.includes('ant-btn-loading')).toBe(false);
    }, WAIT_OPTS);

    fireEvent.click(getButtonByText(screen.getByText('Nguyễn Thường Trú').closest('tr'), 'Hủy'));
    fireEvent.click(await screen.findByText('Xác nhận hủy', {}, WAIT_OPTS));
    await waitFor(() => expect(cancelSpy).toHaveBeenCalledWith(701), WAIT_OPTS);
  }, 40000);
});
