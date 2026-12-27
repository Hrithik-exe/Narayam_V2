import { useId } from 'react';
import type { Key, KeyboardEvent, MouseEvent, ReactNode } from 'react';
import { useI18n } from '../../i18n';
import { EmptyState, ErrorState } from './Feedback';

export interface Column<T> {
  /** Unique within the table. */
  key: string;
  header: ReactNode;
  cell: (row: T) => ReactNode;
  /** Right-aligned equal-width digits, for money and counts. */
  numeric?: boolean;
}

export interface DataTableProps<T> {
  /** Names the table for screen readers. */
  caption: ReactNode;
  columns: readonly Column<T>[];
  rows: readonly T[];
  rowKey: (row: T) => Key;
  emptyTitle: ReactNode;
  loading?: boolean;
  /** Whatever was thrown while loading; null or undefined means no error. */
  error?: unknown;
  onRetry?: () => void;
  /** Makes rows clickable and reachable with Tab, activated by Enter or Space. */
  onRowActivate?: (row: T) => void;
}

const INTERACTIVE = 'a, button, input, select, textarea, label';

export default function DataTable<T,>({
  caption,
  columns,
  rows,
  rowKey,
  emptyTitle,
  loading = false,
  error,
  onRetry,
  onRowActivate,
}: DataTableProps<T>) {
  const { t } = useI18n();
  const captionId = useId();

  if (error !== undefined && error !== null) {
    return <ErrorState error={error} onRetry={onRetry} />;
  }
  if (loading) {
    return (
      <p role="status" className="rounded-lg border border-brass/40 bg-white px-6 py-8 text-center">
        {t('common.loading')}
      </p>
    );
  }
  if (rows.length === 0) {
    return <EmptyState title={emptyTitle} />;
  }

  const activateByClick = (event: MouseEvent, row: T) => {
    // Buttons and links inside a row do their own job only.
    if (event.target instanceof Element && event.target.closest(INTERACTIVE)) return;
    onRowActivate?.(row);
  };

  const activateByKey = (event: KeyboardEvent, row: T) => {
    if (event.target !== event.currentTarget || event.repeat) return;
    if (event.key !== 'Enter' && event.key !== ' ') return;
    event.preventDefault();
    onRowActivate?.(row);
  };

  return (
    // Focusable so the keyboard can scroll a wide table sideways.
    <div
      role="region"
      aria-labelledby={captionId}
      tabIndex={0}
      className="w-full min-w-0 overflow-x-auto rounded-lg border border-brass/40 bg-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass"
    >
      <table className="min-w-full border-collapse text-left">
        <caption id={captionId} className="sr-only">
          {caption}
        </caption>
        <thead className="border-b-2 border-brass bg-ivory">
          <tr>
            {columns.map((column) => (
              <th
                key={column.key}
                scope="col"
                className={`px-4 py-2 font-semibold whitespace-nowrap ${column.numeric ? 'text-right' : ''}`}
              >
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr
              key={rowKey(row)}
              tabIndex={onRowActivate ? 0 : undefined}
              onClick={onRowActivate ? (event) => activateByClick(event, row) : undefined}
              onKeyDown={onRowActivate ? (event) => activateByKey(event, row) : undefined}
              className={`border-b border-slate/10 last:border-b-0 ${
                onRowActivate
                  ? 'cursor-pointer hover:bg-brass/10 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brass'
                  : ''
              }`}
            >
              {columns.map((column) => (
                <td
                  key={column.key}
                  className={`px-4 py-2 align-top ${column.numeric ? 'text-right tabular-nums whitespace-nowrap' : ''}`}
                >
                  {column.cell(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
