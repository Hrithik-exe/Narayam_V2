import { useRef, useState } from 'react';
import type { ChangeEvent } from 'react';
import { ApiError, request, requestBlob } from '../../api/client';
import Button from '../../components/ui/Button';
import DataTable from '../../components/ui/DataTable';
import Dialog from '../../components/ui/Dialog';
import { Alert } from '../../components/ui/Feedback';
import { useI18n } from '../../i18n';
import type { MessageKey } from '../../i18n';
import type { CalendarImportResult } from '../../types/api';

interface Props {
  onClose: () => void;
  /** Called only after the server has confirmed a real import. */
  onImported: (count: number) => void;
  /** A real import failed in a way that leaves it unknown whether days were saved. */
  onUncertain: () => void;
}

type Format = 'csv' | 'xlsx';
type Task = Format | 'preview' | 'import';
type RowError = CalendarImportResult['errors'][number];
interface Report {
  valid: number;
  invalid: number;
  errors: RowError[];
}

const MAX_BYTES = 1024 * 1024;
/** Enough to fix a file, without freezing the screen on thousands of rows. */
const MAX_SHOWN = 200;

const FILE_TYPES: Record<Format, string> = {
  csv: 'text/csv',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
};

const ROW_ERRORS: Partial<Record<string, MessageKey>> = {
  CONFLICT: 'calendar.import.rowErrors.CONFLICT',
  DUPLICATE: 'calendar.import.rowErrors.DUPLICATE',
  EMPTY: 'calendar.import.rowErrors.EMPTY',
  INVALID: 'calendar.import.rowErrors.INVALID',
  REQUIRED: 'calendar.import.rowErrors.REQUIRED',
};

function invalidReply(): ApiError {
  return new ApiError('invalid-response', 200, 'INVALID_RESPONSE');
}

/** Returns the counts and rows only if every part has the expected shape. */
function toReport(value: unknown): Report | undefined {
  if (typeof value !== 'object' || value === null) return undefined;
  const { valid, invalid, errors } = value as Record<string, unknown>;
  const count = (n: unknown): n is number => typeof n === 'number' && Number.isInteger(n) && n >= 0;
  if (!count(valid) || !count(invalid) || !Array.isArray(errors)) return undefined;
  const rowsOk = errors.every((item: unknown) => {
    const row = item as Partial<RowError> | null;
    return count(row?.row) && typeof row?.field === 'string' && typeof row?.code === 'string';
  });
  return rowsOk ? { valid, invalid, errors: errors as RowError[] } : undefined;
}

