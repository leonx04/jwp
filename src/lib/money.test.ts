import { describe, expect, it } from 'vitest';
import { formatMoney, formatMoneyCompact } from './money';

// Intl dùng khoảng trắng không ngắt (U+00A0); chuẩn hoá để so sánh.
const plain = (s: string) => s.replace(/ /g, ' ');

describe('formatMoney', () => {
  it('định dạng tiếng Việt', () => {
    expect(plain(formatMoney(1_500_000, 'vi'))).toBe('1.500.000 ₫');
    expect(plain(formatMoney(0, 'vi'))).toBe('0 ₫');
    expect(plain(formatMoney(-50_000, 'vi'))).toBe('-50.000 ₫');
  });

  it('định dạng tiếng Anh', () => {
    expect(plain(formatMoney(1_500_000, 'en'))).toBe('₫1,500,000');
  });
});

describe('formatMoneyCompact', () => {
  it('rút gọn theo ngôn ngữ', () => {
    expect(plain(formatMoneyCompact(1_500_000, 'vi'))).toBe('1,5 Tr');
    expect(plain(formatMoneyCompact(1_500_000, 'en'))).toBe('1.5M');
  });
});
