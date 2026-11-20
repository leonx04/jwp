import type { defaultNamespace, resources } from './resources';

// Kiểm tra kiểu cho key: t('sai.key') sẽ báo lỗi khi biên dịch.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: typeof defaultNamespace;
    resources: (typeof resources)['vi'];
    returnNull: false;
  }
}
