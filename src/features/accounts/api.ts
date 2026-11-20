import { invoke } from '@tauri-apps/api/core';
import type { Account, AccountInput } from './types';

export function listAccounts(includeArchived = false): Promise<Account[]> {
  return invoke<Account[]>('list_accounts', { includeArchived });
}

export function createAccount(input: AccountInput): Promise<Account> {
  return invoke<Account>('create_account', { input });
}

export function updateAccount(id: number, input: AccountInput): Promise<Account> {
  return invoke<Account>('update_account', { id, input });
}

export function archiveAccount(id: number, archived: boolean): Promise<Account> {
  return invoke<Account>('archive_account', { id, archived });
}

/** Tổng số dư các ví được tính vào tổng. */
export function getTotalBalance(): Promise<number> {
  return invoke<number>('get_total_balance');
}
