import { useEffect, useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError, request } from '../../api/client';
import Button from '../../components/ui/Button';
import Dialog, { ConfirmDialog } from '../../components/ui/Dialog';
import { Alert, ErrorState } from '../../components/ui/Feedback';
import { Select, TextField } from '../../components/ui/Field';
import { useI18n } from '../../i18n';
import type { MessageKey } from '../../i18n';
import type { CalendarEntry, CalendarName } from '../../types/api';

interface Props {
  date: string;
  nakshatras: CalendarName[];
  months: CalendarName[];
  onClose: () => void;
  /** Called only after the server has confirmed the save. */
  onSaved: (entry: CalendarEntry) => void;
  /** Called only once the server says the date has no entry. */
  onRemoved: (date: string, alreadyGone: boolean) => void;
  /** A delete failed in a way that leaves it unknown whether the entry is still there. */
  onUncertain: () => void;
}

const FIELDS = [
  'kollamYear',
  'kollamMonth',
  'kollamDay',
  'star1Id',
  'star1EndTime',
  'star2Id',
  'star2EndTime',
  'tithiEn',
  'tithiMl',
  'festivalEn',
  'festivalMl',
] as const;

type FieldName = (typeof FIELDS)[number];
type Values = Record<FieldName, string>;
type Errors = Partial<Record<FieldName, MessageKey>>;

const TEXT_FIELDS: readonly FieldName[] = ['tithiEn', 'tithiMl', 'festivalEn', 'festivalMl'];
const MAX_TEXT = 200;
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;

function toValues(entry: CalendarEntry): Values {
  return Object.fromEntries(FIELDS.map((name) => [name, String(entry[name] ?? '')])) as Values;
}

function isTooLong(value: string): boolean {
  return value.normalize('NFC').trim().length > MAX_TEXT;
}

function wholeNumber(value: string, min: number, max: number): boolean {
  return /^\d+$/.test(value) && Number(value) >= min && Number(value) <= max;
}

/** Checks only what was typed. Nothing is calculated or filled in. */
function validate(values: Values): Errors {
  const errors: Errors = {};
  const { kollamYear, kollamMonth, kollamDay, star1Id, star2Id } = values;
  if (kollamYear || kollamMonth || kollamDay) {
    for (const name of ['kollamYear', 'kollamMonth', 'kollamDay'] as const) {
      if (!values[name]) errors[name] = 'calendar.errors.kollamIncomplete';
    }
  }
  if (kollamYear && !wholeNumber(kollamYear, 1, 9999)) errors.kollamYear = 'calendar.errors.year';
  if (kollamDay && !wholeNumber(kollamDay, 1, 32)) errors.kollamDay = 'calendar.errors.day';
  if (kollamMonth && !wholeNumber(kollamMonth, 1, 12)) errors.kollamMonth = 'validation.invalid';
  for (const [star, end] of [
    ['star1Id', 'star1EndTime'],
    ['star2Id', 'star2EndTime'],
  ] as const) {
    if (values[star] && !wholeNumber(values[star], 1, 27)) errors[star] = 'validation.invalid';
    if (values[end] && !TIME.test(values[end])) errors[end] = 'calendar.errors.time';
    else if (values[end] && !values[star]) errors[star] = 'calendar.errors.timeWithoutStar';
  }
  if (star2Id && !star1Id) errors.star1Id = 'calendar.errors.star2WithoutStar1';
  if (star2Id && star2Id === star1Id) errors.star2Id = 'calendar.errors.sameStar';
  for (const name of TEXT_FIELDS) {
    if (isTooLong(values[name])) errors[name] = 'calendar.errors.tooLong';
  }
  return errors;
}

function toEntry(date: string, values: Values, version: number | null | undefined): CalendarEntry {
  const number = (value: string) => (value ? Number(value) : null);
  const words = (value: string) => value.trim() || null;
  return {
    date,
    mapped: true,
    kollamYear: number(values.kollamYear),
    kollamMonth: number(values.kollamMonth),
    kollamDay: number(values.kollamDay),
    star1Id: number(values.star1Id),
    star1EndTime: values.star1EndTime || null,
    star2Id: number(values.star2Id),
    star2EndTime: values.star2EndTime || null,
    tithiEn: words(values.tithiEn),
    tithiMl: words(values.tithiMl),
    festivalEn: words(values.festivalEn),
    festivalMl: words(values.festivalMl),
    // A new day has no version; an existing row must send the one it was read with.
    ...(typeof version === 'number' ? { version } : {}),
  };
}

