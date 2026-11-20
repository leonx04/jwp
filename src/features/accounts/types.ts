export type AccountKind = 'cash' | 'bank' | 'ewallet' | 'credit' | 'other';

export const ACCOUNT_KINDS: readonly AccountKind[] = ['cash', 'bank', 'ewallet', 'credit', 'other'];

/** Ví kèm số dư hiện tại (số đồng). */
export interface Account {
  id: number;
  name: string;
  kind: AccountKind;
  initialBalance: number;
  balance: number;
  color: string | null;
  includeInTotal: boolean;
  archived: boolean;
}

export interface AccountInput {
  name: string;
  kind: AccountKind;
  initialBalance?: number;
  color?: string | null;
  includeInTotal?: boolean;
}
