import viCommon from './locales/vi/common.json';
import viErrors from './locales/vi/errors.json';
import enCommon from './locales/en/common.json';
import enErrors from './locales/en/errors.json';

/** Ngôn ngữ hỗ trợ. Thêm ngôn ngữ mới: thêm vào đây + thư mục locales/<mã>/. */
export const SUPPORTED_LANGUAGES = ['vi', 'en'] as const;
export type Language = (typeof SUPPORTED_LANGUAGES)[number];
export const DEFAULT_LANGUAGE: Language = 'vi';

export const resources = {
  vi: { common: viCommon, errors: viErrors },
  en: { common: enCommon, errors: enErrors },
} as const;

export const defaultNamespace = 'common';
