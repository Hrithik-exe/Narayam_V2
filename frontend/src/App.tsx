import { BrowserRouter, Navigate, Route, Routes } from 'react-router';
import { SessionGate, SessionProvider } from './api/session';
import { I18nProvider } from './i18n';
import AppShell from './layouts/AppShell';

export default function App() {
  return (
    <I18nProvider>
      <SessionProvider>
        <BrowserRouter>
          <AppShell>
            <SessionGate>
              <Routes>
                {/* Pages are added here as they are built. Unknown addresses go home. */}
                <Route path="/" element={null} />
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </SessionGate>
          </AppShell>
        </BrowserRouter>
      </SessionProvider>
    </I18nProvider>
  );
}
