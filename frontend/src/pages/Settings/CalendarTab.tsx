import { useEffect, useState } from 'react';
import { ApiError, request } from '../../api/client';
import Badge from '../../components/ui/Badge';
import Button from '../../components/ui/Button';
import Card from '../../components/ui/Card';
import DataTable from '../../components/ui/DataTable';
import type { Column } from '../../components/ui/DataTable';
import { Alert, ErrorState } from '../../components/ui/Feedback';
import { Select } from '../../components/ui/Field';
import { ToastRegion, useToasts } from '../../components/ui/Toast';
import { useI18n } from '../../i18n';
import type { MessageKey } from '../../i18n';
import type { CalendarEntry, CalendarName, Role, Settings } from '../../types/api';
import { todayIst } from '../../utils/format';
import CalendarDayDialog from './CalendarDayDialog';
import CalendarImportDialog from './CalendarImportDialog';

const MONTH_KEYS = [
  'calendar.gregorianMonths.m1',
  'calendar.gregorianMonths.m2',
  'calendar.gregorianMonths.m3',
  'calendar.gregorianMonths.m4',
  'calendar.gregorianMonths.m5',
  'calendar.gregorianMonths.m6',
  'calendar.gregorianMonths.m7',
  'calendar.gregorianMonths.m8',
  'calendar.gregorianMonths.m9',
  'calendar.gregorianMonths.m10',
  'calendar.gregorianMonths.m11',
  'calendar.gregorianMonths.m12',
] as const;

const WEEKDAY_KEYS = [
  'calendar.weekdays.d0',
  'calendar.weekdays.d1',
  'calendar.weekdays.d2',
  'calendar.weekdays.d3',
  'calendar.weekdays.d4',
  'calendar.weekdays.d5',
  'calendar.weekdays.d6',
] as const;

const pad = (n: number) => String(n).padStart(2, '0');

// Plain calendar arithmetic in UTC, so the PC's time zone cannot shift a date.
function monthDates(year: number, month: number): string[] {
  const days = new Date(Date.UTC(year, month, 0)).getUTCDate();
  return Array.from({ length: days }, (_, i) => `${year}-${pad(month)}-${pad(i + 1)}`);
}

function invalidReply(): ApiError {
  return new ApiError('invalid-response', 200, 'INVALID_RESPONSE');
}

type Loaded<T> = { key: string } & ({ data: T } | { error: unknown });

/** Loads once per key; `retry` asks again. */
function useLoad<T>(key: string, load: (signal: AbortSignal) => Promise<T>) {
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<Loaded<T>>();
  const fullKey = `${key}#${attempt}`;

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal).then(
      (data) => !controller.signal.aborted && setResult({ key: fullKey, data }),
      (error: unknown) => !controller.signal.aborted && setResult({ key: fullKey, error }),
    );
    return () => controller.abort();
    // `load` is rebuilt on every render; the key says when its inputs changed.
  }, [fullKey]);

  const current = result?.key === fullKey ? result : undefined;
  return {
    loading: !current,
    data: current && 'data' in current ? current.data : undefined,
    error: current && 'error' in current ? current.error : undefined,
    retry: () => setAttempt((n) => n + 1),
    update: (change: (data: T) => T) =>
      setResult((old) => (old && 'data' in old ? { key: old.key, data: change(old.data) } : old)),
  };
}

