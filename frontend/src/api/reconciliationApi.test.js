import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import { ignoreBankTransaction, listBankTransactions, resolveBankTransaction } from './reconciliationApi.js';

describe('reconciliationApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('lists transactions with only valid filters', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: { success: true, data: { items: [], page: 0, size: 20, totalItems: 0, totalPages: 0 } },
    });

    await listBankTransactions({ page: 0, size: 20, status: 'NEEDS_REVIEW', fromDate: '2026-12-01', toDate: '12/31/2026' });

    expect(getSpy).toHaveBeenCalledWith('/api/admin/reconciliation/transactions', {
      params: { page: 0, size: 20, status: 'NEEDS_REVIEW', fromDate: '2026-12-01' },
    });
  });

  it('posts resolve and ignore bodies matching the contract', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, data: { id: 11 } } });

    await resolveBankTransaction(11, { targetType: 'BILL', targetId: 7, reviewNote: 'ok', extra: 'drop' });
    await ignoreBankTransaction(11, { reviewNote: 'lãi', status: 'IGNORED' });

    expect(postSpy).toHaveBeenNthCalledWith(1, '/api/admin/reconciliation/transactions/11/resolve', {
      targetType: 'BILL',
      targetId: 7,
      reviewNote: 'ok',
    });
    expect(postSpy).toHaveBeenNthCalledWith(2, '/api/admin/reconciliation/transactions/11/ignore', {
      reviewNote: 'lãi',
    });
  });
});
