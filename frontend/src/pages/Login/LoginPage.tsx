import { useEffect, useRef, useState } from 'react';
import type { FormEvent, InputHTMLAttributes, ReactNode } from 'react';
import { ApiError, request } from '../../api/client';
import { useSession } from '../../api/session';
import { useI18n } from '../../i18n';
import type { MessageKey } from '../../i18n';
import LanguageToggle from '../../layouts/LanguageToggle';
import type { Branding, LoginRequest, Me } from '../../types/api';

/** A hung server must not leave the form disabled for ever. */
export const SUBMIT_TIMEOUT_MS = 30_000;

export const BUTTON =
  'cursor-pointer rounded-md bg-maroon px-4 py-2 font-medium text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass disabled:cursor-wait disabled:opacity-60';

/** Page frame for setup and login, which are shown without the app shell. */
export function AuthFrame({ children }: { children: ReactNode }) {
  const { t } = useI18n();
  return (
    <div className="flex min-h-screen flex-col bg-ivory text-slate">
      <header className="flex items-center justify-between gap-3 border-b-2 border-brass bg-white px-6 py-3">
        <p className="text-xl font-semibold text-maroon">{t('app.name')}</p>
        <LanguageToggle />
      </header>
      <main className="flex-1 px-6 py-4">{children}</main>
    </div>
  );
}

type FieldProps = InputHTMLAttributes<HTMLInputElement> & {
  name: string;
  label: MessageKey;
  error?: MessageKey;
  onValue: (value: string) => void;
};

export function Field({ label, error, onValue, name, ...input }: FieldProps) {
  const { t } = useI18n();
  const errorId = `${name}-error`;
  return (
    <div>
      <label htmlFor={name} className="block text-sm font-medium">
        {t(label)}
      </label>
      <input
        {...input}
        id={name}
        name={name}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        onChange={(event) => onValue(event.target.value)}
        className="mt-1 w-full rounded-md border border-slate/30 bg-white px-3 py-1.5 aria-invalid:border-maroon focus-visible:outline-2 focus-visible:outline-brass"
      />
      {error && (
        <p id={errorId} className="mt-1 text-sm text-maroon">
          {t(error)}
        </p>
      )}
    </div>
  );
}

/** Temple name and logo. Renders nothing until, and unless, the server provides them. */
function TempleBranding() {
  const { language } = useI18n();
  const [branding, setBranding] = useState<Branding | null>(null);
  const [logoFailed, setLogoFailed] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    request<Branding>('/public/branding', { signal: controller.signal }).then(
      (reply) => {
        const valid =
          typeof reply?.templeNameEn === 'string' && typeof reply.templeNameMl === 'string';
        if (!controller.signal.aborted && valid) setBranding(reply);
      },
      // Branding is decoration: on 404 or any failure the plain login page stays.
      () => undefined,
    );
    return () => controller.abort();
  }, []);

  if (!branding) return null;

  const names = [
    { lang: 'en', text: branding.templeNameEn.trim() },
    { lang: 'ml', text: branding.templeNameMl.trim() },
  ];
  if (language === 'ml') names.reverse();
  const name = names.find((candidate) => candidate.text);
  if (!name) return null;

  return (
    <div className="flex flex-col items-center gap-2 text-center">
      {branding.hasLogo === true && !logoFailed && (
        <img
          src="/api/public/branding/logo"
          alt={name.text}
          lang={name.lang}
          onError={() => setLogoFailed(true)}
          className="max-h-24 max-w-full object-contain"
        />
      )}
      <p lang={name.lang} className="w-full text-lg font-semibold break-words">
        {name.text}
      </p>
    </div>
  );
}

export default function LoginPage() {
  const { signedIn } = useSession();
  const { t, errorText } = useI18n();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<{ username?: MessageKey; password?: MessageKey }>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  // State updates lag behind a fast double Enter; a ref does not.
  const inFlight = useRef(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (inFlight.current) return;

    const found: typeof errors = {};
    if (!username.trim()) found.username = 'validation.required';
    if (!password) found.password = 'validation.required';
    setErrors(found);
    setFailure(null);
    if (found.username || found.password) return;

    inFlight.current = true;
    setBusy(true);
    try {
      const body: LoginRequest = { username: username.trim(), password };
      const me = await request<Me>('/auth/login', {
        method: 'POST',
        body,
        signal: AbortSignal.timeout(SUBMIT_TIMEOUT_MS),
      });
      if (!signedIn(me)) setFailure('INVALID_RESPONSE');
    } catch (error) {
      setFailure(error instanceof ApiError ? error.code : 'UNKNOWN');
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  return (
    <AuthFrame>
      <form
        method="post"
        noValidate
        onSubmit={(event) => void submit(event)}
        className="mx-auto mt-8 max-w-md space-y-4 rounded-lg border border-brass/40 bg-white p-6"
      >
        <TempleBranding />
        <div>
          <h1 className="text-xl font-semibold text-maroon">{t('auth.loginTitle')}</h1>
          <p className="text-sm">{t('session.loginRequired')}</p>
        </div>
        <Field
          name="username"
          label="fields.username"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          autoFocus
          value={username}
          onValue={setUsername}
          error={errors.username}
        />
        <Field
          name="password"
          type="password"
          label="fields.password"
          autoComplete="current-password"
          value={password}
          onValue={setPassword}
          error={errors.password}
        />
        {failure && (
          <p role="alert" className="text-maroon">
            {errorText(failure)}
          </p>
        )}
        <button type="submit" disabled={busy} className={`${BUTTON} w-full`}>
          {t(busy ? 'auth.submitting' : 'actions.login')}
        </button>
      </form>
    </AuthFrame>
  );
}
