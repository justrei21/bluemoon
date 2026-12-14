import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as portalFinanceApi from '../../../api/portalFinanceApi.js';
import MyHistoryPage from './MyHistoryPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

const PAYMENTS = [
  { paymentId: 1, invoiceId: 42, billId: null, payerName: 'Lê Minh Châu', method: 'SEPAY', amount: 500000, paidAt: '2026-12-05T10:00:00Z' },
  { paymentId: 2, invoiceId: null, billId: 7, payerName: 'Lê Minh Châu', method: 'CASH', amount: 70000, paidAt: '2026-11-20T08:00:00Z' },
];

const CAMPAIGN = {
  id: 5, contributionTypeId: 1, contributionTypeName: 'Quỹ khuyến học', title: 'Ủng hộ khuyến học 2026',
  startDate: '2026-12-01', endDate: '2026-12-31', targetAmount: 10000000, currentAmount: 2500000,
  status: 'ACTIVE', createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z',
};

const PENDING_RECORD = {
  id: 77, contributionId: 5, householdId: 1, residentId: 3, amount: 200000, payerName: 'Lê Minh Châu',
  status: 'PENDING', paymentReferenceCode: 'RF2026120077EF', createdAt: '2026-12-14T09:00:00Z',
};

const QR = {
  targetType: 'CONTRIBUTION', targetId: 77, amount: 200000, paymentReferenceCode: 'RF2026120077EF',
  qrCodeUrl: 'https://img.vietqr.io/image/MB-0123456789-compact.png?amount=200000&addInfo=RF2026120077EF',
  bankCode: 'MB', accountNumber: '0123456789', accountName: null, status: 'PENDING',
};

async function findModal(title) {
  return waitFor(() => {
    const found = Array.from(document.querySelectorAll('.ant-modal-content')).find((el) =>
      el.textContent.includes(title),
    );
    expect(found).toBeTruthy();
    return found;
  }, WAIT_OPTS);
}

describe('MyHistoryPage', () => {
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

  beforeEach(() => {
    vi.spyOn(portalFinanceApi, 'listMyPayments').mockResolvedValue(PAYMENTS);
    vi.spyOn(portalFinanceApi, 'listPortalContributions').mockResolvedValue([CAMPAIGN]);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('lists the household payment history', async () => {
    vi.spyOn(portalFinanceApi, 'listMyContributions').mockResolvedValue([]);
    render(<MyHistoryPage />);

    await waitFor(() => expect(screen.getByText('Hóa đơn tổng #42')).toBeTruthy(), WAIT_OPTS);
    expect(screen.getByText('Khoản thu #7')).toBeTruthy();
    expect(screen.getByText('Chuyển khoản QR (SePay)')).toBeTruthy();
    expect(document.body.textContent).toContain('500.000 đ');
  });

  it('rejects amounts below the minimum, then creates a contribution QR with an idempotency key', async () => {
    const listMine = vi
      .spyOn(portalFinanceApi, 'listMyContributions')
      .mockResolvedValueOnce([])
      .mockResolvedValue([PENDING_RECORD]);
    const createQr = vi.spyOn(portalFinanceApi, 'createContributionQr').mockResolvedValue(QR);
    render(<MyHistoryPage />);

    fireEvent.click(await screen.findByText('Đóng góp tự nguyện', {}, WAIT_OPTS));
    await waitFor(() => expect(screen.getByText('Ủng hộ khuyến học 2026')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Đóng góp').closest('button'));

    const form = await findModal('Lấy mã QR');
    const amountInput = within(form).getByRole('spinbutton');
    fireEvent.change(amountInput, { target: { value: '500' } });
    fireEvent.click(within(form).getByText('Lấy mã QR').closest('button'));
    await waitFor(() => expect(form.textContent).toContain('Số tiền tối thiểu'), WAIT_OPTS);
    expect(createQr).not.toHaveBeenCalled();

    fireEvent.change(amountInput, { target: { value: '200000' } });
    fireEvent.click(within(form).getByText('Lấy mã QR').closest('button'));

    await waitFor(() => expect(createQr).toHaveBeenCalledTimes(1), WAIT_OPTS);
    const [campaignId, payload] = createQr.mock.calls[0];
    expect(campaignId).toBe(5);
    expect(payload.amount).toBe(200000);
    expect(typeof payload.idempotencyKey).toBe('string');
    expect(payload.idempotencyKey.length).toBeGreaterThan(0);

    const qrModal = await findModal('Thanh toán chuyển khoản QR');
    expect(within(qrModal).getByTestId('qr-status').textContent).toBe('Chờ chuyển khoản');

    fireEvent.click(within(qrModal).getByText('Kiểm tra lại trạng thái').closest('button'));
    await waitFor(() => expect(listMine).toHaveBeenCalledTimes(2), WAIT_OPTS);
    expect(within(qrModal).getByTestId('qr-status').textContent).toBe('Chờ chuyển khoản');
  });
});
