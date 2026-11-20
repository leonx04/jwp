export type Flow = 'income' | 'expense';

/** Danh mục mặc định có `key` (dịch qua i18n); danh mục tự tạo có `name`. */
export interface Category {
  id: number;
  key: string | null;
  name: string | null;
  kind: Flow;
  color: string | null;
  archived: boolean;
}

export interface CategoryInput {
  name: string;
  kind: Flow;
  color?: string | null;
}
