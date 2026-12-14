import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as reconciliationApi from '../../../api/reconciliationApi.js';
import ReconciliationPage from './ReconciliationPage.jsx';

const WAIT_OPTS = { timeout: 5000 };

const NEEDS_REVIEW_TX = {
  id: 11, provider: 'SEPAY', providerTransactionId: '9900001', accountNumber: '0123456789',
  transferType: 'in', amount: 499000, content: 'CK RF2026120001AB thieu tien',
  transactionTime: '2026-12-10T09:30:00Z', matchedReferenceCode: null, status: 'NEEDS_REVIEW',
  reviewNote: 'Amount mismatch', createdAt: '2026-12-10T09:30:01Z',
};

const MATCHED_TX = {
  ...NEEDS_REVIEW_TX, id: 12, providerTransactionId: '9900002', amount: 500000,
  content: 'CK RF2026120002CD', matchedReferenceCode: 'RF2026120002CD', status: 'MATCHED', reviewNote: null,
};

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

function modalOkButton(modal, text) {
  return within(modal.querySelector('.ant-modal-footer')).getByText(text).closest('button');
}

describe('ReconciliationPage', () => {
  let listSpy;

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
    listSpy = vi.spyOn(reconciliationApi, 'listBankTransactions').mockImplementation(async ({ status }) =>
      page(status === 'MATCHED' ? [MATCHED_TX] : [NEEDS_REVIEW_TX]),
    );
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it('loads NEEDS_REVIEW by default and reloads when the status filter changes', async () => {
    render(<ReconciliationPage />);

    await waitFor(() => expect(screen.getByText('CK RF2026120001AB thieu tien')).toBeTruthy(), WAIT_OPTS);
    expect(listSpy).toHaveBeenCalledWith(expect.objectContaining({ page: 0, size: 20, status: 'NEEDS_REVIEW' }));
    expect(screen.getByText('Xử lý')).toBeTruthy();
    expect(screen.getByText('Bỏ qua')).toBeTruthy();

    fireEvent.click(screen.getByText('Tự khớp'));

    await waitFor(
      () => expect(listSpy).toHaveBeenLastCalledWith(expect.objectContaining({ status: 'MATCHED' })),
      WAIT_OPTS,
    );
    await waitFor(() => expect(screen.getByText('CK RF2026120002CD')).toBeTruthy(), WAIT_OPTS);
    expect(screen.queryByText('Xử lý')).toBeNull();
  });

  it('resolves a NEEDS_REVIEW transaction with targetType, targetId and reviewNote', async () => {
    const resolveSpy = vi.spyOn(reconciliationApi, 'resolveBankTransaction').mockResolvedValue({
      ...NEEDS_REVIEW_TX, status: 'RESOLVED',
    });
    render(<ReconciliationPage />);

    await waitFor(() => expect(screen.getByText('Xử lý')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Xử lý').closest('button'));

    const modal = await findModal('Xử lý giao dịch');
    fireEvent.change(within(modal).getByRole('spinbutton'), { target: { value: '42' } });
    fireEvent.change(within(modal).getByRole('textbox'), { target: { value: 'Cư dân chuyển thiếu, đã bù tiền mặt' } });
    fireEvent.click(modalOkButton(modal, 'Xác nhận xử lý'));

    await waitFor(
      () =>
        expect(resolveSpy).toHaveBeenCalledWith(11, {
          targetType: 'INVOICE',
          targetId: 42,
          reviewNote: 'Cư dân chuyển thiếu, đã bù tiền mặt',
        }),
      WAIT_OPTS,
    );
    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(2), WAIT_OPTS);
  });

  it('requires a review note before ignoring and then sends only reviewNote', async () => {
    const ignoreSpy = vi.spyOn(reconciliationApi, 'ignoreBankTransaction').mockResolvedValue({
      ...NEEDS_REVIEW_TX, status: 'IGNORED',
    });
    render(<ReconciliationPage />);

    await waitFor(() => expect(screen.getByText('Bỏ qua')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Bỏ qua').closest('button'));

    const modal = await findModal('Lý do bỏ qua');
    fireEvent.click(modalOkButton(modal, 'Bỏ qua giao dịch'));
    await waitFor(() => expect(modal.textContent).toContain('Vui lòng nhập ghi chú'), WAIT_OPTS);
    expect(ignoreSpy).not.toHaveBeenCalled();

    fireEvent.change(within(modal).getByRole('textbox'), { target: { value: 'Tiền lãi ngân hàng' } });
    fireEvent.click(modalOkButton(modal, 'Bỏ qua giao dịch'));

    await waitFor(
      () => expect(ignoreSpy).toHaveBeenCalledWith(11, { reviewNote: 'Tiền lãi ngân hàng' }),
      WAIT_OPTS,
    );
  });

  it('shows the server error message when resolve is rejected with 409', async () => {
    vi.spyOn(reconciliationApi, 'resolveBankTransaction').mockRejectedValue({
      response: { status: 409, data: { success: false, error: { message: 'Amount mismatch' } } },
    });
    render(<ReconciliationPage />);

    await waitFor(() => expect(screen.getByText('Xử lý')).toBeTruthy(), WAIT_OPTS);
    fireEvent.click(screen.getByText('Xử lý').closest('button'));
    const modal = await findModal('Xử lý giao dịch');
    fireEvent.change(within(modal).getByRole('spinbutton'), { target: { value: '42' } });
    fireEvent.change(within(modal).getByRole('textbox'), { target: { value: 'Thử gạch nợ' } });
    fireEvent.click(modalOkButton(modal, 'Xác nhận xử lý'));

    await waitFor(() => expect(document.querySelector('.ant-message')?.textContent).toContain('Amount mismatch'), WAIT_OPTS);
  });
});
