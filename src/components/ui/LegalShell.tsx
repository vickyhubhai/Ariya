/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Shared shell for static legal pages (Privacy Policy / Terms & Conditions).
 * Server-safe (no hooks) so both pages prerender without hydration risk.
 */

import { ArrowLeft } from "lucide-react";
import type { ReactNode } from "react";

interface LegalShellProps {
  kicker: string;
  title: string;
  updated: string;
  otherHref: string;
  otherLabel: string;
  children: ReactNode;
}

export function LegalShell({
  kicker,
  title,
  updated,
  otherHref,
  otherLabel,
  children,
}: LegalShellProps) {
  return (
    <div className="relative min-h-screen bg-[var(--bg-canvas)] text-[var(--text-primary)]">
      <div className="mx-auto max-w-3xl px-5 py-10 sm:px-8 sm:py-16">
        <div className="mb-10 flex flex-wrap items-center justify-between gap-3">
          <a
            href="/"
            className="accent-transition active:scale-[0.96] inline-flex items-center gap-2 rounded-[var(--radius-full)] border border-[var(--border-hairline)] px-3.5 py-1.5 font-mono text-xs text-[var(--text-secondary)] transition-colors hover:border-[var(--border-strong)] hover:text-[var(--text-primary)] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)]"
          >
            <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Back to Ariya</span>
          </a>
          <a
            href={otherHref}
            className="accent-transition font-mono text-xs text-[var(--text-secondary)] underline-offset-4 transition-colors hover:text-[var(--text-primary)] hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)]"
          >
            {otherLabel}
          </a>
        </div>

        <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
          {kicker}
        </p>
        <h1
          className="font-display mt-3 text-4xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-5xl"
          style={{ textWrap: "balance" }}
        >
          {title}
        </h1>
        <p className="mt-3 font-mono text-xs tracking-wider text-[var(--text-muted)] uppercase">
          {updated}
        </p>

        <div className="glass-panel mt-10 rounded-[var(--radius-segment-outer)] border p-6 sm:p-10">
          {children}
        </div>

        <p className="mt-8 text-center font-mono text-[11px] tracking-wider text-[var(--text-muted)]">
          Ariya by Astrix · Open-source under the GNU GPL-3.0 License
        </p>
      </div>
    </div>
  );
}

export function LegalH2({ children }: { children: ReactNode }) {
  return (
    <h2 className="font-sans mt-9 mb-3 text-lg font-bold tracking-tight text-[var(--text-primary)] first:mt-0">
      {children}
    </h2>
  );
}

export function LegalP({ children }: { children: ReactNode }) {
  return (
    <p className="font-sans text-[15px] leading-7 text-[var(--text-secondary)]">
      {children}
    </p>
  );
}

export function LegalList({ children }: { children: ReactNode }) {
  return (
    <ul className="list-disc space-y-2 pl-5 font-sans text-[15px] leading-7 text-[var(--text-secondary)] marker:text-[var(--accent)]">
      {children}
    </ul>
  );
}

export function LegalLink({
  href,
  children,
}: {
  href: string;
  children: ReactNode;
}) {
  const external = href.startsWith("http");
  return (
    <a
      href={href}
      {...(external
        ? { target: "_blank", rel: "noopener noreferrer" }
        : {})}
      className="accent-transition font-medium text-[var(--accent-luminous)] underline-offset-4 transition-colors hover:text-[var(--text-primary)] hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)]"
    >
      {children}
    </a>
  );
}
