import { describe, expect, it } from 'vitest';
import { parseUtilityBillCsv } from './utilityBillCsv.js';

describe('parseUtilityBillCsv', () => {
  it('reads the documented header and preserves quoted comma values', () => {
    expect(parseUtilityBillCsv(
      'apartmentCode,feeTypeCode,amount,usageQuantity,providerNoticeCode\nT06-01,water,125000,12.5,"provider, notice"',
      4,
    )).toEqual([{
      id: 4,
      apartmentCode: 'T06-01',
      feeTypeCode: 'WATER',
      amount: '125000',
      usageQuantity: '12.5',
      providerNoticeCode: 'provider, notice',
    }]);
  });

  it('returns no rows for an empty CSV', () => {
    expect(parseUtilityBillCsv(' \r\n', 1)).toEqual([]);
  });
});