export default function CalendarTab({ role }: { role: Role }) {
  const { t, language, errorText } = useI18n();
  const toasts = useToasts();
  const today = todayIst();
  const thisYear = Number(today.slice(0, 4));
  const [view, setView] = useState({ year: thisYear, month: Number(today.slice(5, 7)) });
  const [editing, setEditing] = useState<string | null>(null);
  const [importing, setImporting] = useState(false);

  const lookups = useLoad('lookups', async (signal) => {
    const [nakshatras, months] = await Promise.all([
      request<CalendarName[]>('/calendar/nakshatras', { signal }),
      request<CalendarName[]>('/calendar/months', { signal }),
    ]);
    if (!Array.isArray(nakshatras) || !nakshatras.length || !Array.isArray(months) || !months.length) {
      throw invalidReply();
    }
    return { nakshatras, months };
  });

  // Staff may write only if the temple allows it. The server still checks every save.
  const permission = useLoad(`permission-${role}`, async (signal) => {
    if (role !== 'COUNTER_STAFF') return role === 'ADMIN';
    const settings = await request<Settings>('/settings', { signal });
    if (typeof settings?.allowStaffCalendarEntry !== 'boolean') throw invalidReply();
    return settings.allowStaffCalendarEntry;
  });
  const canWrite = permission.data === true;

  const dates = monthDates(view.year, view.month);
  const entries = useLoad(`${view.year}-${view.month}`, async (signal) => {
    const list = await request<CalendarEntry[]>('/calendar', {
      query: { from: dates[0], to: dates[dates.length - 1] },
      signal,
    });
    if (!Array.isArray(list)) throw invalidReply();
    const byDate = new Map(list.map((entry) => [entry.date, entry]));
    // A day the server left out is unknown, not "not entered".
    return dates.map((date) => {
      const entry = byDate.get(date);
      if (typeof entry?.mapped !== 'boolean') throw invalidReply();
      return entry;
    });
  });

  if (lookups.error !== undefined) return <ErrorState error={lookups.error} onRetry={lookups.retry} />;
  if (!lookups.data) return <p role="status">{t('common.loading')}</p>;
  const { nakshatras, months } = lookups.data;

  const nameOf = (list: CalendarName[], id: number | null | undefined) => {
    const item = list.find((candidate) => candidate.id === id);
    return item ? (language === 'ml' ? item.nameMl : item.nameEn) : (id ?? '');
  };
  const star = (id: number | null | undefined, end: string | null | undefined) =>
    id ? [nameOf(nakshatras, id), end].filter(Boolean).join(' · ') : '—';

  // Offer a few years around today, plus whichever year is on screen.
  const firstYear = Math.min(thisYear - 2, view.year);
  const lastYear = Math.max(thisYear + 5, view.year);
  const step = (delta: number) => {
    const index = view.year * 12 + (view.month - 1) + delta;
    setView({ year: Math.floor(index / 12), month: (index % 12) + 1 });
  };

  // Related values share a column, so the table fits a 1366 px screen without hiding anything.
  const header = (key: MessageKey) => <span className="whitespace-normal">{t(key)}</span>;
  const columns: Column<CalendarEntry>[] = [
    {
      key: 'date',
      header: header('calendar.date'),
      cell: (entry) => (
        <div className="flex flex-col items-start gap-1">
          <p className="whitespace-nowrap">{entry.date}</p>
          <p className="text-sm text-slate/80">
            {t(WEEKDAY_KEYS[new Date(`${entry.date}T00:00:00Z`).getUTCDay()] ?? WEEKDAY_KEYS[0])}
          </p>
          {entry.date === today && <Badge tone="maroon">{t('calendar.today')}</Badge>}
          <Badge tone={entry.mapped ? 'success' : 'brass'}>
            {t(entry.mapped ? 'calendar.entered' : 'calendar.notEntered')}
          </Badge>
        </div>
      ),
    },
    ...(canWrite
      ? [
          {
            key: 'action',
            header: header('calendar.action'),
            cell: (entry: CalendarEntry) => {
              const label = t(entry.mapped ? 'actions.edit' : 'actions.add');
              return (
                <Button variant="secondary" aria-label={`${label} ${entry.date}`} onClick={() => setEditing(entry.date)}>
                  {label}
                </Button>
              );
            },
          },
        ]
      : []),
    {
      key: 'kollam',
      header: header('calendar.kollamDate'),
      cell: (entry) =>
        entry.kollamDay && entry.kollamMonth && entry.kollamYear
          ? `${entry.kollamDay} ${nameOf(months, entry.kollamMonth)} ${entry.kollamYear}`
          : '—',
    },
    {
      key: 'stars',
      header: header('calendar.starsColumn'),
      cell: (e) => (
        <div className="tabular-nums">
          <p>{star(e.star1Id, e.star1EndTime)}</p>
          {e.star2Id ? <p>{star(e.star2Id, e.star2EndTime)}</p> : null}
        </div>
      ),
    },
    {
      key: 'notes',
      header: header('calendar.tithiFestivalColumn'),
      cell: (e) => {
        const tithi = language === 'ml' ? e.tithiMl : e.tithiEn;
        const festival = language === 'ml' ? e.festivalMl : e.festivalEn;
        if (!tithi && !festival) return '—';
        return (
          <div className="wrap-anywhere">
            {tithi && (
              <p>
                {t('calendar.tithi')}: {tithi}
              </p>
            )}
            {festival && (
              <p>
                {t('calendar.festival')}: {festival}
              </p>
            )}
          </div>
        );
      },
    },
  ];

  return (
    <Card
      title={t('calendar.title')}
      actions={
        canWrite && (
          <Button variant="secondary" onClick={() => setImporting(true)}>
            {t('calendar.import.open')}
          </Button>
        )
      }
    >
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <Button variant="secondary" onClick={() => step(-1)}>
          {t('calendar.previousMonth')}
        </Button>
        <Select
          label={t('calendar.month')}
          value={view.month}
          onChange={(event) => setView({ ...view, month: Number(event.target.value) })}
        >
          {MONTH_KEYS.map((key, i) => (
            <option key={key} value={i + 1}>
              {t(key)}
            </option>
          ))}
        </Select>
        <Select
          label={t('calendar.year')}
          value={view.year}
          onChange={(event) => setView({ ...view, year: Number(event.target.value) })}
        >
          {Array.from({ length: lastYear - firstYear + 1 }, (_, i) => firstYear + i).map((year) => (
            <option key={year} value={year}>
              {year}
            </option>
          ))}
        </Select>
        <Button variant="secondary" onClick={() => step(1)}>
          {t('calendar.nextMonth')}
        </Button>
        <Button variant="ghost" onClick={() => setView({ year: thisYear, month: Number(today.slice(5, 7)) })}>
          {t('calendar.thisMonth')}
        </Button>
      </div>

      {permission.error !== undefined && (
        <Alert tone="error" className="mb-3" title={t('calendar.permissionFailed')}>
          <p>{errorText(permission.error instanceof ApiError ? permission.error.code : 'UNKNOWN')}</p>
          <Button variant="secondary" onClick={permission.retry} className="mt-2">
            {t('actions.retry')}
          </Button>
        </Alert>
      )}
      {permission.data === false && (
        <Alert className="mb-3">{t('calendar.readOnly')}</Alert>
      )}
      {entries.data && (
        <p className="mb-3 font-medium">
          {t('calendar.notEnteredCount')}: {entries.data.filter((entry) => !entry.mapped).length}
        </p>
      )}

      <DataTable
        caption={t('calendar.title')}
        columns={columns}
        rows={entries.data ?? []}
        rowKey={(entry) => entry.date}
        emptyTitle={t('calendar.empty')}
        loading={entries.loading}
        error={entries.error}
        onRetry={entries.retry}
      />

      {editing && (
        <CalendarDayDialog
          date={editing}
          nakshatras={nakshatras}
          months={months}
          onClose={() => setEditing(null)}
          onSaved={(saved) => {
            entries.update((list) => list.map((entry) => (entry.date === saved.date ? saved : entry)));
            setEditing(null);
            toasts.showToast({ tone: 'success', message: `${t('calendar.saved')} ${saved.date}`, autoHideMs: 5000 });
          }}
          onRemoved={(date, alreadyGone) => {
            entries.update((list) => list.map((entry) => (entry.date === date ? { date, mapped: false } : entry)));
            // Someone else removed it first, so the rest of the month may be stale too.
            if (alreadyGone) entries.retry();
            setEditing(null);
            const message = `${t(alreadyGone ? 'calendar.alreadyDeleted' : 'calendar.deleted')} ${date}`;
            toasts.showToast({ tone: alreadyGone ? 'info' : 'success', message, autoHideMs: 5000 });
          }}
          onUncertain={entries.retry}
        />
      )}
      {importing && (
        <CalendarImportDialog
          onClose={() => setImporting(false)}
          onImported={(count) => {
            setImporting(false);
            entries.retry();
            toasts.showToast({ tone: 'success', message: `${t('calendar.import.done')} ${count}`, autoHideMs: 5000 });
          }}
          onUncertain={entries.retry}
        />
      )}
      <ToastRegion {...toasts} />
    </Card>
  );
}
