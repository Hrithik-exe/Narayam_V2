import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router';
import { SessionGate, SessionProvider } from './api/session';
import { I18nProvider } from './i18n';
import AppShell from './layouts/AppShell';
import LoginPage from './pages/Login/LoginPage';
import SettingsPage from './pages/Settings/SettingsPage';
import SetupPage from './pages/Setup/SetupPage';

export default function App() {
  return (
    <I18nProvider>
      <SessionProvider>
        <BrowserRouter>
          <Routes>
            <Route element={<SessionGate statusFrame={AppShell} />}>
              <Route path="/setup" element={<SetupPage />} />
              <Route path="/login" element={<LoginPage />} />
              <Route
                element={
                  <AppShell>
                    <Outlet />
                  </AppShell>
                }
              >
                {/* Pages are added here as they are built. Unknown addresses go home. */}
                <Route path="/" element={null} />
                {/* Every role may open Settings; the page limits what each can change. */}
                <Route path="/settings" element={<SettingsPage />} />
                <Route path="*" element={<Navigate to="/" replace />} />
              </Route>
            </Route>
          </Routes>
        </BrowserRouter>
      </SessionProvider>
    </I18nProvider>
  );
}
