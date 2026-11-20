import { invoke } from '@tauri-apps/api/core';

/** Đọc số tiền người dùng gõ (`1,5tr`, `50k`, `1.500.000`) thành số đồng. */
export function parseAmount(input: string): Promise<number> {
  return invoke<number>('parse_amount', { input });
}
