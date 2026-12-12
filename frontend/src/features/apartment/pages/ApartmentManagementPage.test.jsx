import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as apartmentApi from '../../../api/apartmentApi.js';
import ApartmentManagementPage from './ApartmentManagementPage.jsx';

const SAMPLE_FLOORS = [
  { id: 1, number: 1, type: 'KIOT' },
  { id: 2, number: 2, type: 'PODIUM' },
  { id: 6, number: 6, type: 'RESIDENTIAL' },
  { id: 30, number: 30, type: 'PENTHOUSE' },
];

function makeApartment(id, code, floorNumber, type, status, overrides = {}) {
  return {
    id,
    floorId: floorNumber,
    floorNumber,
    code,
    area: 75.5,
    type,
    status,
    deleted: false,
    activeHouseholdId: null,
    activeHouseholdCode: null,
    createdAt: '2026-12-01T08:00:00Z',
    updatedAt: '2026-12-01T08:00:00Z',
    ...overrides,
  };
}

const SAMPLE_APARTMENTS = [
  makeApartment(11, 'T06-01', 6, 'STANDARD', 'OCCUPIED', {
    activeHouseholdId: 5,
    activeHouseholdCode: 'HO-T0601',
  }),
  makeApartment(12, 'T06-02', 6, 'STANDARD', 'VACANT'),
  makeApartment(13, 'T06-03', 6, 'STANDARD', 'VACANT', { deleted: true }),
];

function getButtonByText(container, text) {
  const buttons = Array.from(container.querySelectorAll('button'));
  const found = buttons.find((btn) => btn.textContent.replace(/\s+/g, ' ').trim() === text);
  if (!found) {
    throw new Error(`Button "${text}" not found`);
  }
  return found;
}

