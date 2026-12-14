import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import * as notificationApi from '../../../api/notificationApi.js';
import UserNotificationsPage from './UserNotificationsPage.jsx';

describe('UserNotificationsPage', () => {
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

  it('loads inbox, filters unread, opens detail modal, and marks notification as read', async () => {
    const unreadItem = {
      id: 101,
      notificationId: 10,
      title: 'Thông báo thu phí tháng 12/2026',
      content: 'Vui lòng đóng phí trước ngày 15/12/2026.',
      type: 'BILLING_MONTHLY',
      collectionPeriodId: 5,
      read: false,
      readAt: null,
      createdAt: '2026-12-01T08:00:00Z',
    };
    const readItem = {
      ...unreadItem,
      read: true,
      readAt: '2026-12-02T09:00:00Z',
    };

    const listSpy = vi
      .spyOn(notificationApi, 'listMyPortalNotifications')
      .mockResolvedValueOnce({ items: [unreadItem], page: 0, size: 10, totalItems: 1, totalPages: 1 })
      .mockResolvedValueOnce({ items: [readItem], page: 0, size: 10, totalItems: 1, totalPages: 1 })
      .mockResolvedValueOnce({ items: [], page: 0, size: 10, totalItems: 0, totalPages: 0 });
    const markSpy = vi.spyOn(notificationApi, 'markMyPortalNotificationRead').mockResolvedValue(readItem);

    render(<UserNotificationsPage />);

    await waitFor(() => {
      expect(screen.queryByText('Thông báo thu phí tháng 12/2026')).not.toBeNull();
    });
    expect(screen.getAllByText('Chưa đọc').length).toBeGreaterThanOrEqual(2);

    fireEvent.click(screen.getByText('Đánh dấu đã đọc').closest('button'));
    await waitFor(() => {
      expect(markSpy).toHaveBeenCalledWith(101);
    });
    await waitFor(() => {
      expect(screen.queryByText('Đã đọc')).not.toBeNull();
    });

    fireEvent.click(screen.getAllByText('Chưa đọc')[0]);
    await waitFor(() => {
      expect(listSpy).toHaveBeenLastCalledWith({ page: 0, size: 10, unreadOnly: true });
    });
  });

  it('renders friendly 403 state when account is not linked to an active household', async () => {
    vi.spyOn(notificationApi, 'listMyPortalNotifications').mockRejectedValue({
      response: { status: 403 },
    });

    render(<UserNotificationsPage />);

    await waitFor(() => {
      expect(screen.queryByText('Chưa liên kết căn hộ')).not.toBeNull();
    });
  });
});
