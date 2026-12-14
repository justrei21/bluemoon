import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as complaintApi from '../../../api/complaintApi.js';
import AdminComplaintsPage from './AdminComplaintsPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

const OPEN = {
  id: 5, householdId: 3, apartmentCode: 'T07-01', createdByUserId: 10, title: 'Mất nước tầng 7',
  content: 'Mất nước từ sáng', category: 'FACILITY', status: 'OPEN', adminResponse: null,
  handledByUserId: null, handledAt: null, createdAt: '2026-12-14T01:00:00Z', updatedAt: '2026-12-14T01:00:00Z',
};
const CLOSED = { ...OPEN, id: 6, title: 'Ồn ào ban đêm', status: 'CLOSED', adminResponse: 'Đã nhắc nhở' };

function page(items) {
  return { items, page: 0, size: 20, totalItems: items.length, totalPages: 1 };
}

async function findModal(title) {
  return waitFor(() => {
    const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((el) =>
      el.textContent.includes(title),
    );
    expect(found).toBeTruthy();
    return found;
  }, WAIT_OPTS);
}

describe('AdminComplaintsPage', () => {
  let listSpy;

  beforeAll(() => {
    if (typeof window.matchMedia !== 'function') {
      Object.defineProperty(window, 'matchMedia', {
        writable: true,
        value: (query) => ({
          matches: false, media: query, onchange: null, addListener() {}, removeListener() {},
          addEventListener() {}, removeEventListener() {}, dispatchEvent: () => false,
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

  beforeEach(() => {
    listSpy = vi.spyOn(complaintApi, 'listAdminComplaints').mockImplementation(async ({ status }) =>
      page(status === 'CLOSED' ? [CLOSED] : [OPEN]),
    );
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('loads OPEN complaints by default and reloads with the selected status and keyword', async () => {
    render(<AdminComplaintsPage />);

    await waitFor(() => expect(screen.getByText('Mất nước tầng 7')).toBeTruthy(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, status: 'OPEN' }));

    fireEvent.click(screen.getByText('Đã đóng'));
    await waitFor(() => expect(screen.getByText('Ồn ào ban đêm')).toBeTruthy(), WAIT_OPTS);
    expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'CLOSED' }));

    const search = screen.getByPlaceholderText('Tìm theo tiêu đề / nội dung');
    fireEvent.change(search, { target: { value: ' ồn ' } });
    fireEvent.keyDown(search, { key: 'Enter', code: 'Enter', keyCode: 13 });
    await waitFor(
      () => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ keyword: 'ồn' })),
      WAIT_OPTS,
    );
  });

  it('requires a response to resolve, then sends status and adminResponse', async () => {
    vi.spyOn(complaintApi, 'getAdminComplaint').mockResolvedValue(OPEN);
    const updateSpy = vi.spyOn(complaintApi, 'updateAdminComplaint').mockResolvedValue({ ...OPEN, status: 'RESOLVED' });
    render(<AdminComplaintsPage />);

    await waitFor(() => expect(screen.getByText('Xử lý')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Xử lý').closest('button'));
    const modal = await findModal('Xử lý phản ánh');

    fireEvent.mouseDown(within(modal).getByRole('combobox'));
    const option = await waitFor(() => {
      const found = Array.from(document.querySelectorAll('.ant-select-item-option')).find(
        (el) => el.textContent === 'Đã giải quyết',
      );
      expect(found).toBeTruthy();
      return found;
    }, WAIT_OPTS);
    fireEvent.click(option);

    const save = within(modal.querySelector('.ant-modal-footer')).getByText('Lưu cập nhật').closest('button');
    fireEvent.click(save);
    await waitFor(() => expect(modal.textContent).toContain('Cần nhập phản hồi'), WAIT_OPTS);
    expect(updateSpy).not.toHaveBeenCalled();

    fireEvent.change(modal.querySelector('textarea'), { target: { value: 'Đã sửa đường ống' } });
    fireEvent.click(save);

    await waitFor(
      () => expect(updateSpy).toHaveBeenCalledWith(5, { status: 'RESOLVED', adminResponse: 'Đã sửa đường ống' }),
      WAIT_OPTS,
    );
    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
  });

  it('opens a closed complaint read-only without a save button', async () => {
    vi.spyOn(complaintApi, 'getAdminComplaint').mockResolvedValue(CLOSED);
    render(<AdminComplaintsPage />);

    fireEvent.click(await screen.findByText('Đã đóng', {}, WAIT_OPTS));
    await waitFor(() => expect(screen.getByText('Ồn ào ban đêm')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Xem').closest('button'));

    const modal = await findModal('Xử lý phản ánh');
    expect(modal.textContent).toContain('Đã nhắc nhở');
    expect(modal.querySelector('textarea')).toBeNull();
    const save = within(modal.querySelector('.ant-modal-footer')).getByText('Lưu cập nhật').closest('button');
    expect(save.style.display).toBe('none');
  });
});
