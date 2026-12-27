import { useCallback, useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useI18n } from '../../i18n';
import Button from './Button';
import { Alert } from './Feedback';
import type { AlertTone } from './Feedback';

export interface ToastOptions {
  tone: AlertTone;
  /** Already translated. */
  message: ReactNode;
  /** Ignored for errors and warnings, which stay until dismissed. */
  autoHideMs?: number;
}

export interface ToastItem extends ToastOptions {
  id: number;
}

/** Page-level toast list: render <ToastRegion {...} /> once in the page that calls this. */
export function useToasts() {
  const [toasts, setToasts] = useState<ToastItem[]>([]);
  const nextId = useRef(0);

  const showToast = useCallback((options: ToastOptions) => {
    nextId.current += 1;
    const id = nextId.current;
    setToasts((list) => [...list, { ...options, id }]);
  }, []);

  const dismissToast = useCallback((id: number) => {
    setToasts((list) => list.filter((toast) => toast.id !== id));
  }, []);

  return { toasts, showToast, dismissToast };
}

export interface ToastRegionProps {
  toasts: readonly ToastItem[];
  dismissToast: (id: number) => void;
}

export function ToastRegion({ toasts, dismissToast }: ToastRegionProps) {
  return (
    <div
      aria-live="polite"
      className="fixed right-4 bottom-4 z-50 flex max-h-[calc(100vh-2rem)] w-96 max-w-[calc(100vw-2rem)] flex-col gap-2 overflow-y-auto"
    >
      {toasts.map((toast) => (
        <Toast key={toast.id} toast={toast} dismissToast={dismissToast} />
      ))}
    </div>
  );
}

function Toast({ toast, dismissToast }: { toast: ToastItem; dismissToast: (id: number) => void }) {
  const { t } = useI18n();
  const { id, tone, message, autoHideMs } = toast;
  const temporary = tone === 'info' || tone === 'success';

  useEffect(() => {
    if (!temporary || !autoHideMs) return;
    const timer = setTimeout(() => dismissToast(id), autoHideMs);
    return () => clearTimeout(timer);
  }, [temporary, autoHideMs, id, dismissToast]);

  return (
    // The white backing keeps translucent tones readable over page content.
    <div className="shrink-0 rounded-md bg-white shadow-lg">
      <Alert tone={tone}>
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0 break-words">{message}</div>
          <Button variant="ghost" onClick={() => dismissToast(id)} className="shrink-0">
            {t('actions.close')}
          </Button>
        </div>
      </Alert>
    </div>
  );
}
