import type { ComponentProps, ReactNode } from 'react';
import { ApiError } from '../../api/client';
import { useI18n } from '../../i18n';
import Button from './Button';

export type AlertTone = 'info' | 'success' | 'warning' | 'error';

export interface AlertProps extends Omit<ComponentProps<'div'>, 'title' | 'role'> {
  tone?: AlertTone;
  title?: ReactNode;
}

const TONES: Record<AlertTone, string> = {
  info: 'border-slate/40 bg-white text-slate',
  success: 'border-green-700 bg-green-50 text-green-900',
  warning: 'border-brass bg-brass/15 text-slate',
  error: 'border-red-700 bg-red-50 text-red-900',
};

export function Alert({ tone = 'info', title, className = '', children, ...rest }: AlertProps) {
  return (
    <div
      {...rest}
      role={tone === 'error' || tone === 'warning' ? 'alert' : 'status'}
      className={`rounded-md border-l-4 px-4 py-3 ${TONES[tone]} ${className}`}
    >
      {title && <p className="font-semibold">{title}</p>}
      {children}
    </div>
  );
}

export interface EmptyStateProps {
  title: ReactNode;
  children?: ReactNode;
  action?: ReactNode;
}

export function EmptyState({ title, children, action }: EmptyStateProps) {
  return (
    <div className="rounded-lg border border-dashed border-slate/30 bg-white px-6 py-8 text-center">
      <p className="font-semibold">{title}</p>
      {children && <div className="mt-1 text-slate/80">{children}</div>}
      {action && <div className="mt-4 flex justify-center">{action}</div>}
    </div>
  );
}

export interface ErrorStateProps {
  /** Whatever was thrown. An ApiError is shown by its code. */
  error: unknown;
  onRetry?: () => void;
}

export function ErrorState({ error, onRetry }: ErrorStateProps) {
  const { t, errorText } = useI18n();
  const code = error instanceof ApiError ? error.code : 'UNKNOWN';

  return (
    <div role="alert" className="rounded-lg border border-red-700 bg-red-50 px-6 py-6 text-center text-red-900">
      <p className="font-semibold">{errorText(code)}</p>
      {/* The raw code lets support identify codes that have no message of their own. */}
      <p className="text-sm">
        <code>{code}</code>
      </p>
      {onRetry && (
        <Button variant="secondary" onClick={onRetry} className="mt-4">
          {t('actions.retry')}
        </Button>
      )}
    </div>
  );
}
