/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 * Premium Ambient Mesh Gradient & Orb System for frosted glass depth.
 * Lightweight, prefers-reduced-motion aware, and transform/opacity only.
 */

import { useEffect, useRef, useState, type CSSProperties } from "react";
import { motion } from "motion/react";

interface AmbientMeshGradientProps {
  className?: string;
  accentColor?: string;
  /** false when the Canvas preset is OFF — removes mesh/orbs/grain entirely */
  enabled?: boolean;
}

/**
 * Animated mesh gradient background with soft blurred orbs and subtle grain.
 * Provides atmospheric depth behind frosted glass surfaces without distracting
 * from primary content. Respects prefers-reduced-motion.
 */
export function AmbientMeshGradient({
  className = "",
  accentColor,
  enabled = true,
}: AmbientMeshGradientProps) {
  const [reduced, setReduced] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const mq = window.matchMedia("(prefers-reduced-motion: reduce)");
    const onChange = () => setReduced(mq.matches);
    setReduced(mq.matches);
    mq.addEventListener("change", onChange);
    return () => mq.removeEventListener("change", onChange);
  }, []);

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
      ref={containerRef}
      aria-hidden="true"
      className={`pointer-events-none fixed inset-0 z-0 overflow-hidden ${className}`}
      style={accentStyle}
    >
      {/* NOTE: no opaque base layer here — the page canvas color comes from
          <body>, and the AmbientBackdrop preset canvas (aurora/snow/dot-grid)
          must remain visible underneath this translucent mesh overlay. */}
      <div
        className="absolute inset-0 -z-10"
        style={{
          background: `radial-gradient(circle at 50% 50%, var(--bg-mesh-stop-1) 0%, transparent 60%), radial-gradient(circle at 20% 20%, var(--bg-mesh-stop-2) 0%, transparent 50%), radial-gradient(circle at 80% 80%, var(--bg-mesh-stop-3) 0%, transparent 50%), radial-gradient(circle at 30% 70%, var(--bg-mesh-stop-4) 0%, transparent 55%)`,
        }}
      />

      {/* Ambient floating orbs (transform-only animation) */}
      {!reduced && (
        <>
          <motion.div
            initial={false}
            animate={floatOrb(0, -10)}
            className="absolute -top-40 left-[-6%] h-[520px] w-[520px] rounded-full blur-[140px]"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, var(--mesh-accent, var(--accent)) 25%, transparent) 0%, transparent 60%)",
            }}
          />
          <motion.div
            initial={false}
            animate={floatOrb(1, 4)}
            className="absolute top-[50%] right-[-8%] h-[460px] w-[460px] rounded-full blur-[130px]"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, #06b6d4 20%, transparent) 0%, transparent 60%)",
              animationDelay: "-2.5s",
            }}
          />
          <motion.div
            initial={false}
            animate={floatOrb(2, 7)}
            className="absolute bottom-[20%] left-[10%] h-[400px] w-[400px] rounded-full blur-[110px]"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, #a855f7 18%, transparent) 0%, transparent 60%)",
              animationDelay: "-1.5s",
            }}
          />
          <motion.div
            initial={false}
            animate={floatOrb(3, 3)}
            className="absolute top-[15%] right-[20%] h-[340px] w-[340px] rounded-full blur-[100px]"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, #f472b6 15%, transparent) 0%, transparent 60%)",
              animationDelay: "-3.5s",
            }}
          />
        </>
      )}

      {/* Static orbs for reduced motion */}
      {reduced && (
        <>
          <div
            className="absolute -top-40 left-[-6%] h-[520px] w-[520px] rounded-full blur-[140px] opacity-40"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, var(--mesh-accent, var(--accent)) 20%, transparent) 0%, transparent 60%)",
            }}
          />
          <div
            className="absolute top-[50%] right-[-8%] h-[460px] w-[460px] rounded-full blur-[130px] opacity-35"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, #06b6d4 18%, transparent) 0%, transparent 60%)",
            }}
          />
          <div
            className="absolute bottom-[20%] left-[10%] h-[400px] w-[400px] rounded-full blur-[110px] opacity-30"
            style={{
              background:
                "radial-gradient(circle, color-mix(in srgb, #a855f7 15%, transparent) 0%, transparent 60%)",
            }}
          />
        </>
      )}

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

function floatOrb(id: number, delay: number) {
  const offsets = [
    { x: 0, y: 0 },
    { x: 18, y: -14 },
    { x: -12, y: 16 },
    { x: 10, y: -8 },
  ];
  const o = offsets[id % offsets.length];
  return {
    x: [0, o.x, 0, o.x * -0.6, 0],
    y: [0, o.y, 0, o.y * -0.6, 0],
    transition: {
      duration: 10 + id * 1.5,
      repeat: Infinity,
      ease: "linear" as const,
      delay,
    },
  };
}
