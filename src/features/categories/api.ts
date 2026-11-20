import { invoke } from '@tauri-apps/api/core';
import type { Category, CategoryInput } from './types';

export function listCategories(includeArchived = false): Promise<Category[]> {
  return invoke<Category[]>('list_categories', { includeArchived });
}

export function createCategory(input: CategoryInput): Promise<Category> {
  return invoke<Category>('create_category', { input });
}

export function updateCategory(id: number, input: CategoryInput): Promise<Category> {
  return invoke<Category>('update_category', { id, input });
}

export function archiveCategory(id: number, archived: boolean): Promise<Category> {
  return invoke<Category>('archive_category', { id, archived });
}
