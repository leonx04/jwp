/** Một lần chuyển tiền. Ví nguồn bị trừ `amount + fee`, ví đích được cộng `amount`. */
export interface Transfer {
  id: number;
  fromAccountId: number;
  toAccountId: number;
  amount: number;
  fee: number;
  note: string | null;
  /** UTC mili-giây. */
  occurredAt: number;
}

export interface TransferInput {
  fromAccountId: number;
  toAccountId: number;
  amount: number;
  fee?: number;
  note?: string | null;
  occurredAt: number;
}

export interface TransferFilter {
  /** Lấy các lần chuyển đi hoặc đến ví này. */
  accountId?: number;
  from?: number;
  to?: number;
  limit?: number;
  offset?: number;
}

export interface TransferPair {
  fromAccountId: number;
  toAccountId: number;
  count: number;
}
