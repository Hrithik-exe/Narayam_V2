import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import type { ComponentType, ReactNode } from 'react';
import { Navigate, Outlet, useLocation } from 'react-router';
import { useI18n } from '../i18n';
import type { Me, SetupStatus } from '../types/api';
import { ApiError, request, setCsrfToken } from './client';

export type SessionState =
  | { status: 'loading' }
  | { status: 'error'; code: string }
  | { status: 'setupRequired' }
  | { status: 'loggedOut' }
  | { status: 'authenticated'; me: Me };

interface Session {
  state: SessionState;
  /** Asks the server again. */
  reload: () => void;
  /** Call with the reply of login or setup. Returns false if it is not a valid `Me`. */
  signedIn: (me: Me) => boolean;
  logout: () => Promise<void>;
  loggingOut: boolean;
  /** Error code of a logout the server did not confirm. */
  logoutError: string | null;
}

const TIMEOUT_MS = 10_000;

const SessionContext = createContext<Session | null>(null);

function errorCode(error: unknown): string {
  return error instanceof ApiError ? error.code : 'UNKNOWN';
}

function isUnauthorized(error: unknown): boolean {
  return error instanceof ApiError && error.status === 401;
}

function isMe(value: Me | undefined): value is Me {
  return typeof value?.role === 'string' && typeof value.csrfToken === 'string';
}

async function loadSession(signal: AbortSignal): Promise<SessionState> {
  const setup = await request<SetupStatus>('/setup/status', { signal });
  if (typeof setup?.initialized !== 'boolean') {
    return { status: 'error', code: 'INVALID_RESPONSE' };
  }
  if (!setup.initialized) {
    setCsrfToken(null);
    return { status: 'setupRequired' };
  }
  try {
    // The client keeps the CSRF token from this reply.
    const me = await request<Me>('/auth/me', { signal });
    if (!isMe(me)) {
      setCsrfToken(null);
      return { status: 'error', code: 'INVALID_RESPONSE' };
    }
    return { status: 'authenticated', me };
  } catch (error) {
    if (isUnauthorized(error)) {
      return { status: 'loggedOut' };
    }
    throw error;
  }
}

export function SessionProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<SessionState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  const [loggingOut, setLoggingOut] = useState(false);
  const [logoutError, setLogoutError] = useState<string | null>(null);

  // One check per attempt. Failures wait for the user to press Retry.
  useEffect(() => {
    const controller = new AbortController();
    let cancelled = false;
    const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);

    loadSession(controller.signal)
      .then((next) => {
        if (!cancelled) setState(next);
      })
      .catch((error: unknown) => {
        if (cancelled) return;
        const code = controller.signal.aborted ? 'NETWORK_ERROR' : errorCode(error);
        setState({ status: 'error', code });
      })
      .finally(() => clearTimeout(timer));

    return () => {
      cancelled = true;
      clearTimeout(timer);
      controller.abort();
    };
  }, [attempt]);

  const reload = useCallback(() => {
    setState({ status: 'loading' });
    setLogoutError(null);
    setAttempt((n) => n + 1);
  }, []);

  const signedIn = useCallback((me: Me) => {
    if (!isMe(me)) {
      setCsrfToken(null);
      return false;
    }
    setLogoutError(null);
    setState({ status: 'authenticated', me });
    return true;
  }, []);

  const logout = useCallback(async () => {
    setLoggingOut(true);
    setLogoutError(null);
    try {
      // The client adds the CSRF token and forgets it once the server confirms.
      await request<void>('/auth/logout', { method: 'POST' });
      setState({ status: 'loggedOut' });
    } catch (error) {
      if (isUnauthorized(error)) {
        // The server says there is no session left to end.
        setState({ status: 'loggedOut' });
      } else {
        setLogoutError(errorCode(error));
      }
    } finally {
      setLoggingOut(false);
    }
  }, []);

  const value = useMemo(
    () => ({ state, reload, signedIn, logout, loggingOut, logoutError }),
    [state, reload, signedIn, logout, loggingOut, logoutError],
  );

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): Session {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error('useSession must be used inside SessionProvider');
  }
  return context;
}

/**
 * Layout route that keeps the address in step with the session: not set up -> /setup,
 * logged out -> /login, logged in -> never /setup or /login.
 */
export function SessionGate({ statusFrame: Frame }: { statusFrame: ComponentType<{ children: ReactNode }> }) {
  const { state, reload } = useSession();
  const { t, errorText } = useI18n();
  const { pathname } = useLocation();
  // The router ignores case and trailing slashes, so compare the same way.
  const path = pathname.toLowerCase().replace(/(?<=.)\/+$/, '');

  if (state.status === 'loading' || state.status === 'error') {
    const card = 'mx-auto mt-8 max-w-lg rounded-lg border border-brass/40 bg-white p-6 text-center';
    return (
      <Frame>
        {state.status === 'loading' ? (
          <p role="status" className={card}>
            {t('common.loading')}
          </p>
        ) : (
          <section className={card} aria-live="polite">
            <h1 className="text-xl font-semibold text-maroon">{t('session.checkFailed')}</h1>
            <p className="mt-2">{errorText(state.code)}</p>
            <button
              type="button"
              onClick={reload}
              className="mt-4 cursor-pointer rounded-md bg-maroon px-4 py-2 text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass"
            >
              {t('actions.retry')}
            </button>
          </section>
        )}
      </Frame>
    );
  }

  if (state.status === 'authenticated') {
    return path === '/setup' || path === '/login' ? <Navigate to="/" replace /> : <Outlet />;
  }
  const home = state.status === 'setupRequired' ? '/setup' : '/login';
  return path === home ? <Outlet /> : <Navigate to={home} replace />;
}
