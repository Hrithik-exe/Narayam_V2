import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import type { MouseEvent, ReactNode } from 'react';
import { useI18n } from '../../i18n';
import { ApiError } from '../../api/client';
import Button from './Button';
import { Alert } from './Feedback';

export interface DialogProps {
  open: boolean;
  /** Called for the close button, Escape and (if enabled) a backdrop click. */
  onClose: () => void;
  title: ReactNode;
  description?: ReactNode;
  children?: ReactNode;
  footer?: ReactNode;
  /** While true the dialog cannot be dismissed. */
  busy?: boolean;
  closeOnBackdrop?: boolean;
  hideCloseButton?: boolean;
}

export default function Dialog({ open, ...rest }: DialogProps) {
  // Mounting only while open gives every opening a fresh form.
  return open ? <OpenDialog {...rest} /> : null;
}

function OpenDialog({
  onClose,
  title,
  description,
  children,
  footer,
  busy = false,
  closeOnBackdrop = false,
  hideCloseButton = false,
}: Omit<DialogProps, 'open'>) {
  const { t } = useI18n();
  const ref = useRef<HTMLDialogElement>(null);
  const pressedBackdrop = useRef(false);
  const titleId = useId();
  const descriptionId = useId();

  // showModal() makes the rest of the page inert, which keeps focus inside.
  useLayoutEffect(() => {
    const dialog = ref.current;
    const trigger = document.activeElement;
    dialog?.showModal();
    return () => {
      dialog?.close();
      if (trigger instanceof HTMLElement && trigger.isConnected) {
        trigger.focus();
      }
    };
  }, []);

  // Listen on the document: a button that becomes disabled drops focus outside the dialog,
  // and browsers may force-close on a second Escape unless the key press itself is cancelled.
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      const dialogs = document.querySelectorAll('dialog[open]');
      if (event.key !== 'Escape' || event.isComposing || dialogs[dialogs.length - 1] !== ref.current) {
        return;
      }
      event.preventDefault();
      if (!busy && !event.repeat) {
        onClose();
      }
    };
    document.addEventListener('keydown', onKeyDown);
    return () => document.removeEventListener('keydown', onKeyDown);
  }, [busy, onClose]);

  const isBackdrop = (event: MouseEvent) => event.target === ref.current;

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      aria-busy={busy || undefined}
      onCancel={(event) => {
        event.preventDefault();
        if (!busy) onClose();
      }}
      // If the browser closes it anyway, keep the page state in step with what is shown.
      onClose={() => {
        const dialog = ref.current;
        if (!dialog || dialog.open || !dialog.isConnected) return;
        if (busy) dialog.showModal();
        else onClose();
      }}
      onMouseDown={(event) => {
        pressedBackdrop.current = isBackdrop(event);
      }}
      onClick={(event) => {
        // Both ends of the click must be outside, so dragging out of a text box does nothing.
        if (closeOnBackdrop && !busy && pressedBackdrop.current && isBackdrop(event)) onClose();
      }}
      className="m-auto max-h-[calc(100vh-2rem)] w-[min(36rem,calc(100vw-2rem))] flex-col overflow-hidden rounded-lg border border-brass bg-white p-0 text-slate backdrop:bg-slate/50 open:flex"
    >
      <header className="flex items-start justify-between gap-3 border-b border-brass/40 px-5 py-3">
        <h2 id={titleId} className="text-lg font-semibold text-maroon">
          {title}
        </h2>
        {!hideCloseButton && (
          <Button variant="ghost" onClick={onClose} disabled={busy}>
            {t('actions.close')}
          </Button>
        )}
      </header>
      <div className="min-h-0 overflow-y-auto px-5 py-4">
        {description && (
          <p id={descriptionId} className="mb-3">
            {description}
          </p>
        )}
        {children}
      </div>
      {footer && <footer className="flex flex-wrap justify-end gap-3 border-t border-brass/40 px-5 py-3">{footer}</footer>}
    </dialog>
  );
}

export interface ConfirmDialogProps {
  open: boolean;
  onCancel: () => void;
  /** Return a promise for server work. A rejection is shown in the dialog. Close it on success. */
  onConfirm: () => void | Promise<void>;
  title: ReactNode;
  description?: ReactNode;
  /** Extra inputs such as a reason or a password. */
  children?: ReactNode;
  confirmLabel?: ReactNode;
  confirmDisabled?: boolean;
  destructive?: boolean;
  busy?: boolean;
  closeOnBackdrop?: boolean;
}

export function ConfirmDialog({ open, ...rest }: ConfirmDialogProps) {
  return open ? <OpenConfirmDialog {...rest} /> : null;
}

function OpenConfirmDialog({
  onCancel,
  onConfirm,
  title,
  description,
  children,
  confirmLabel,
  confirmDisabled = false,
  destructive = false,
  busy = false,
  closeOnBackdrop = false,
}: Omit<ConfirmDialogProps, 'open'>) {
  const { t, errorText } = useI18n();
  const [pending, setPending] = useState(false);
  const [errorCode, setErrorCode] = useState<string | null>(null);
  // A ref locks at once, before React has drawn the disabled button.
  const locked = useRef(false);
  const working = busy || pending;

  const confirm = async () => {
    if (locked.current) return;
    locked.current = true;
    setPending(true);
    setErrorCode(null);
    try {
      await onConfirm();
    } catch (error) {
      setErrorCode(error instanceof ApiError ? error.code : 'UNKNOWN');
    } finally {
      locked.current = false;
      setPending(false);
    }
  };

  return (
    <Dialog
      open
      onClose={onCancel}
      title={title}
      description={description}
      busy={working}
      closeOnBackdrop={closeOnBackdrop}
      hideCloseButton
      footer={
        <>
          <Button variant="secondary" onClick={onCancel} disabled={working}>
            {t('actions.cancel')}
          </Button>
          <Button
            variant={destructive ? 'danger' : 'primary'}
            onClick={() => void confirm()}
            loading={working}
            disabled={confirmDisabled}
          >
            {confirmLabel ?? t('actions.confirm')}
          </Button>
        </>
      }
    >
      {children}
      {errorCode && (
        <Alert tone="error" className="mt-3">
          {errorText(errorCode)}
        </Alert>
      )}
    </Dialog>
  );
}
