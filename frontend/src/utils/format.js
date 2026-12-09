import dayjs from 'dayjs';

const EMPTY_PLACEHOLDER = '—';
const vndFormatter = new Intl.NumberFormat('vi-VN');

export function formatCurrencyVnd(value) {
  if (value === null || value === undefined || value === '') {
    return EMPTY_PLACEHOLDER;
  }
  const numeric = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(numeric)) {
    return EMPTY_PLACEHOLDER;
  }
  return `${vndFormatter.format(numeric)} đ`;
}

export function formatDate(value) {
  if (value === null || value === undefined || value === '') {
    return EMPTY_PLACEHOLDER;
  }
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD') : EMPTY_PLACEHOLDER;
}

export function formatDateTime(value) {
  if (value === null || value === undefined || value === '') {
    return EMPTY_PLACEHOLDER;
  }
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm') : EMPTY_PLACEHOLDER;
}

export function formatPercent(numerator, denominator) {
  if (
    numerator === null ||
    numerator === undefined ||
    denominator === null ||
    denominator === undefined
  ) {
    return EMPTY_PLACEHOLDER;
  }
  const num = Number(numerator);
  const den = Number(denominator);
  if (!Number.isFinite(num) || !Number.isFinite(den) || den <= 0) {
    return EMPTY_PLACEHOLDER;
  }
  return `${((num / den) * 100).toFixed(1)}%`;
}
