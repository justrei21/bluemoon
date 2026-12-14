import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as portalFinanceApi from '../../../api/portalFinanceApi.js';
import MyBillsPage from './MyBillsPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

// Tổng do server trả về cố ý KHÁC tổng các Bill trong danh sách để chứng minh FE không tự cộng.
const SUMMARY = {
  totalUnpaid: 1234567,
  totalOverdue: 70000,
  unpaidBillCount: 3,
  unpaidInvoiceCount: 1,
  totalPaidThisYear: 8800000,
  totalContributed: 450000,
};

const STANDALONE_BILL = {
  id: 7, householdId: 1, apartmentId: 1, collectionPeriodId: 3, year: 2026, month: 12,
  feeTypeCode: 'PARKING_MOTORBIKE', feeTypeName: 'Gửi xe máy', amount: 70000, status: 'UNPAID',
  dueDate: '2026-12-25', apartmentCode: 'T06-01', vehicleCount: 1, activeInvoiceId: null,
  paymentReferenceCode: 'RF2026120007CD', createdAt: '2026-12-01T00:00:00Z', updatedAt: '2026-12-01T00:00:00Z',
};

const INVOICED_BILL = {
  ...STANDALONE_BILL, id: 8, feeTypeCode: 'SERVICE', feeTypeName: 'Phí dịch vụ', amount: 300000,
  activeInvoiceId: 42, paymentReferenceCode: null,
};

const QR = {
  targetType: 'BILL', targetId: 7, amount: 70000, paymentReferenceCode: 'RF2026120007CD',
  qrCodeUrl: 'https://img.vietqr.io/image/MB-0123456789-compact.png?amount=70000&addInfo=RF2026120007CD',
  bankCode: 'MB', accountNumber: '0123456789', accountName: 'BAN QUAN TRI', status: 'UNPAID',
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

function rowFor(text) {
  return screen.getByText(text).closest('tr');
}

describe('MyBillsPage', () => {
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
    vi.spyOn(portalFinanceApi, 'getMyBillingSummary').mockResolvedValue(SUMMARY);
    vi.spyOn(portalFinanceApi, 'listMyBills').mockResolvedValue({
      items: [STANDALONE_BILL, INVOICED_BILL], page: 0, size: 10, totalItems: 2, totalPages: 1,
    });
    vi.spyOn(portalFinanceApi, 'listMyInvoices').mockResolvedValue([]);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders the 4 debt cards exactly as returned by the server', async () => {
    render(<MyBillsPage />);

    await waitFor(
      () => expect(screen.getByTestId('summary-unpaid').textContent).toContain('1.234.567 đ'),
      WAIT_OPTS,
    );
    expect(screen.getByTestId('summary-unpaid').textContent).toContain('3 khoản thu · 1 hóa đơn');
    expect(screen.getByTestId('summary-overdue').textContent).toContain('70.000 đ');
    expect(screen.getByTestId('summary-paid').textContent).toContain('8.800.000 đ');
    expect(screen.getByTestId('summary-contributed').textContent).toContain('450.000 đ');
    // Không hiển thị tổng tự cộng từ danh sách (70.000 + 300.000 = 370.000).
    expect(screen.getByTestId('summary-unpaid').textContent).not.toContain('370.000');
  });

  it('opens bill detail and requests a QR from the server, then re-reads status on check', async () => {
    const createBillQr = vi.spyOn(portalFinanceApi, 'createBillQr').mockResolvedValue(QR);
    const getMyBill = vi.spyOn(portalFinanceApi, 'getMyBill').mockResolvedValue(STANDALONE_BILL);
    render(<MyBillsPage />);

    await waitFor(() => expect(screen.getByText('Gửi xe máy')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(within(rowFor('Gửi xe máy')).getByText('Chi tiết'));

    const detail = await findModal('Chi tiết khoản thu');
    await waitFor(() => expect(within(detail).getByText('Thanh toán QR')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(within(detail).getByText('Thanh toán QR').closest('button'));

    await waitFor(() => expect(createBillQr).toHaveBeenCalledWith(7), WAIT_OPTS);
    const qrModal = await findModal('Thanh toán chuyển khoản QR');
    expect(within(qrModal).getByAltText('Mã QR thanh toán RF2026120007CD')).toBeTruthy();

    fireEvent.click(within(qrModal).getByText('Kiểm tra lại trạng thái').closest('button'));
    await waitFor(() => expect(getMyBill).toHaveBeenCalledTimes(2), WAIT_OPTS);
    expect(within(qrModal).getByTestId('qr-status').textContent).toBe('Chưa thanh toán');
  });

  it('hides the QR button for a bill already grouped into an active invoice', async () => {
    vi.spyOn(portalFinanceApi, 'getMyBill').mockResolvedValue(INVOICED_BILL);
    const createBillQr = vi.spyOn(portalFinanceApi, 'createBillQr');
    render(<MyBillsPage />);

    await waitFor(() => expect(screen.getByText('Phí dịch vụ')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(within(rowFor('Phí dịch vụ')).getByText('Chi tiết'));

    const detail = await findModal('Chi tiết khoản thu');
    await waitFor(() => expect(detail.textContent).toContain('đã được gộp vào hóa đơn tổng'), WAIT_OPTS);
    expect(within(detail).queryByText('Thanh toán QR')).toBeNull();
    expect(createBillQr).not.toHaveBeenCalled();
  });
});
