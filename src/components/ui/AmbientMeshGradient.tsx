/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 * Premium Ambient Mesh Gradient & Orb System for frosted glass depth.
 * Lightweight, prefers-reduced-motion aware, pure GPU-composited CSS transform/opacity.
 */

import type { CSSProperties } from "react";

interface AmbientMeshGradientProps {
  className?: string;
  accentColor?: string;
  /** false when the Canvas preset is OFF — removes mesh/orbs/grain entirely */
  enabled?: boolean;
}

/**
 * Animated mesh gradient background with soft blurred orbs and subtle grain.
 * Uses GPU-composited CSS keyframes instead of JS animation loops to keep
 * main-thread TBT near zero while preserving the exact visual depth.
 */
export function AmbientMeshGradient({
  className = "",
  accentColor,
  enabled = true,
}: AmbientMeshGradientProps) {
  const accentStyle = (
    accentColor
      ? {
          "--mesh-accent": accentColor,
        }
      : {}
  ) as CSSProperties;

  if (!enabled) return null;

  return (
    <div
      aria-hidden="true"
      className={`pointer-events-none fixed inset-0 z-0 overflow-hidden ${className}`}
      style={accentStyle}
    >
      {/* Translucent mesh overlay — page canvas color comes from <body>, and
          AmbientBackdrop remains visible underneath. */}
      <div
        className="absolute inset-0 -z-10"
        style={{
          background: `radial-gradient(circle at 50% 50%, var(--bg-mesh-stop-1) 0%, transparent 60%), radial-gradient(circle at 20% 20%, var(--bg-mesh-stop-2) 0%, transparent 50%), radial-gradient(circle at 80% 80%, var(--bg-mesh-stop-3) 0%, transparent 50%), radial-gradient(circle at 30% 70%, var(--bg-mesh-stop-4) 0%, transparent 55%)`,
        }}
      />

      {/* Ambient floating orbs (pure CSS transform-only composited keyframes) */}
      <div
        className="ariya-orb-drift absolute -top-40 left-[-6%] h-[520px] w-[520px] rounded-full opacity-85"
        style={{
          background:
            "radial-gradient(circle, color-mix(in srgb, var(--mesh-accent, var(--accent)) 22%, transparent) 0%, transparent 65%)",
        }}
      />
      <div
        className="ariya-orb-drift absolute top-[50%] right-[-8%] h-[460px] w-[460px] rounded-full opacity-80"
        style={{
          background:
            "radial-gradient(circle, color-mix(in srgb, #06b6d4 18%, transparent) 0%, transparent 65%)",
          animationDelay: "-2.5s",
          animationDuration: "11.5s",
        }}
      />
      <div
        className="ariya-orb-drift absolute bottom-[20%] left-[10%] h-[400px] w-[400px] rounded-full opacity-75"
        style={{
          background:
            "radial-gradient(circle, color-mix(in srgb, #a855f7 16%, transparent) 0%, transparent 65%)",
          animationDelay: "-1.5s",
          animationDuration: "13s",
        }}
      />
      <div
        className="ariya-orb-drift absolute top-[15%] right-[20%] h-[340px] w-[340px] rounded-full opacity-70"
        style={{
          background:
            "radial-gradient(circle, color-mix(in srgb, #f472b6 14%, transparent) 0%, transparent 65%)",
          animationDelay: "-3.5s",
          animationDuration: "14.5s",
        }}
      />

      {/* Subtle grain/noise texture for tactile depth */}
      <div
        className="absolute inset-0 -z-10 opacity-40 pointer-events-none"
        style={{
          backgroundImage: `var(--bg-grain)`,
          backgroundBlendMode: "overlay",
          pointerEvents: "none",
        }}
        aria-hidden="true"
      />
    </div>
  );
}
