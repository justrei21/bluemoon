import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import PaymentQrModal from './PaymentQrModal.jsx';

const WAIT_OPTS = { timeout: 5000 };

const QR = {
  targetType: 'INVOICE',
  targetId: 42,
  amount: 500000,
  paymentReferenceCode: 'RF2026120001AB',
  qrCodeUrl: 'https://img.vietqr.io/image/MB-0123456789-compact.png?amount=500000&addInfo=RF2026120001AB',
  bankCode: 'MB',
  accountNumber: '0123456789',
  accountName: 'BAN QUAN TRI BLUEMOON',
  status: 'UNPAID',
};

function statusText() {
  return screen.getByTestId('qr-status').textContent;
}

function checkButton() {
  return screen.getByText('Kiểm tra lại trạng thái').closest('button');
}

describe('PaymentQrModal', () => {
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
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('renders the QR image, amount and RF code with a copy action', () => {
    render(<PaymentQrModal open qr={QR} onClose={vi.fn()} checkStatus={vi.fn()} />);

    const image = screen.getByAltText('Mã QR thanh toán RF2026120001AB');
    expect(image.getAttribute('src')).toBe(QR.qrCodeUrl);
    expect(document.body.textContent).toContain('500.000 đ');
    expect(screen.getAllByText('RF2026120001AB').length).toBeGreaterThan(0);
    expect(document.querySelectorAll('.ant-typography-copy').length).toBeGreaterThanOrEqual(2);
    expect(statusText()).toBe('Chưa thanh toán');
  });

  it('does not switch to PAID on its own — stays UNPAID when the server still reports UNPAID', async () => {
    const checkStatus = vi.fn().mockResolvedValue('UNPAID');
    render(<PaymentQrModal open qr={QR} onClose={vi.fn()} checkStatus={checkStatus} />);

    fireEvent.click(checkButton());

    await waitFor(() => expect(checkStatus).toHaveBeenCalledTimes(1), WAIT_OPTS);
    await waitFor(
      () => expect(document.body.textContent).toContain('Chưa nhận được thanh toán'),
      WAIT_OPTS,
    );
    expect(statusText()).toBe('Chưa thanh toán');
    expect(document.body.textContent).not.toContain('Hệ thống đã ghi nhận thanh toán');
  });

  it('keeps the previous status when the status check fails', async () => {
    const checkStatus = vi.fn().mockRejectedValue({
      response: { status: 500, data: { success: false, error: { message: 'Lỗi máy chủ' } } },
    });
    render(<PaymentQrModal open qr={QR} onClose={vi.fn()} checkStatus={checkStatus} />);

    fireEvent.click(checkButton());

    await waitFor(() => expect(document.body.textContent).toContain('Lỗi máy chủ'), WAIT_OPTS);
    expect(statusText()).toBe('Chưa thanh toán');
  });

  it('shows PAID only after the server confirms it', async () => {
    const checkStatus = vi.fn().mockResolvedValue('PAID');
    render(<PaymentQrModal open qr={QR} onClose={vi.fn()} checkStatus={checkStatus} />);

    expect(statusText()).toBe('Chưa thanh toán');
    fireEvent.click(checkButton());

    await waitFor(() => expect(statusText()).toBe('Đã thanh toán'), WAIT_OPTS);
    expect(document.body.textContent).toContain('Hệ thống đã ghi nhận thanh toán');
    expect(checkButton().disabled).toBe(true);
  });
});
