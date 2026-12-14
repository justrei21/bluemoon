import { afterEach, describe, expect, it, vi } from 'vitest';
import apiClient from './client.js';
import {
  exportContributionLedger,
  exportInvoiceReceipt,
  exportResidentsReport,
  exportTemporaryStaysReport,
  parseFilename,
} from './reportApi.js';

describe('reportApi', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('requests every report as a blob with the format query param', async () => {
    const blob = new Blob(['x']);
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: blob, headers: {} });

    await exportResidentsReport({ format: 'xlsx', householdId: 3, status: 'ACTIVE' });
    await exportTemporaryStaysReport({ format: 'pdf', fromDate: '2026-12-01', toDate: '2026-12-31' });
    await exportInvoiceReceipt(42, 'pdf');
    const ledger = await exportContributionLedger(5, 'xlsx');

    expect(getSpy).toHaveBeenNthCalledWith(1, '/api/admin/reports/residents', {
      params: { format: 'xlsx', householdId: 3, status: 'ACTIVE' },
      responseType: 'blob',
    });
    expect(getSpy).toHaveBeenNthCalledWith(2, '/api/admin/reports/temporary-stays', {
      params: { format: 'pdf', fromDate: '2026-12-01', toDate: '2026-12-31' },
      responseType: 'blob',
    });
    expect(getSpy).toHaveBeenNthCalledWith(3, '/api/admin/reports/invoices/42/receipt', {
      params: { format: 'pdf' },
      responseType: 'blob',
    });
    expect(getSpy).toHaveBeenNthCalledWith(4, '/api/admin/reports/contributions/5/ledger', {
      params: { format: 'xlsx' },
      responseType: 'blob',
    });
    expect(ledger).toEqual({ blob, filename: 'so-thu-dong-gop-5.xlsx' });
  });

  it('uses the Content-Disposition filename when the server exposes it', async () => {
    vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: new Blob(['x']),
      headers: { 'content-disposition': "attachment; filename*=UTF-8''nh%C3%A2n-kh%E1%BA%A9u.pdf" },
    });
    const result = await exportResidentsReport({ format: 'pdf' });
    expect(result.filename).toBe('nhân-khẩu.pdf');
  });

  it('rejects unknown formats and invalid IDs without calling the server', () => {
    const getSpy = vi.spyOn(apiClient, 'get');
    expect(() => exportResidentsReport({ format: 'csv' })).toThrow();
    expect(() => exportInvoiceReceipt(0, 'pdf')).toThrow();
    expect(() => exportContributionLedger('5', 'pdf')).toThrow();
    expect(getSpy).not.toHaveBeenCalled();
  });

  it('parses plain and quoted filenames', () => {
    expect(parseFilename('attachment; filename="bao-cao.xlsx"')).toBe('bao-cao.xlsx');
    expect(parseFilename('attachment; filename=bao-cao.pdf')).toBe('bao-cao.pdf');
    expect(parseFilename(undefined)).toBeNull();
  });
});
