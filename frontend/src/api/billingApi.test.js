import { describe, expect, it, vi } from 'vitest';

vi.mock('./client.js', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
  },
}));

import apiClient from './client.js';
import {
  cancelBill,
  generateBillingPeriod,
  getBill,
  listBills,
  listCollectionPeriods,
} from './billingApi.js';

describe('billingApi', () => {
  it('uses the collection period and bill endpoints from the API contract', async () => {
    apiClient.get
      .mockResolvedValueOnce({ data: { data: { items: [] } } })
      .mockResolvedValueOnce({ data: { data: { items: [] } } })
      .mockResolvedValueOnce({ data: { data: { id: 12 } } });
    apiClient.post.mockResolvedValueOnce({ data: { data: { createdCount: 2 } } });
    apiClient.put.mockResolvedValueOnce({ data: { data: { id: 12, status: 'CANCELLED' } } });

    const periodParams = { year: 2028, month: 2 };
    const generationPayload = { year: 2028, month: 2, dueDate: '2028-02-15' };
    const billParams = { status: 'UNPAID', page: 0 };
    const cancelReason = 'Duplicate charge';

    await expect(listCollectionPeriods(periodParams)).resolves.toEqual({ items: [] });
    await expect(generateBillingPeriod(generationPayload)).resolves.toEqual({ createdCount: 2 });
    await expect(listBills(billParams)).resolves.toEqual({ items: [] });
    await expect(getBill(12)).resolves.toEqual({ id: 12 });
    await expect(cancelBill(12, cancelReason)).resolves.toEqual({ id: 12, status: 'CANCELLED' });

    expect(apiClient.get).toHaveBeenNthCalledWith(
      1,
      '/api/admin/collection-periods',
      { params: periodParams },
    );
    expect(apiClient.post).toHaveBeenCalledWith(
      '/api/admin/collection-periods/generate',
      generationPayload,
    );
    expect(apiClient.get).toHaveBeenNthCalledWith(2, '/api/admin/bills', { params: billParams });
    expect(apiClient.get).toHaveBeenNthCalledWith(3, '/api/admin/bills/12');
    expect(apiClient.put).toHaveBeenCalledWith('/api/admin/bills/12/cancel', { reason: cancelReason });
  });
});
