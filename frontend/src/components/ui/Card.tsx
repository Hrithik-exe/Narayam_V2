import { useId } from 'react';
import type { ComponentProps, ReactNode } from 'react';

export interface CardProps extends Omit<ComponentProps<'section'>, 'title'> {
  title?: ReactNode;
  /** Buttons or filters shown beside the title. */
  actions?: ReactNode;
}

export default function Card({ title, actions, className = '', children, ...rest }: CardProps) {
  const titleId = useId();

  return (
    <section
      aria-labelledby={title ? titleId : undefined}
      {...rest}
      className={`rounded-lg border border-brass/40 bg-white p-5 ${className}`}
    >
      {(title || actions) && (
        <header className="mb-3 flex flex-wrap items-center justify-between gap-3">
          {title && (
            <h2 id={titleId} className="text-lg font-semibold text-maroon">
              {title}
            </h2>
          )}
          {actions && <div className="ml-auto flex flex-wrap items-center gap-2">{actions}</div>}
        </header>
      )}
      {children}
    </section>
  );
}
