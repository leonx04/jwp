import viAccounts from './locales/vi/accounts.json';
import viCategories from './locales/vi/categories.json';
import viCommon from './locales/vi/common.json';
import viErrors from './locales/vi/errors.json';
import enAccounts from './locales/en/accounts.json';
import enCategories from './locales/en/categories.json';
import enCommon from './locales/en/common.json';
import enErrors from './locales/en/errors.json';

/** Ngôn ngữ hỗ trợ. Thêm ngôn ngữ mới: thêm vào đây + thư mục locales/<mã>/. */
export const SUPPORTED_LANGUAGES = ['vi', 'en'] as const;
export type Language = (typeof SUPPORTED_LANGUAGES)[number];
export const DEFAULT_LANGUAGE: Language = 'vi';

export const resources = {
  vi: { common: viCommon, errors: viErrors, accounts: viAccounts, categories: viCategories },
  en: { common: enCommon, errors: enErrors, accounts: enAccounts, categories: enCategories },
} as const;

export const defaultNamespace = 'common';
