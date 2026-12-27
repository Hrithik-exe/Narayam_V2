import { useId, useState } from 'react';
import type { KeyboardEvent, ReactNode } from 'react';

export interface TabItem {
  id: string;
  label: ReactNode;
  content: ReactNode;
}

export interface TabsProps {
  /** Accessible name of the tab list, already translated. */
  label: string;
  /** Pass only the tabs the current role may use. */
  tabs: readonly TabItem[];
  /** Set together with `onChange` to control the selection from outside. */
  activeId?: string;
  onChange?: (id: string) => void;
}

export default function Tabs({ label, tabs, activeId, onChange }: TabsProps) {
  const baseId = useId();
  const [ownId, setOwnId] = useState<string>();
  const [visited, setVisited] = useState<ReadonlySet<string>>(new Set());
  const wanted = activeId ?? ownId;
  // Fall back to the first tab if the wanted one is not offered, e.g. after a role change.
  const current = tabs.find((tab) => tab.id === wanted) ?? tabs[0];

  // A panel stays mounted once opened, so half-filled forms survive a tab switch.
  if (current && !visited.has(current.id)) {
    setVisited(new Set(visited).add(current.id));
  }

  if (!current) return null;

  const select = (id: string) => {
    setOwnId(id);
    onChange?.(id);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const buttons = [...event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="tab"]')];
    const index = buttons.findIndex((button) => button === event.target);
    const last = tabs.length - 1;
    const next = {
      ArrowLeft: index === 0 ? last : index - 1,
      ArrowRight: index === last ? 0 : index + 1,
      Home: 0,
      End: last,
    }[event.key];
    const tab = next === undefined ? undefined : tabs[next];
    if (index < 0 || next === undefined || !tab || event.altKey || event.ctrlKey || event.metaKey) return;
    event.preventDefault();
    buttons[next]?.focus();
    select(tab.id);
  };

  return (
    <div>
      <div role="tablist" aria-label={label} onKeyDown={onKeyDown} className="flex flex-wrap gap-1 border-b border-brass/40">
        {tabs.map((tab) => {
          const selected = tab.id === current.id;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              id={`${baseId}-tab-${tab.id}`}
              aria-selected={selected}
              aria-controls={`${baseId}-panel-${tab.id}`}
              tabIndex={selected ? 0 : -1}
              onClick={() => select(tab.id)}
              className={`cursor-pointer border-b-4 px-4 py-2 font-medium focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brass ${
                selected ? 'border-maroon text-maroon' : 'border-transparent text-slate hover:bg-maroon/10'
              }`}
            >
              {tab.label}
            </button>
          );
        })}
      </div>
      {tabs.map((tab) => (
        <div
          key={tab.id}
          role="tabpanel"
          id={`${baseId}-panel-${tab.id}`}
          aria-labelledby={`${baseId}-tab-${tab.id}`}
          hidden={tab.id !== current.id}
          tabIndex={0}
          className="pt-4 focus-visible:outline-2 focus-visible:outline-brass"
        >
          {(tab.id === current.id || visited.has(tab.id)) && tab.content}
        </div>
      ))}
    </div>
  );
}
