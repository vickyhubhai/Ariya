/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useRef, type PointerEvent, type ReactNode } from "react";

interface MagneticButtonProps {
  href: string;
  target?: string;
  rel?: string;
  onClick?: () => void;
  className?: string;
  children: ReactNode;
}

/**
 * Direct port of the attached MagneticButton elastic pointer pull:
 * tracks mouse pointer inside a compact magnetic field (dx * 0.32, dy * 0.42, 0.16s linear)
 * and snaps back with elastic spring overshoot (0.8s cubic-bezier(.34, 2.2, .5, 1)).
 */
export function MagneticButton({
  href,
  target,
  rel,
  onClick,
  className = "",
  children,
}: MagneticButtonProps) {
  const wrapRef = useRef<HTMLDivElement | null>(null);
  const btnRef = useRef<HTMLAnchorElement | null>(null);

  const handlePointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (e.pointerType !== "mouse") return;
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const wrap = wrapRef.current;
    const btn = btnRef.current;
    if (!wrap || !btn) return;

    const r = wrap.getBoundingClientRect();
    const dx = e.clientX - (r.left + r.width / 2);
    const dy = e.clientY - (r.top + r.height / 2);
    btn.style.transition = "transform 0.16s linear, filter 0.15s ease";
    btn.style.transform = `translate3d(${dx * 0.32}px, ${dy * 0.42}px, 0)`;
  };

  const handlePointerLeave = () => {
    const btn = btnRef.current;
    if (!btn) return;
    btn.style.transition =
      "transform 0.8s cubic-bezier(0.34, 2.2, 0.5, 1), filter 0.15s ease";
    btn.style.transform = "";
  };

  return (
    <div
      ref={wrapRef}
      onPointerMove={handlePointerMove}
      onPointerLeave={handlePointerLeave}
      className="inline-flex p-2 -m-2"
    >
      <a
        ref={btnRef}
        href={href}
        target={target}
        rel={rel}
        onClick={onClick}
        className={`accent-transition active:translate-y-[1px] active:brightness-95 inline-flex h-12 shrink-0 cursor-pointer items-center justify-center gap-2 whitespace-nowrap rounded-[var(--radius-full)] bg-[var(--accent)] px-6 font-sans text-sm font-bold tracking-tight text-[var(--text-on-accent)] shadow-[0_8px_28px_-8px_var(--accent-glow)] will-change-transform hover:brightness-110 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)] ${className}`}
      >
        {children}
      </a>
    </div>
  );
}
