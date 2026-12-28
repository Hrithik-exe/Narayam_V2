import type { ReactNode } from 'react';
import { NavLink } from 'react-router';
import { useSession } from '../api/session';
import { useI18n } from '../i18n';
import LanguageToggle from './LanguageToggle';

export default function AppShell({ children }: { children: ReactNode }) {
  const { state, logout, loggingOut, logoutError } = useSession();
  const { t, errorText } = useI18n();

  return (
    <div className="flex min-h-screen flex-col bg-ivory text-slate">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b-2 border-brass bg-white px-6 py-3">
        <p className="text-xl font-semibold text-maroon">{t('app.name')}</p>
        <div className="flex flex-wrap items-center gap-4">
          <LanguageToggle />
          {state.status === 'authenticated' && (
            <>
              <span className="font-medium">{state.me.displayName}</span>
              <span className="rounded-full border border-brass px-3 text-sm">
                {t(`roles.${state.me.role}`)}
              </span>
              <button
                type="button"
                disabled={loggingOut}
                onClick={() => void logout()}
                className="cursor-pointer rounded-md border border-maroon px-3 py-1 text-maroon focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass disabled:cursor-wait disabled:opacity-60"
              >
                {t('actions.logout')}
              </button>
            </>
          )}
        </div>
      </header>
      {state.status === 'authenticated' && logoutError && (
        <div role="alert" className="border-b border-maroon bg-white px-6 py-2 text-maroon">
          <p className="font-semibold">{t('session.logoutFailed')}</p>
          <p>{errorText(logoutError)}</p>
        </div>
      )}
      <div className="flex flex-1">
        {state.status === 'authenticated' && (
          <nav aria-label={t('nav.label')} className="w-48 shrink-0 border-r border-brass/40 bg-white p-3">
            {/* Only pages that exist are listed. NavLink sets aria-current="page". */}
            <ul className="space-y-1">
              <li>
                <NavLink
                  to="/settings"
                  className={({ isActive }) =>
                    `block rounded-md px-3 py-2 font-medium break-words focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass ${
                      isActive ? 'bg-maroon text-white' : 'text-slate hover:bg-maroon/10'
                    }`
                  }
                >
                  {t('settings.title')}
                </NavLink>
              </li>
            </ul>
          </nav>
        )}
        <main className="min-w-0 flex-1 p-6">{children}</main>
      </div>
    </div>
  );
}
