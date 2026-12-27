import { useSession } from '../../api/session';
import Tabs from '../../components/ui/Tabs';
import { useI18n } from '../../i18n';
import CalendarTab from './CalendarTab';

export default function SettingsPage() {
  const { state } = useSession();
  const { t } = useI18n();

  if (state.status !== 'authenticated') return null;

  // Every role may read the calendar. Further tabs are added here, filtered by role, as they are built.
  const tabs = [
    { id: 'calendar', label: t('settings.tabs.calendar'), content: <CalendarTab role={state.me.role} /> },
  ];

  return (
    <div className="flex min-w-0 flex-col gap-4">
      <h1 className="text-2xl font-semibold text-maroon">{t('settings.title')}</h1>
      <Tabs label={t('settings.tabsLabel')} tabs={tabs} />
    </div>
  );
}
