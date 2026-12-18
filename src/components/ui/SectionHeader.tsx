/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

interface SectionHeaderProps {
  kicker: string;
  title: string;
  subtitle?: string;
}

export function SectionHeader({ kicker, title, subtitle }: SectionHeaderProps) {
  return (
    <div className="mb-10 max-w-2xl space-y-3">
      <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
        {kicker}
      </p>
      <h2
        className="font-display text-3xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-4xl"
        style={{ textWrap: "balance" }}
      >
        {title}
      </h2>
      {subtitle && (
        <p className="text-base leading-relaxed text-[var(--text-secondary)]">
          {subtitle}
        </p>
      )}
    </div>
  );
}
