/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { AnchorHTMLAttributes, ButtonHTMLAttributes, ReactNode } from "react";

type Variant = "primary" | "secondary" | "ghost";
type Size = "sm" | "md" | "lg";

interface BaseProps {
  variant?: Variant;
  size?: Size;
  children: ReactNode;
  className?: string;
}

type ButtonProps = BaseProps &
  ButtonHTMLAttributes<HTMLButtonElement> & {
    href?: undefined;
  };

type AnchorProps = BaseProps &
  AnchorHTMLAttributes<HTMLAnchorElement> & {
    href: string;
  };

export type DotButtonProps = ButtonProps | AnchorProps;

const VARIANT_CLASSES: Record<Variant, string> = {
  primary:
    "bg-[var(--accent)] text-[var(--text-on-accent)] border border-[var(--accent)] hover:brightness-110 hover:shadow-[0_0_28px_-4px_var(--accent-glow)] shadow-[0_0_24px_-6px_var(--accent-glow)]",
  secondary:
    "glass-clear text-[var(--text-primary)] border hover:bg-[var(--bg-surface-hover)] hover:border-[var(--accent-border)]",
  ghost:
    "bg-transparent text-[var(--text-secondary)] border border-[var(--border-hairline)] hover:text-[var(--text-primary)] hover:border-[var(--border-strong)] hover:bg-[var(--bg-surface)]",
};

const SIZE_CLASSES: Record<Size, string> = {
  sm: "px-3.5 py-1.5 text-xs gap-1.5",
  md: "px-4 py-2.5 text-sm gap-2",
  lg: "px-5 py-3 text-sm gap-2.5",
};

export function DotButton(props: DotButtonProps) {
  const { variant = "secondary", size = "md", className = "", children } = props;
  const classes = `accent-transition hover:-translate-y-[1px] active:translate-y-0 active:scale-[0.96] inline-flex items-center justify-center rounded-[var(--radius-md)] font-medium tracking-tight whitespace-nowrap cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)] disabled:opacity-45 disabled:pointer-events-none ${VARIANT_CLASSES[variant]} ${SIZE_CLASSES[size]} ${className}`;

  if (typeof props.href === "string") {
    const {
      href,
      variant: _v,
      size: _s,
      className: _c,
      children: _ch,
      ...anchorRest
    } = props as AnchorProps;
    return (
      <a href={href} className={classes} {...anchorRest}>
        {children}
      </a>
    );
  }

  const {
    variant: _v,
    size: _s,
    className: _c,
    children: _ch,
    type = "button",
    ...buttonRest
  } = props as ButtonProps;
  return (
    <button type={type} className={classes} {...buttonRest}>
      {children}
    </button>
  );
}
