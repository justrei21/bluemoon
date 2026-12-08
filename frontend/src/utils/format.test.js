import {
  formatCurrencyVnd,
  formatDate,
  formatDateTime,
  formatPercent,
} from './format.js';

describe('format utilities', () => {
  it('formats VND currency values and falls back to em dash for empty or invalid inputs', () => {
    expect(formatCurrencyVnd(1200000)).toBe('1.200.000 đ');
    expect(formatCurrencyVnd('70000.00')).toBe('70.000 đ');
    expect(formatCurrencyVnd(0)).toBe('0 đ');
    expect(formatCurrencyVnd(null)).toBe('—');
    expect(formatCurrencyVnd(undefined)).toBe('—');
    expect(formatCurrencyVnd('')).toBe('—');
    expect(formatCurrencyVnd('not-a-number')).toBe('—');
  });

  it('formats dates to YYYY-MM-DD and handles invalid values safely', () => {
    expect(formatDate('2026-12-01')).toBe('2026-12-01');
    expect(formatDate(null)).toBe('—');
    expect(formatDate('')).toBe('—');
    expect(formatDate('invalid-date')).toBe('—');
  });

  it('formats datetimes to YYYY-MM-DD HH:mm and handles invalid values safely', () => {
    expect(formatDateTime('2026-12-01T08:30:00')).toBe('2026-12-01 08:30');
    expect(formatDateTime(null)).toBe('—');
    expect(formatDateTime('invalid-date')).toBe('—');
  });

  it('formats percentages and returns em dash when denominator is zero or invalid', () => {
    expect(formatPercent(75, 100)).toBe('75.0%');
    expect(formatPercent(0, 100)).toBe('0.0%');
    expect(formatPercent(50, 0)).toBe('—');
    expect(formatPercent(50, -10)).toBe('—');
    expect(formatPercent(null, 100)).toBe('—');
  });
});
