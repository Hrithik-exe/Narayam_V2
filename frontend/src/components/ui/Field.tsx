import { useId } from 'react';
import type { ComponentProps, ReactNode } from 'react';

interface FieldProps {
  label: ReactNode;
  hint?: ReactNode;
  /** Already translated message. Its presence marks the control invalid. */
  error?: ReactNode;
  /** Classes for the wrapper; `className` goes to the control itself. */
  containerClassName?: string;
}

export type TextFieldProps = FieldProps &
  ComponentProps<'input'> & {
    /** Equal-width digits and a decimal keypad, for amounts and counts. */
    numeric?: boolean;
  };
export type SelectProps = FieldProps & ComponentProps<'select'>;
export type TextareaProps = FieldProps & ComponentProps<'textarea'>;

const CONTROL =
  'min-h-11 w-full rounded-md border bg-white px-3 py-2 text-slate ' +
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass ' +
  'disabled:cursor-not-allowed disabled:bg-ivory disabled:opacity-70';

interface ControlProps {
  id: string;
  'aria-invalid': ComponentProps<'input'>['aria-invalid'];
  'aria-describedby': string | undefined;
  className: string;
}

interface FieldFrameProps extends FieldProps {
  id?: string;
  describedBy?: string;
  invalid?: ComponentProps<'input'>['aria-invalid'];
  className?: string;
  children: (control: ControlProps) => ReactNode;
}

function isShown(node: ReactNode): boolean {
  return node !== undefined && node !== null && node !== false && node !== '';
}

/** Label, hint and error around one control, wired together by id. */
function FieldFrame({
  label,
  hint,
  error,
  containerClassName = '',
  id,
  describedBy,
  invalid,
  className = '',
  children,
}: FieldFrameProps) {
  const generatedId = useId();
  const controlId = id ?? generatedId;
  const hintId = `${controlId}-hint`;
  const errorId = `${controlId}-error`;
  const hasHint = isShown(hint);
  const hasError = isShown(error);
  const ids = [describedBy, hasHint && hintId, hasError && errorId].filter(Boolean).join(' ');

  return (
    <div className={`flex flex-col gap-1 ${containerClassName}`}>
      <label htmlFor={controlId} className="font-medium">
        {label}
      </label>
      {children({
        id: controlId,
        'aria-invalid': hasError ? true : invalid,
        'aria-describedby': ids || undefined,
        className: `${CONTROL} ${hasError ? 'border-red-700' : 'border-slate/50'} ${className}`,
      })}
      {hasHint && (
        <p id={hintId} className="text-sm text-slate/80">
          {hint}
        </p>
      )}
      {hasError && (
        <p id={errorId} className="text-sm font-medium text-red-800">
          {error}
        </p>
      )}
    </div>
  );
}

export function TextField({
  label,
  hint,
  error,
  containerClassName,
  numeric = false,
  id,
  className = '',
  inputMode,
  'aria-describedby': describedBy,
  'aria-invalid': invalid,
  ...rest
}: TextFieldProps) {
  return (
    <FieldFrame
      {...{ label, hint, error, containerClassName, id, describedBy, invalid }}
      className={numeric ? `tabular-nums ${className}` : className}
    >
      {(control) => (
        <input {...rest} {...control} inputMode={inputMode ?? (numeric ? 'decimal' : undefined)} />
      )}
    </FieldFrame>
  );
}

export function Select({
  label,
  hint,
  error,
  containerClassName,
  id,
  className,
  'aria-describedby': describedBy,
  'aria-invalid': invalid,
  ...rest
}: SelectProps) {
  return (
    <FieldFrame {...{ label, hint, error, containerClassName, id, describedBy, invalid, className }}>
      {(control) => <select {...rest} {...control} />}
    </FieldFrame>
  );
}

export function Textarea({
  label,
  hint,
  error,
  containerClassName,
  id,
  className,
  rows = 3,
  'aria-describedby': describedBy,
  'aria-invalid': invalid,
  ...rest
}: TextareaProps) {
  return (
    <FieldFrame {...{ label, hint, error, containerClassName, id, describedBy, invalid, className }}>
      {(control) => <textarea {...rest} {...control} rows={rows} />}
    </FieldFrame>
  );
}
