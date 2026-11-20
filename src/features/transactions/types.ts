import type { Flow } from '../categories/types';

export interface Transaction {
  id: number;
  accountId: number;
  categoryId: number | null;
  kind: Flow;
  /** Luôn dương (đồng); chiều thu/chi nằm ở `kind`. */
  amount: number;
  note: string | null;
  /** UTC mili-giây. */
  occurredAt: number;
  /** Giao dịch sinh ra khi điều chỉnh số dư; thống kê nên bỏ qua loại này. */
  isAdjustment: boolean;
}

export interface TransactionInput {
  accountId: number;
  categoryId?: number | null;
  kind: Flow;
  amount: number;
  note?: string | null;
  occurredAt: number;
}

export interface TransactionFilter {
  accountId?: number;
  categoryId?: number;
  kind?: Flow;
  /** Từ thời điểm này (bao gồm), UTC ms. */
  from?: number;
  /** Đến thời điểm này (không bao gồm), UTC ms. */
  to?: number;
  search?: string;
  limit?: number;
  offset?: number;
}
