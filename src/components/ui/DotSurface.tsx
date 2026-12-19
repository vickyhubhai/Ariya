/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { HTMLAttributes, ReactNode } from "react";

interface DotSurfaceProps extends HTMLAttributes<HTMLDivElement> {
  children: ReactNode;
  elevated?: boolean;
  radiusClass?: string;
}

export function DotSurface({
  children,
  elevated = false,
  radiusClass = "rounded-[var(--radius-segment-outer)]",
  className = "",
  ...rest
}: DotSurfaceProps) {
  const surfaceClass = elevated
    ? "glass-frosted"
    : "glass-clear";

  return (
    <div
      className={`accent-transition border ${radiusClass} ${surfaceClass} ${className}`}
      {...rest}
    >
      {children}
    </div>
  );
}
