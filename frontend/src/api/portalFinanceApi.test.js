import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  createBillQr,
  createContributionQr,
  createInvoiceQr,
  getMyBillingSummary,
  listMyBills,
  listMyInvoices,
} from './portalFinanceApi.js';

describe('portalFinanceApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('unwraps ApiResponse data and only sends contract bill filters', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: { success: true, data: { totalUnpaid: 1 } } });

    expect(await getMyBillingSummary()).toEqual({ totalUnpaid: 1 });
    await listMyBills({ page: 0, size: 10, status: 'UNPAID', year: 2026, month: 12, householdId: 9 });
    await listMyInvoices();

    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/portal/billing-summary');
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/portal/bills', {
      params: { page: 0, size: 10, status: 'UNPAID', year: 2026, month: 12 },
    });
    expect(getSpy).toHaveBeenNthCalledWith(3, '/api/portal/invoices');
  });

  it('posts QR requests to the portal endpoints with a whitelisted contribution body', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { success: true, data: { status: 'UNPAID' } } });

    await createBillQr(7);
    await createInvoiceQr(42);
    await createContributionQr(5, { amount: 200000, payerName: '  Châu ', idempotencyKey: 'k-1', householdId: 9 });
    await createContributionQr(5, { amount: 1000, payerName: '   ' });

    expect(postSpy).toHaveBeenNthCalledWith(1, '/api/portal/bills/7/qr');
    expect(postSpy).toHaveBeenNthCalledWith(2, '/api/portal/invoices/42/qr');
    expect(postSpy).toHaveBeenNthCalledWith(3, '/api/portal/contributions/5/qr', {
      amount: 200000,
      payerName: 'Châu',
      idempotencyKey: 'k-1',
    });
    expect(postSpy).toHaveBeenNthCalledWith(4, '/api/portal/contributions/5/qr', { amount: 1000 });
  });

  it('rejects invalid IDs before calling the server', async () => {
    const postSpy = vi.spyOn(apiClient, 'post');
    await expect(createBillQr(0)).rejects.toThrow();
    await expect(createInvoiceQr('abc')).rejects.toThrow();
    expect(postSpy).not.toHaveBeenCalled();
  });
});
