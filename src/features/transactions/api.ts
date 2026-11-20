import { invoke } from '@tauri-apps/api/core';
import type { Transaction, TransactionFilter, TransactionInput } from './types';

export function listTransactions(filter: TransactionFilter = {}): Promise<Transaction[]> {
  return invoke<Transaction[]>('list_transactions', { filter });
}

export function createTransaction(input: TransactionInput): Promise<Transaction> {
  return invoke<Transaction>('create_transaction', { input });
}

export function updateTransaction(id: number, input: TransactionInput): Promise<Transaction> {
  return invoke<Transaction>('update_transaction', { id, input });
}

export function deleteTransaction(id: number): Promise<void> {
  return invoke<void>('delete_transaction', { id });
}

/**
 * Đưa số dư ví về đúng `targetBalance` bằng một giao dịch bù chênh lệch.
 * Trả `null` nếu số dư đã khớp.
 */
export function adjustAccountBalance(
  accountId: number,
  targetBalance: number,
  occurredAt: number,
): Promise<Transaction | null> {
  return invoke<Transaction | null>('adjust_account_balance', {
    accountId,
    targetBalance,
    occurredAt,
  });
}
