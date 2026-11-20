import type { TFunction } from 'i18next';
import type { Category } from './types';

/**
 * Tên hiển thị của danh mục: danh mục mặc định dịch theo `key`,
 * danh mục người dùng tạo giữ nguyên tên đã nhập.
 */
export function categoryDisplayName(category: Category, t: TFunction): string {
  if (category.key) {
    return t(`categories:${category.kind}.${category.key}` as never);
  }
  return category.name ?? '';
}
