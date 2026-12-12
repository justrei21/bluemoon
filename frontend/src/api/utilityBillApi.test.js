import { describe, expect, it, vi } from 'vitest';

vi.mock('./client.js', () => ({
  default: {
    post: vi.fn(),
  },
}));

import apiClient from './client.js';
import {
  createUtilityBill,
  createUtilityBillBatch,
  previewUtilityBillBatch,
} from './utilityBillApi.js';

describe('utilityBillApi', () => {
  it('uses the preview, batch, and single utility bill contract endpoints', async () => {
    apiClient.post
      .mockResolvedValueOnce({ data: { data: { allValid: true, rows: [] } } })
      .mockResolvedValueOnce({ data: { data: [{ id: 1 }] } })
      .mockResolvedValueOnce({ data: { data: { id: 2 } } });

    const batch = {
      year: 2028,
      month: 2,
      dueDate: '2028-02-15',
      items: [{ apartmentCode: 'T06-01', feeTypeCode: 'WATER', amount: 125000 }],
    };
    const single = {
      year: 2028,
      month: 2,
      dueDate: '2028-02-15',
      ...batch.items[0],
    };

    await expect(previewUtilityBillBatch(batch)).resolves.toEqual({ allValid: true, rows: [] });
    await expect(createUtilityBillBatch(batch)).resolves.toEqual([{ id: 1 }]);
    await expect(createUtilityBill(single)).resolves.toEqual({ id: 2 });

    expect(apiClient.post).toHaveBeenNthCalledWith(1, '/api/utility-bills/preview', batch);
    expect(apiClient.post).toHaveBeenNthCalledWith(2, '/api/utility-bills/batch', batch);
    expect(apiClient.post).toHaveBeenNthCalledWith(3, '/api/utility-bills', single);
  });
});
