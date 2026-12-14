import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import * as notificationApi from '../../../api/notificationApi.js';
import AdminNotificationsPage from './AdminNotificationsPage.jsx';

const FIRST_RECORD = {
  id: 1,
  title: 'Thông báo lịch cắt nước',
  content: 'Cắt nước từ 14h đến 16h.',
  type: 'GENERAL',
  collectionPeriodId: null,
  recipientCount: 3,
  readCount: 1,
  createdByUserId: 1,
  createdAt: '2026-12-01T08:00:00Z',
};

describe('AdminNotificationsPage', () => {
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

  it('lists sent notifications and creates a general notification', async () => {
    const listSpy = vi
      .spyOn(notificationApi, 'listAdminNotifications')
      .mockResolvedValue({ items: [FIRST_RECORD], page: 0, size: 20, totalItems: 1, totalPages: 1 });
    const createGeneralSpy = vi
      .spyOn(notificationApi, 'createAdminNotification')
      .mockResolvedValue({ ...FIRST_RECORD, id: 2, title: 'Thông báo mới' });

    render(<AdminNotificationsPage />);

    await waitFor(() => {
      expect(screen.queryByText('Thông báo lịch cắt nước')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Gửi thông báo chung').closest('button'));
    await waitFor(() => {
      expect(screen.queryByLabelText('Tiêu đề')).not.toBeNull();
    });
    fireEvent.change(screen.getByLabelText('Tiêu đề'), { target: { value: 'Thông báo mới' } });
    fireEvent.change(screen.getByLabelText('Nội dung'), { target: { value: 'Nội dung thử nghiệm' } });
    fireEvent.click(screen.getByText('Gửi thông báo').closest('button'));

    await waitFor(() => {
      expect(createGeneralSpy).toHaveBeenCalledWith({
        title: 'Thông báo mới',
        content: 'Nội dung thử nghiệm',
      });
      expect(listSpy.mock.calls.length).toBeGreaterThanOrEqual(2);
    });
  });

  it('creates a billing-monthly notification and refreshes list', async () => {
    const listSpy = vi
      .spyOn(notificationApi, 'listAdminNotifications')
      .mockResolvedValue({ items: [FIRST_RECORD], page: 0, size: 20, totalItems: 1, totalPages: 1 });
    const sendBillingSpy = vi
      .spyOn(notificationApi, 'sendBillingMonthlyNotification')
      .mockResolvedValue({
        ...FIRST_RECORD,
        id: 3,
        type: 'BILLING_MONTHLY',
        title: 'Thông báo thu phí tháng 12/2026',
      });

    render(<AdminNotificationsPage />);

    await waitFor(() => {
      expect(screen.queryByText('Thông báo lịch cắt nước')).not.toBeNull();
    });

    fireEvent.click(screen.getByText('Gửi thông báo thu phí tháng').closest('button'));
    await waitFor(() => {
      expect(screen.queryByText('Gửi thông báo thu phí')).not.toBeNull();
    });
    fireEvent.click(screen.getByText('Gửi thông báo thu phí').closest('button'));

    await waitFor(() => {
      expect(sendBillingSpy).toHaveBeenCalledTimes(1);
      expect(listSpy.mock.calls.length).toBeGreaterThanOrEqual(2);
    });
  });
});
