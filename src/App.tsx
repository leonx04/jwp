import { useTranslation } from 'react-i18next';
import { SUPPORTED_LANGUAGES, setLanguage, type Language } from './i18n';
import './App.css';

function App() {
  const { t, i18n } = useTranslation();

  return (
    <main className="container">
      <h1>{t('app.name')}</h1>
      <p>{t('app.tagline')}</p>
      <label>
        {t('language.label')}:{' '}
        <select
          value={i18n.language}
          onChange={(e) => void setLanguage(e.target.value as Language)}
        >
          {SUPPORTED_LANGUAGES.map((code) => (
            <option key={code} value={code}>
              {t(`language.${code}`)}
            </option>
          ))}
        </select>
      </label>
    </main>
  );
}

export default App;
