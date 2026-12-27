import { Fragment } from 'react';
import { useI18n } from '../i18n';
import type { Language } from '../i18n';

const LANGUAGES: readonly Language[] = ['en', 'ml'];

export default function LanguageToggle() {
  const { language, setLanguage, t } = useI18n();

  return (
    <div role="group" aria-label={t('language.label')} className="flex items-center gap-1">
      {LANGUAGES.map((option, index) => (
        <Fragment key={option}>
          {index > 0 && (
            <span aria-hidden="true" className="text-brass">
              |
            </span>
          )}
          <button
            type="button"
            lang={option}
            aria-pressed={language === option}
            onClick={() => setLanguage(option)}
            className="cursor-pointer rounded-md px-2 py-1 aria-pressed:bg-maroon aria-pressed:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass"
          >
            {t(`language.${option}`)}
          </button>
        </Fragment>
      ))}
    </div>
  );
}
