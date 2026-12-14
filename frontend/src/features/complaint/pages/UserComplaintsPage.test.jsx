import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import * as complaintApi from '../../../api/complaintApi.js';
import UserComplaintsPage from './UserComplaintsPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

const RESOLVED = {
  id: 1, householdId: 3, apartmentCode: 'T07-01', createdByUserId: 10, title: 'Thang máy kêu to',
  content: 'Thang máy block A kêu to', category: 'FACILITY', status: 'RESOLVED',
  adminResponse: 'Đã thay cáp thang máy', handledByUserId: 1, handledAt: '2026-12-14T03:00:00Z',
  createdAt: '2026-12-13T03:00:00Z', updatedAt: '2026-12-14T03:00:00Z',
};

function page(items) {
  return { items, page: 0, size: 10, totalItems: items.length, totalPages: 1 };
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

describe('UserComplaintsPage', () => {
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

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('lists own complaints with status and the board response, and opens the detail', async () => {
    vi.spyOn(complaintApi, 'listMyComplaints').mockResolvedValue(page([RESOLVED]));
    vi.spyOn(complaintApi, 'getMyComplaint').mockResolvedValue(RESOLVED);
    render(<UserComplaintsPage />);

    await waitFor(() => expect(screen.getByText('Thang máy kêu to')).toBeTruthy(), WAIT_OPTS);
    expect(screen.getByText('Đã giải quyết')).toBeTruthy();
    expect(screen.getAllByText('Đã thay cáp thang máy').length).toBeGreaterThan(0);

    fireEvent.click(screen.getByText('Xem').closest('button'));
    const modal = await findModal('Chi tiết phản ánh');
    expect(within(modal).getByTestId('complaint-admin-response').textContent).toBe('Đã thay cáp thang máy');
  });

  it('validates and submits a new complaint with only title, content and category', async () => {
    const listSpy = vi.spyOn(complaintApi, 'listMyComplaints').mockResolvedValue(page([]));
    const createSpy = vi.spyOn(complaintApi, 'createMyComplaint').mockResolvedValue({ ...RESOLVED, status: 'OPEN' });
    render(<UserComplaintsPage />);

    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(1), WAIT_OPTS);
    fireEvent.click(screen.getByText('Gửi phản ánh').closest('button'));
    const modal = await findModal('Gửi phản ánh mới');
    const okButton = within(modal.querySelector('.ant-modal-footer')).getByText('Gửi phản ánh').closest('button');

    fireEvent.click(okButton);
    await waitFor(() => expect(modal.textContent).toContain('Vui lòng nhập tiêu đề'), WAIT_OPTS);
    expect(createSpy).not.toHaveBeenCalled();

    fireEvent.change(within(modal).getByPlaceholderText('VD: Thang máy block A kêu to'), {
      target: { value: 'Mất nước tầng 7' },
    });
    fireEvent.change(modal.querySelector('textarea'), { target: { value: 'Mất nước từ sáng nay' } });
    fireEvent.click(okButton);

    await waitFor(
      () =>
        expect(createSpy).toHaveBeenCalledWith({
          title: 'Mất nước tầng 7',
          content: 'Mất nước từ sáng nay',
          category: 'FACILITY',
        }),
      WAIT_OPTS,
    );
    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
  });

  it('shows a friendly 403 screen when the account is not linked to a household', async () => {
    vi.spyOn(complaintApi, 'listMyComplaints').mockRejectedValue({
      response: { status: 403, data: { success: false, error: { message: 'Access denied' } } },
    });
    render(<UserComplaintsPage />);

    await waitFor(() => expect(screen.getByText('Chưa liên kết căn hộ')).toBeTruthy(), WAIT_OPTS);
    expect(screen.queryByText('Gửi phản ánh')).toBeNull();
  });
});
