import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError, request } from '../../api/client';
import { useSession } from '../../api/session';
import { useI18n } from '../../i18n';
import type { MessageKey } from '../../i18n';
import type { Me, SetupRequest } from '../../types/api';
import { AuthFrame, BUTTON, Field, SUBMIT_TIMEOUT_MS } from '../Login/LoginPage';

const EMPTY = {
  templeNameEn: '',
  templeNameMl: '',
  addressEn: '',
  addressMl: '',
  phone: '',
  adminUsername: '',
  adminDisplayName: '',
  adminPassword: '',
  confirmPassword: '',
};

type Name = keyof typeof EMPTY;
type Errors = Partial<Record<Name, MessageKey>>;

const REQUIRED: readonly Name[] = [
  'templeNameEn',
  'templeNameMl',
  'adminUsername',
  'adminDisplayName',
  'adminPassword',
  'confirmPassword',
];

function validate(values: typeof EMPTY): Errors {
  const errors: Errors = {};
  for (const name of REQUIRED) {
    // Spaces are allowed inside a password, so only the other fields are trimmed.
    const value = name.endsWith('Password') ? values[name] : values[name].trim();
    if (!value) errors[name] = 'validation.required';
  }
  // The contract limits passwords to 8-72 bytes, not characters.
  const bytes = new TextEncoder().encode(values.adminPassword).length;
  if (!errors.adminPassword && (bytes < 8 || bytes > 72)) {
    errors.adminPassword = 'validation.passwordLength';
  }
  if (!errors.confirmPassword && values.confirmPassword !== values.adminPassword) {
    errors.confirmPassword = 'validation.passwordMismatch';
  }
  return errors;
}

function toRequest(values: typeof EMPTY): SetupRequest {
  return {
    templeNameEn: values.templeNameEn.trim(),
    templeNameMl: values.templeNameMl.trim(),
    addressEn: values.addressEn.trim() || undefined,
    addressMl: values.addressMl.trim() || undefined,
    phone: values.phone.trim() || undefined,
    adminUsername: values.adminUsername.trim(),
    adminDisplayName: values.adminDisplayName.trim(),
    adminPassword: values.adminPassword,
  };
}

export default function SetupPage() {
  const { signedIn, reload } = useSession();
  const { t, errorText } = useI18n();
  const [values, setValues] = useState(EMPTY);
  const [errors, setErrors] = useState<Errors>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);

  const alreadyDone = failure === 'ALREADY_INITIALIZED';

  function field(name: Name, label: MessageKey) {
    return {
      name,
      label,
      value: values[name],
      error: errors[name],
      onValue: (value: string) => setValues((current) => ({ ...current, [name]: value })),
    };
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (inFlight.current) return;

    const found = validate(values);
    setErrors(found);
    setFailure(null);
    const first = Object.keys(EMPTY).find((name) => name in found);
    if (first) {
      event.currentTarget.querySelector<HTMLInputElement>(`[name="${first}"]`)?.focus();
      return;
    }

    inFlight.current = true;
    setBusy(true);
    try {
      // Per the contract, this reply is `Me` with a session cookie: the admin is logged in.
      const me = await request<Me>('/setup', {
        method: 'POST',
        body: toRequest(values),
        signal: AbortSignal.timeout(SUBMIT_TIMEOUT_MS),
      });
      if (!signedIn(me)) setFailure('INVALID_RESPONSE');
    } catch (error) {
      if (!(error instanceof ApiError)) {
        setFailure('UNKNOWN');
        return;
      }
      setFailure(error.code);
      setErrors(
        Object.fromEntries(
          error.fields.map(({ field: name }) => [name, 'validation.invalid' as const]),
        ),
      );
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  const section = 'grid gap-x-6 gap-y-2 sm:grid-cols-2';
  const legend = 'mb-1 font-semibold text-maroon';

  return (
    <AuthFrame>
      <form
        method="post"
        noValidate
        onSubmit={(event) => void submit(event)}
        className="mx-auto max-w-3xl space-y-3 rounded-lg border border-brass/40 bg-white px-6 py-4"
      >
        <div>
          <h1 className="text-xl font-semibold text-maroon">{t('auth.setupTitle')}</h1>
          <p className="text-sm">{t('session.setupRequired')}</p>
        </div>
        <fieldset>
          <legend className={legend}>{t('auth.templeSection')}</legend>
          <div className={section}>
            <Field {...field('templeNameEn', 'fields.templeNameEn')} lang="en" autoFocus />
            <Field {...field('templeNameMl', 'fields.templeNameMl')} lang="ml" />
            <Field {...field('addressEn', 'fields.addressEn')} lang="en" />
            <Field {...field('addressMl', 'fields.addressMl')} lang="ml" />
            <Field {...field('phone', 'fields.phone')} type="tel" />
          </div>
        </fieldset>
        <fieldset>
          <legend className={legend}>{t('auth.adminSection')}</legend>
          <div className={section}>
            <Field
              {...field('adminUsername', 'fields.username')}
              autoComplete="username"
              autoCapitalize="none"
              spellCheck={false}
            />
            <Field {...field('adminDisplayName', 'fields.displayName')} autoComplete="name" />
            <Field
              {...field('adminPassword', 'fields.password')}
              type="password"
              autoComplete="new-password"
            />
            <Field
              {...field('confirmPassword', 'fields.confirmPassword')}
              type="password"
              autoComplete="new-password"
            />
          </div>
        </fieldset>
        {failure && (
          <p role="alert" className="text-maroon">
            {errorText(failure)}
          </p>
        )}
        {alreadyDone ? (
          <button type="button" onClick={reload} className={BUTTON}>
            {t('auth.goToLogin')}
          </button>
        ) : (
          <button type="submit" disabled={busy} className={BUTTON}>
            {t(busy ? 'auth.submitting' : 'auth.completeSetup')}
          </button>
        )}
      </form>
    </AuthFrame>
  );
}