function isEntryFor(date: string, value: CalendarEntry | undefined): value is CalendarEntry {
  return value?.date === date && typeof value.mapped === 'boolean';
}

function invalidReply(): ApiError {
  return new ApiError('invalid-response', 200, 'INVALID_RESPONSE');
}

export default function CalendarDayDialog({ date, nakshatras, months, onClose, onSaved, onRemoved, onUncertain }: Props) {
  const { t, language, errorText } = useI18n();
  const formId = useId();
  const [attempt, setAttempt] = useState(0);
  const [entry, setEntry] = useState<CalendarEntry>();
  const [loadError, setLoadError] = useState<unknown>(null);
  const [values, setValues] = useState<Values>();
  const [errors, setErrors] = useState<Errors>({});
  const [emptyError, setEmptyError] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const locked = useRef(false);

  // Read the day again on opening, so the version is the latest one.
  useEffect(() => {
    const controller = new AbortController();
    setEntry(undefined);
    setValues(undefined);
    setLoadError(null);
    setSaveError(null);
    setErrors({});
    setEmptyError(false);
    request<CalendarEntry>(`/calendar/${date}`, { signal: controller.signal }).then(
      (reply) => {
        if (controller.signal.aborted) return;
        if (!isEntryFor(date, reply)) return setLoadError(invalidReply());
        setEntry(reply);
        setValues(toValues(reply));
      },
      (error: unknown) => !controller.signal.aborted && setLoadError(error),
    );
    return () => controller.abort();
  }, [date, attempt]);

  const save = async (event: FormEvent) => {
    event.preventDefault();
    if (locked.current || !values || !entry) return;
    const found = validate(values);
    const empty = FIELDS.every((name) => !values[name].trim());
    setErrors(found);
    setEmptyError(empty);
    setSaveError(null);
    // A blank entry means nothing; removing a day is done with Delete.
    if (empty || Object.keys(found).length) return;

    locked.current = true;
    setBusy(true);
    try {
      const saved = await request<CalendarEntry>(`/calendar/${date}`, {
        method: 'PUT',
        body: toEntry(date, values, entry.version),
      });
      if (!isEntryFor(date, saved) || !saved.mapped) throw invalidReply();
      onSaved(saved);
    } catch (error) {
      const api = error instanceof ApiError ? error : undefined;
      setSaveError(api?.code ?? 'UNKNOWN');
      setErrors(
        Object.fromEntries(
          (api?.fields ?? [])
            .filter((item) => (FIELDS as readonly string[]).includes(item.field))
            .map((item) => [item.field, 'validation.invalid']),
        ),
      );
    } finally {
      locked.current = false;
      setBusy(false);
    }
  };

  const remove = async () => {
    try {
      await request<void>(`/calendar/${date}`, { method: 'DELETE' });
    } catch (error) {
      const code = error instanceof ApiError ? error.code : 'UNKNOWN';
      if (code === 'NOT_FOUND') return onRemoved(date, true);
      if (code === 'NETWORK_ERROR' || code === 'INVALID_RESPONSE') onUncertain();
      // The confirmation dialog shows the error and stays open.
      throw error;
    }
    onRemoved(date, false);
  };

  const field = (name: FieldName, label: MessageKey) => ({
    label: t(label),
    value: values?.[name] ?? '',
    // Length is reported while typing; other problems when saving.
    error:
      TEXT_FIELDS.includes(name) && isTooLong(values?.[name] ?? '')
        ? t('calendar.errors.tooLong')
        : errors[name] && errors[name] !== 'calendar.errors.tooLong'
          ? t(errors[name])
          : undefined,
    onChange: (event: { target: { value: string } }) => {
      setEmptyError(false);
      setValues((old) => (old ? { ...old, [name]: event.target.value } : old));
    },
  });

  const options = (list: CalendarName[]) => [
    <option key="" value="">
      {t('calendar.notSet')}
    </option>,
    ...list.map((item) => (
      <option key={item.id} value={item.id}>
        {language === 'ml' ? item.nameMl : item.nameEn}
      </option>
    )),
  ];

  // These failures can mean the screen no longer matches what is stored.
  const canReload = saveError === 'CONFLICT' || saveError === 'NETWORK_ERROR' || saveError === 'INVALID_RESPONSE';

  return (
    <>
      <Dialog
        open
        onClose={onClose}
        busy={busy}
        title={`${t(entry?.mapped ? 'calendar.editDay' : 'calendar.addDay')} · ${date}`}
        footer={
          <>
            {entry?.mapped && values && (
              <Button variant="danger" className="mr-auto" onClick={() => setConfirming(true)} disabled={busy}>
                {t('calendar.delete')}
              </Button>
            )}
            <Button variant="secondary" onClick={onClose} disabled={busy}>
              {t('actions.cancel')}
            </Button>
            <Button type="submit" form={formId} loading={busy} disabled={!values}>
              {t('actions.save')}
            </Button>
          </>
        }
      >
        {loadError !== null && <ErrorState error={loadError} onRetry={() => setAttempt((n) => n + 1)} />}
        {loadError === null && !values && <p role="status">{t('common.loading')}</p>}
        {values && (
          <form id={formId} onSubmit={(event) => void save(event)} noValidate>
            {saveError && (
              <Alert tone="error" className="mb-3">
                <p>{errorText(saveError)}</p>
                {canReload && (
                  <Button variant="secondary" onClick={() => setAttempt((n) => n + 1)} className="mt-2">
                    {t('calendar.loadLatest')}
                  </Button>
                )}
              </Alert>
            )}
            {emptyError && (
              <Alert tone="error" className="mb-3">
                {t('calendar.errors.empty')}
              </Alert>
            )}
            <fieldset disabled={busy} className="grid min-w-0 gap-3 sm:grid-cols-6">
              <TextField
                {...field('kollamYear', 'calendar.kollamYear')}
                containerClassName="sm:col-span-2"
                numeric
                inputMode="numeric"
                autoFocus
              />
              <Select {...field('kollamMonth', 'calendar.kollamMonth')} containerClassName="sm:col-span-2">
                {options(months)}
              </Select>
              <TextField
                {...field('kollamDay', 'calendar.kollamDay')}
                containerClassName="sm:col-span-2"
                numeric
                inputMode="numeric"
              />
              <Select {...field('star1Id', 'calendar.star1')} containerClassName="sm:col-span-4">
                {options(nakshatras)}
              </Select>
              <TextField
                {...field('star1EndTime', 'calendar.endTime')}
                containerClassName="sm:col-span-2"
                hint={t('calendar.timeHint')}
                numeric
                inputMode="text"
              />
              <Select {...field('star2Id', 'calendar.star2')} containerClassName="sm:col-span-4">
                {options(nakshatras)}
              </Select>
              <TextField
                {...field('star2EndTime', 'calendar.endTime')}
                containerClassName="sm:col-span-2"
                hint={t('calendar.timeHint')}
                numeric
                inputMode="text"
              />
              <TextField {...field('tithiMl', 'calendar.tithiMl')} containerClassName="sm:col-span-3" lang="ml" />
              <TextField {...field('tithiEn', 'calendar.tithiEn')} containerClassName="sm:col-span-3" lang="en" />
              <TextField {...field('festivalMl', 'calendar.festivalMl')} containerClassName="sm:col-span-3" lang="ml" />
              <TextField {...field('festivalEn', 'calendar.festivalEn')} containerClassName="sm:col-span-3" lang="en" />
            </fieldset>
          </form>
        )}
      </Dialog>
      <ConfirmDialog
        open={confirming}
        destructive
        title={`${t('calendar.deleteTitle')} · ${date}`}
        description={t('calendar.deleteWarning')}
        confirmLabel={t('calendar.delete')}
        onCancel={() => setConfirming(false)}
        onConfirm={remove}
      />
    </>
  );
}