export default function CalendarImportDialog({ onClose, onImported, onUncertain }: Props) {
  const { t, errorText } = useI18n();
  const input = useRef<HTMLInputElement>(null);
  const locked = useRef(false);
  const [task, setTask] = useState<Task | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [fileError, setFileError] = useState<MessageKey | null>(null);
  const [report, setReport] = useState<Report>();
  /** True only after a successful check of the file now selected. */
  const [checked, setChecked] = useState(false);
  const [failure, setFailure] = useState<{ code: string; uncertain?: boolean } | null>(null);

  const ready = checked && report !== undefined && report.valid > 0 && report.invalid === 0;

  const reset = () => {
    setReport(undefined);
    setChecked(false);
    setFailure(null);
  };

  /** One action at a time; the ref locks before React redraws the buttons. */
  const run = async (next: Task, work: () => Promise<void>) => {
    if (locked.current) return;
    locked.current = true;
    setTask(next);
    try {
      await work();
    } finally {
      locked.current = false;
      setTask(null);
    }
  };

  const download = (format: Format) =>
    run(format, async () => {
      setFailure(null);
      try {
        const blob = await requestBlob('/calendar/template', { query: { format } });
        // A web page or error text must never be saved as a template.
        if (!blob.size || !blob.type.startsWith(FILE_TYPES[format])) throw invalidReply();
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `calendar-template.${format}`;
        document.body.append(link);
        link.click();
        link.remove();
        setTimeout(() => URL.revokeObjectURL(url), 0);
      } catch (error) {
        setFailure({ code: error instanceof ApiError ? error.code : 'UNKNOWN' });
      }
    });

  const choose = (event: ChangeEvent<HTMLInputElement>) => {
    const picked = event.target.files?.[0] ?? null;
    // Cleared so that picking the same file again, after correcting it, is noticed.
    event.target.value = '';
    if (!picked) return;
    reset();
    const problem: MessageKey | null = !/\.(csv|xlsx)$/i.test(picked.name)
      ? 'calendar.import.badType'
      : picked.size === 0
        ? 'calendar.import.emptyFile'
        : picked.size > MAX_BYTES
          ? 'calendar.import.tooLarge'
          : null;
    setFileError(problem);
    setFile(problem ? null : picked);
  };

  const upload = async (dryRun: boolean): Promise<Report> => {
    if (!file) throw new ApiError('invalid-response', 0, 'UNKNOWN');
    const body = new FormData();
    body.append('file', file);
    const reply = await request<CalendarImportResult>('/calendar/import', {
      method: 'POST',
      query: { dryRun },
      body,
    });
    const result = toReport(reply);
    if (!result || reply.dryRun !== dryRun) throw invalidReply();
    return result;
  };

  const send = (dryRun: boolean) =>
    run(dryRun ? 'preview' : 'import', async () => {
      if (!file || (!dryRun && !ready)) return;
      reset();
      try {
        const result = await upload(dryRun);
        if (dryRun) {
          setReport(result);
          setChecked(true);
          return;
        }
        if (result.invalid !== 0 || result.valid === 0) throw invalidReply();
        onImported(result.valid);
      } catch (error) {
        const api = error instanceof ApiError ? error : undefined;
        const code = api?.code ?? 'UNKNOWN';
        // A refused file may list its rows; an unreadable or oversized one does not.
        if (code === 'IMPORT_INVALID') setReport(toReport(api?.params));
        const uncertain = !dryRun && (code === 'NETWORK_ERROR' || code === 'INVALID_RESPONSE');
        setFailure({ code, uncertain });
        if (uncertain) onUncertain();
      }
    });

  return (
    <Dialog
      open
      onClose={onClose}
      busy={task !== null}
      title={t('calendar.import.title')}
      footer={
        <>
          <Button
            variant="secondary"
            onClick={() => void send(true)}
            disabled={!file || task !== null}
            loading={task === 'preview'}
          >
            {t('calendar.import.preview')}
          </Button>
          <Button onClick={() => void send(false)} disabled={!ready || task !== null} loading={task === 'import'}>
            {t('calendar.import.run')}
          </Button>
        </>
      }
    >
      <div className="flex flex-col gap-3">
        <p>{t('calendar.import.addOnly')}</p>
        <p className="text-sm text-slate/80">{t('calendar.import.excelTip')}</p>
        <div className="flex flex-wrap gap-2">
          {(['csv', 'xlsx'] as const).map((format) => (
            <Button
              key={format}
              variant="secondary"
              onClick={() => void download(format)}
              disabled={task !== null}
              loading={task === format}
            >
              {t(format === 'csv' ? 'calendar.import.templateCsv' : 'calendar.import.templateXlsx')}
            </Button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-3 border-t border-brass/40 pt-3">
          <input ref={input} type="file" accept=".csv,.xlsx" onChange={choose} className="hidden" />
          <Button variant="secondary" onClick={() => input.current?.click()} disabled={task !== null}>
            {t('calendar.import.choose')}
          </Button>
          <span className="min-w-0 wrap-anywhere">{file ? file.name : t('calendar.import.noFile')}</span>
          {file && (
            <Button
              variant="ghost"
              disabled={task !== null}
              onClick={() => {
                reset();
                setFile(null);
              }}
            >
              {t('actions.clear')}
            </Button>
          )}
        </div>

        {fileError && <Alert tone="error">{t(fileError)}</Alert>}
        {failure && (
          <Alert tone="error">
            <p>{errorText(failure.code)}</p>
            {failure.code === 'IMPORT_INVALID' && !report?.errors.length && <p>{t('calendar.import.fileHelp')}</p>}
            {failure.uncertain && <p>{t('calendar.import.uncertain')}</p>}
          </Alert>
        )}

        {report && (
          <>
            <Alert tone={report.invalid === 0 && report.valid > 0 ? 'info' : 'warning'}>
              <p className="tabular-nums">
                {t('calendar.import.validRows')}: {report.valid} · {t('calendar.import.invalidRows')}:{' '}
                {report.invalid}
              </p>
              <p>{t(ready ? 'calendar.import.readyNote' : 'calendar.import.nothingSaved')}</p>
            </Alert>
            {report.errors.length > MAX_SHOWN && (
              <p className="tabular-nums">
                {t('calendar.import.shownErrors')}: {MAX_SHOWN} / {report.errors.length}
              </p>
            )}
            {report.errors.length > 0 && (
              <DataTable
                caption={t('calendar.import.errorTable')}
                emptyTitle={t('calendar.empty')}
                rows={report.errors.slice(0, MAX_SHOWN)}
                rowKey={(error) => `${error.row}-${error.field}`}
                columns={[
                  { key: 'row', header: t('calendar.import.row'), numeric: true, cell: (error) => error.row },
                  // The column name exactly as it is written in the spreadsheet.
                  { key: 'field', header: t('calendar.import.field'), cell: (error) => <code>{error.field}</code> },
                  {
                    key: 'problem',
                    header: t('calendar.import.problem'),
                    cell: (error) => {
                      const key = ROW_ERRORS[error.code];
                      return key ? t(key) : <code>{error.code}</code>;
                    },
                  },
                ]}
              />
            )}
          </>
        )}
      </div>
    </Dialog>
  );
}
