import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import {
  DEFAULT_LANGUAGE,
  SUPPORTED_LANGUAGES,
  defaultNamespace,
  resources,
  type Language,
} from './resources';

const STORAGE_KEY = 'jwp.language';

function isSupported(code: string | null | undefined): code is Language {
  return SUPPORTED_LANGUAGES.includes(code as Language);
}

/** Ngôn ngữ ban đầu: lựa chọn đã lưu → ngôn ngữ hệ thống → mặc định (tiếng Việt). */
function detectLanguage(): Language {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (isSupported(saved)) return saved;
  } catch {
    // localStorage có thể không dùng được; bỏ qua.
  }
  const system = navigator.language.split('-')[0];
  return isSupported(system) ? system : DEFAULT_LANGUAGE;
}

void i18n.use(initReactI18next).init({
  resources,
  lng: detectLanguage(),
  fallbackLng: DEFAULT_LANGUAGE,
  defaultNS: defaultNamespace,
  ns: Object.keys(resources[DEFAULT_LANGUAGE]),
  interpolation: { escapeValue: false }, // React đã tự escape
  returnNull: false,
});

/** Đổi ngôn ngữ và ghi nhớ lựa chọn. */
export async function setLanguage(lang: Language): Promise<void> {
  await i18n.changeLanguage(lang);
  document.documentElement.lang = lang;
  try {
    localStorage.setItem(STORAGE_KEY, lang);
  } catch {
    // bỏ qua
  }
}

document.documentElement.lang = i18n.language;

export default i18n;
export { SUPPORTED_LANGUAGES, DEFAULT_LANGUAGE, type Language };
