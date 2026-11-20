/**
 * Hiển thị tiền. Tiền luôn là số nguyên đồng (xem docs/CONVENTIONS.md);
 * định dạng theo ngôn ngữ bằng `Intl`, không tự ghép dấu phân cách.
 */

const CURRENCY = 'VND';

const fullFormatters = new Map<string, Intl.NumberFormat>();
const compactFormatters = new Map<string, Intl.NumberFormat>();

function full(locale: string): Intl.NumberFormat {
  let f = fullFormatters.get(locale);
  if (!f) {
    f = new Intl.NumberFormat(locale, {
      style: 'currency',
      currency: CURRENCY,
      maximumFractionDigits: 0,
    });
    fullFormatters.set(locale, f);
  }
  return f;
}

function compact(locale: string): Intl.NumberFormat {
  let f = compactFormatters.get(locale);
  if (!f) {
    f = new Intl.NumberFormat(locale, { notation: 'compact', maximumFractionDigits: 1 });
    compactFormatters.set(locale, f);
  }
  return f;
}

/** Đầy đủ: `1.500.000 ₫` (vi), `₫1,500,000` (en). */
export function formatMoney(amount: number, locale: string): string {
  return full(locale).format(amount);
}

/** Rút gọn: `1,5 Tr` (vi), `1.5M` (en). */
export function formatMoneyCompact(amount: number, locale: string): string {
  return compact(locale).format(amount);
}

/** Che số dư khi người dùng bật chế độ riêng tư. */
export const HIDDEN_AMOUNT = '••••';
