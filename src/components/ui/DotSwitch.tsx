/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

interface DotSwitchProps {
  label: string;
  checked: boolean;
  onToggle: () => void;
  segmentClass?: string;
}

export function DotSwitch({
  label,
  checked,
  onToggle,
  segmentClass = "rounded-[var(--radius-sm)]",
}: DotSwitchProps) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={onToggle}
      className={`accent-transition active:scale-[0.96] flex w-full cursor-pointer items-center justify-between gap-3 border border-[var(--border-hairline)] bg-[var(--bg-canvas)] px-3.5 py-2.5 text-left hover:border-[var(--border-strong)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)] ${segmentClass}`}
    >
      <span className="font-mono text-xs tracking-wide text-[var(--text-secondary)]">
        {label}
      </span>
      <span
        aria-hidden="true"
        className={`accent-transition relative inline-flex h-5 w-9 shrink-0 items-center rounded-[var(--radius-full)] border ${
          checked
            ? "border-[var(--accent)] bg-[var(--accent-soft)]"
            : "border-[var(--border-strong)] bg-[var(--bg-surface-elevated)]"
        }`}
      >
        <span
          className={`accent-transition block h-3 w-3 rounded-[var(--radius-full)] transition-transform ${
            checked
              ? "translate-x-4.5 bg-[var(--accent)]"
              : "translate-x-1 bg-[var(--text-muted)]"
          }`}
        />
      </span>
    </button>
  );
}
