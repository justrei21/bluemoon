import { describe, expect, it, vi } from 'vitest';

vi.mock('./client.js', () => ({
  default: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

import apiClient from './client.js';
import { createFeeRate, listFeeRates, listFeeTypes } from './feeApi.js';

describe('feeApi', () => {
  it('loads fee types', async () => {
    apiClient.get.mockResolvedValueOnce({ data: { data: [{ code: 'SERVICE' }] } });
    await expect(listFeeTypes()).resolves.toEqual([{ code: 'SERVICE' }]);
  });

  it('loads paginated fee rate history', async () => {
    apiClient.get.mockResolvedValueOnce({ data: { data: { items: [] } } });
    await expect(listFeeRates({ page: 0 })).resolves.toEqual({ items: [] });
  });

  it('creates a fee rate through the contract endpoint', async () => {
    apiClient.post.mockResolvedValueOnce({ data: { data: { id: 1 } } });
    const payload = { feeTypeCode: 'SERVICE', unitPrice: 10000, effectiveFrom: '2027-01-01' };
    await expect(createFeeRate(payload)).resolves.toEqual({ id: 1 });
    expect(apiClient.post).toHaveBeenCalledWith('/api/fee-units/rates', payload);
  });
});
