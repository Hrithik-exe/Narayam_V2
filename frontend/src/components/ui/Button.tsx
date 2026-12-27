import type { ComponentProps } from 'react';

export type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost';

export interface ButtonProps extends ComponentProps<'button'> {
  variant?: ButtonVariant;
  /** Disables the button and marks it busy while an action runs. */
  loading?: boolean;
}

const BASE =
  'inline-flex min-h-11 cursor-pointer items-center justify-center gap-2 rounded-md border px-4 py-2 font-medium ' +
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brass ' +
  'disabled:cursor-not-allowed disabled:opacity-60 aria-busy:cursor-wait';

const VARIANTS: Record<ButtonVariant, string> = {
  primary: 'border-maroon bg-maroon text-white enabled:hover:brightness-110',
  secondary: 'border-slate/50 bg-white text-slate enabled:hover:bg-ivory',
  danger: 'border-red-700 bg-red-700 text-white enabled:hover:bg-red-800',
  ghost: 'border-transparent bg-transparent text-maroon enabled:hover:bg-maroon/10',
};

export default function Button({
  variant = 'primary',
  loading = false,
  disabled,
  type = 'button',
  className = '',
  children,
  ...rest
}: ButtonProps) {
  return (
    <button
      {...rest}
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`${BASE} ${VARIANTS[variant]} ${className}`}
    >
      {loading && (
        <span
          aria-hidden="true"
          className="size-4 shrink-0 animate-spin rounded-full border-2 border-current border-r-transparent"
        />
      )}
      {children}
    </button>
  );
}