describe('ApartmentManagementPage', () => {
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

  it('loads floors and apartments, paginates to page=1, and resets page=0 with includeDeleted', async () => {
    vi.spyOn(apartmentApi, 'listFloors').mockResolvedValue(SAMPLE_FLOORS);
    const listSpy = vi.spyOn(apartmentApi, 'listApartments').mockResolvedValue({
      items: SAMPLE_APARTMENTS,
      page: 0,
      size: 20,
      totalItems: 30,
      totalPages: 2,
    });

    render(<ApartmentManagementPage />);
    await waitFor(() => expect(screen.queryByText('T06-01')).not.toBeNull());
    expect(listSpy).toHaveBeenCalledWith(
      expect.objectContaining({ page: 0, size: 20, sort: 'code,asc', includeDeleted: false }),
    );

    fireEvent.click(screen.getByTitle('2'));
    await waitFor(() => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 })));

    fireEvent.change(screen.getByPlaceholderText('Ví dụ: T06-01'), { target: { value: 'T06' } });
    fireEvent.click(screen.getByLabelText('Hiển thị căn hộ đã xóa'));
    fireEvent.click(getButtonByText(document, 'Lọc'));

    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 0, keyword: 'T06', includeDeleted: true }),
      );
    });
  }, 15000);

  it('creates apartment with PODIUM disabled, auto-matches FloorType, and handles 409 duplicate code', async () => {
    vi.spyOn(apartmentApi, 'listFloors').mockResolvedValue(SAMPLE_FLOORS);
    vi.spyOn(apartmentApi, 'listApartments').mockResolvedValue({
      items: SAMPLE_APARTMENTS,
      page: 0,
      size: 20,
      totalItems: 3,
      totalPages: 1,
    });
    const createSpy = vi
      .spyOn(apartmentApi, 'createApartment')
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: { error: { code: 'CONFLICT', message: 'Apartment code already exists' } },
        },
      })
      .mockResolvedValueOnce(makeApartment(19, 'T06-09', 6, 'STANDARD', 'VACANT', { area: 82.5 }));

    render(<ApartmentManagementPage />);
    await waitFor(() => expect(screen.queryByText('T06-01')).not.toBeNull());

    fireEvent.click(getButtonByText(document, 'Tạo mới căn hộ'));
    let modal = null;
    await waitFor(() => {
      modal = document.querySelector('.ant-modal-content');
      expect(modal).not.toBeNull();
    });

    const floorCombo = within(modal).getByLabelText('Tầng');
    fireEvent.mouseDown(floorCombo);
    await waitFor(() => {
      const podiumOption = document.querySelector('.ant-select-item-option-disabled');
      expect(podiumOption).not.toBeNull();
      expect(podiumOption.textContent).toContain('Tầng 2');
    });
    const resOption = Array.from(document.querySelectorAll('.ant-select-item-option')).find((el) =>
      el.textContent.includes('Tầng 6'),
    );
    fireEvent.click(resOption);

    await waitFor(() => {
      expect(modal.textContent).toContain('Tiêu chuẩn (STANDARD)');
    });

    fireEvent.change(within(modal).getByLabelText('Mã căn hộ'), { target: { value: 'T06-09' } });
    const createAreaInput = within(modal).getByLabelText('Diện tích (m²)');
    fireEvent.change(createAreaInput, { target: { value: '82.50' } });
    fireEvent.blur(createAreaInput);

    fireEvent.click(getButtonByText(modal, 'Tạo căn hộ'));
    await waitFor(() => {
      expect(within(modal).queryByText(/Mã căn hộ đã tồn tại/i)).not.toBeNull();
    });

    fireEvent.click(getButtonByText(modal, 'Tạo căn hộ'));
    await waitFor(() => {
      expect(screen.queryByText(/Đã tạo mới căn hộ "T06-09" thành công/i)).not.toBeNull();
    });
    expect(createSpy).toHaveBeenLastCalledWith({
      floorId: 6,
      code: 'T06-09',
      area: 82.5,
      type: 'STANDARD',
      status: 'VACANT',
    });
  }, 25000);

  it('edits apartment locking type from apartment.type even when floors list is empty and shows 409 conflict', async () => {
    vi.spyOn(apartmentApi, 'listFloors').mockRejectedValue(new Error('floors offline'));
    vi.spyOn(apartmentApi, 'listApartments').mockResolvedValue({
      items: SAMPLE_APARTMENTS,
      page: 0,
      size: 20,
      totalItems: 3,
      totalPages: 1,
    });
    const updateSpy = vi
      .spyOn(apartmentApi, 'updateApartment')
      .mockRejectedValueOnce({
        response: {
          status: 409,
          data: {
            error: {
              code: 'CONFLICT',
              message: 'Cannot change status of an apartment with an active household',
            },
          },
        },
      })
      .mockResolvedValueOnce(makeApartment(11, 'T06-01', 6, 'STANDARD', 'OCCUPIED', { area: 90 }));

    render(<ApartmentManagementPage />);
    await waitFor(() => expect(screen.queryByText('T06-01')).not.toBeNull());

    const occupiedRow = screen.getByText('T06-01').closest('tr');
    fireEvent.click(getButtonByText(occupiedRow, 'Sửa'));

    let modal = null;
    await waitFor(() => {
      modal = document.querySelector('.ant-modal-content');
      expect(modal).not.toBeNull();
      expect(modal.textContent).toContain('Tiêu chuẩn (STANDARD)');
    });

    const editAreaInput = within(modal).getByLabelText('Diện tích (m²)');
    fireEvent.change(editAreaInput, { target: { value: '90' } });
    fireEvent.blur(editAreaInput);
    fireEvent.click(getButtonByText(modal, 'Lưu cập nhật'));
    await waitFor(() => {
      expect(modal.textContent).toContain('Không thể đổi trạng thái sang Trống hoặc Chưa bàn giao');
    });

    fireEvent.click(getButtonByText(modal, 'Lưu cập nhật'));
    await waitFor(() => {
      expect(screen.queryByText(/Đã cập nhật căn hộ "T06-01" thành công/i)).not.toBeNull();
    });
    expect(updateSpy).toHaveBeenLastCalledWith(11, {
      area: 90,
      type: 'STANDARD',
      status: 'OCCUPIED',
    });
  }, 15000);

  it('disables Delete when activeHouseholdId is set, soft-deletes vacant, restores deleted, and opens Detail', async () => {
    vi.spyOn(apartmentApi, 'listFloors').mockResolvedValue(SAMPLE_FLOORS);
    vi.spyOn(apartmentApi, 'listApartments').mockResolvedValue({
      items: SAMPLE_APARTMENTS,
      page: 0,
      size: 20,
      totalItems: 3,
      totalPages: 1,
    });
    const deleteSpy = vi.spyOn(apartmentApi, 'deleteApartment').mockResolvedValue(null);
    const restoreSpy = vi.spyOn(apartmentApi, 'restoreApartment').mockResolvedValue(SAMPLE_APARTMENTS[1]);
    const detailSpy = vi.spyOn(apartmentApi, 'getApartmentById').mockResolvedValue(SAMPLE_APARTMENTS[2]);

    render(<ApartmentManagementPage />);
    await waitFor(() => expect(screen.queryByText('T06-01')).not.toBeNull());

    const occupiedRow = screen.getByText('T06-01').closest('tr');
    expect(getButtonByText(occupiedRow, 'Xóa').disabled).toBe(true);

    const vacantRow = screen.getByText('T06-02').closest('tr');
    fireEvent.click(getButtonByText(vacantRow, 'Xóa'));
    let confirmBtn = null;
    await waitFor(() => {
      confirmBtn = document.querySelector('.ant-popconfirm-buttons .ant-btn-primary');
      expect(confirmBtn).not.toBeNull();
    });
    fireEvent.click(confirmBtn);
    await waitFor(() => expect(deleteSpy).toHaveBeenCalledWith(12));

    const deletedRow = screen.getByText('T06-03').closest('tr');
    fireEvent.click(getButtonByText(deletedRow, 'Khôi phục'));
    await waitFor(() => {
      const popBtns = document.querySelectorAll('.ant-popconfirm-buttons .ant-btn-primary');
      confirmBtn = popBtns[popBtns.length - 1];
      expect(confirmBtn).not.toBeNull();
    });
    fireEvent.click(confirmBtn);
    await waitFor(() => expect(restoreSpy).toHaveBeenCalledWith(13));

    fireEvent.click(getButtonByText(deletedRow, 'Chi tiết'));
    await waitFor(() => {
      expect(detailSpy).toHaveBeenCalledWith(13);
      expect(screen.queryByText('Đã xóa mềm')).not.toBeNull();
    });
  }, 25000);
});
