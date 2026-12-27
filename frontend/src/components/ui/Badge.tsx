import type { ComponentProps } from 'react';

export type BadgeTone = 'neutral' | 'maroon' | 'brass' | 'success' | 'danger';

export interface BadgeProps extends ComponentProps<'span'> {
  /** `brass` is also the warning tone. */
  tone?: BadgeTone;
}

// Brass is only a fill and border: as small text on white its contrast is too low.
const TONES: Record<BadgeTone, string> = {
  neutral: 'border-slate/30 bg-slate/5 text-slate',
  maroon: 'border-maroon/40 bg-maroon/10 text-maroon',
  brass: 'border-brass bg-brass/15 text-slate',
  success: 'border-green-700/40 bg-green-50 text-green-900',
  danger: 'border-red-700/40 bg-red-50 text-red-900',
};

export default function Badge({ tone = 'neutral', className = '', ...rest }: BadgeProps) {
  return (
    <span
      {...rest}
      className={`inline-block whitespace-nowrap rounded-full border px-3 py-0.5 text-sm font-medium tabular-nums ${TONES[tone]} ${className}`}
    />
  );
}
