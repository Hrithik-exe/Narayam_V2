import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import type { ErrorCode } from '../types/api';
import en from './en.json';
import ml from './ml.json';

type Shape<T> = { [K in keyof T]: T[K] extends string ? string : Shape<T[K]> };

// Checked both ways, so a key missing from either file fails `tsc --noEmit`.
const messages = { en, ml } satisfies { en: Shape<typeof ml>; ml: Shape<typeof en> };

// Every contract error code (plus the client's own) must have a message.
en.errors satisfies Record<ErrorCode | 'NETWORK_ERROR' | 'INVALID_RESPONSE' | 'UNKNOWN', string>;

export type Language = keyof typeof messages;

type Leaves<T, P extends string = ''> = {
  [K in keyof T & string]: T[K] extends string ? `${P}${K}` : Leaves<T[K], `${P}${K}.`>;
}[keyof T & string];

export type MessageKey = Leaves<typeof en>;

const STORAGE_KEY = 'narayam.language';

function storedLanguage(): Language {
  try {
    return localStorage.getItem(STORAGE_KEY) === 'en' ? 'en' : 'ml';
  } catch {
    // Storage can be blocked; the default language still works.
    return 'ml';
  }
}

function lookup(language: Language, key: string): string | undefined {
  let node: unknown = messages[language];
  for (const part of key.split('.')) {
    if (typeof node !== 'object' || node === null || !Object.hasOwn(node, part)) {
      return undefined;
    }
    node = (node as Record<string, unknown>)[part];
  }
  return typeof node === 'string' ? node : undefined;
}

interface I18n {
  language: Language;
  setLanguage: (language: Language) => void;
  t: (key: MessageKey) => string;
  /** Message for an ApiError code; unrecognised codes get the generic message. */
  errorText: (code: string) => string;
}

const I18nContext = createContext<I18n | null>(null);

export function I18nProvider({ children }: { children: ReactNode }) {
  const [language, setLanguageState] = useState<Language>(storedLanguage);

  useEffect(() => {
    document.documentElement.lang = language;
  }, [language]);

  const setLanguage = useCallback((next: Language) => {
    setLanguageState(next);
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch {
      // The choice then lasts only until the page is closed.
    }
  }, []);

  const value = useMemo<I18n>(
    () => ({
      language,
      setLanguage,
      t: (key) => lookup(language, key) ?? key,
      errorText: (code) => lookup(language, `errors.${code}`) ?? messages[language].errors.UNKNOWN,
    }),
    [language, setLanguage],
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18n {
  const context = useContext(I18nContext);
  if (!context) {
    throw new Error('useI18n must be used inside I18nProvider');
  }
  return context;
}
