import { invoke } from '@tauri-apps/api/core';
import type { Transfer, TransferFilter, TransferInput, TransferPair } from './types';

export function createTransfer(input: TransferInput): Promise<Transfer> {
  return invoke<Transfer>('create_transfer', { input });
}

export function updateTransfer(id: number, input: TransferInput): Promise<Transfer> {
  return invoke<Transfer>('update_transfer', { id, input });
}

export function deleteTransfer(id: number): Promise<void> {
  return invoke<void>('delete_transfer', { id });
}

export function listTransfers(filter: TransferFilter = {}): Promise<Transfer[]> {
  return invoke<Transfer[]>('list_transfers', { filter });
}

/** Các cặp ví hay chuyển nhất, để gợi ý nhanh. */
export function getFrequentTransferPairs(limit = 5): Promise<TransferPair[]> {
  return invoke<TransferPair[]>('get_frequent_transfer_pairs', { limit });
}
