/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";
import { AriyaLogoMark } from "../components/ui/AriyaLogoMark";
import { t } from "../locales/i18n";
import { SplashConfig, type SplashShape } from "./splashConfig";
import { SplashEngine } from "./splashPhysics";
import { SplashRenderer } from "./splashRenderer";

interface ConstellationIntroProps {
  active: boolean;
  shape: SplashShape;
  onComplete: () => void;
  /**
   * True when the user explicitly pressed Replay / WAVE / LIGHTNING.
   * The automatic page-load intro still respects prefers-reduced-motion,
   * but an explicit user request always plays the animation.
   */
  forcePlay?: boolean;
}

export function ConstellationIntro({
  active,
  shape,
  onComplete,
  forcePlay = false,
}: ConstellationIntroProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [overlayOpacity, setOverlayOpacity] = useState(1);

  useEffect(() => {
    if (!active) return;

    const prefersReduced =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (prefersReduced && !forcePlay) {
      onComplete();
      return;
    }

    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    setOverlayOpacity(1);

    const engine = new SplashEngine();
    const renderer = new SplashRenderer();

    const syncSize = (initialize: boolean) => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = window.innerWidth;
      const h = window.innerHeight;
      canvas.width = Math.floor(w * dpr);
      canvas.height = Math.floor(h * dpr);
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      if (initialize) {
        engine.init(w, h, shape);
      } else {
        engine.resize(w, h);
      }
    };

    syncSize(true);

    const handleResize = () => syncSize(false);
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        onComplete();
      }
    };

    window.addEventListener("resize", handleResize);
    window.addEventListener("keydown", handleKeyDown);

    let rafId = 0;
    let lastTime = performance.now();
    let finished = false;

    const frame = (now: number) => {
      const dt = Math.min(0.05, Math.max(0.001, (now - lastTime) / 1000));
      lastTime = now;

      engine.update(dt, now);
      renderer.render(ctx, engine);

      if (engine.currentPhase === "burst") {
        const progress = Math.min(
          1,
          engine.phaseElapsedMs / SplashConfig.Timings.BURST_FULL_MS
        );
        setOverlayOpacity(Math.max(0, 1 - progress * 1.15));
      }

      if (engine.currentPhase === "idle" && !finished) {
        finished = true;
        onComplete();
        return;
      }

      rafId = window.requestAnimationFrame(frame);
    };

    rafId = window.requestAnimationFrame(frame);

    return () => {
      window.cancelAnimationFrame(rafId);
      window.removeEventListener("resize", handleResize);
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [active, shape, onComplete, forcePlay]);

  if (!active) return null;

  return (
    <div
      role="dialog"
      aria-label={t("brand_name")}
      onClick={onComplete}
      style={{ opacity: overlayOpacity }}
      className="fixed inset-0 z-50 flex cursor-pointer items-center justify-center bg-[var(--bg-canvas)] transition-opacity duration-150"
    >
      <canvas ref={canvasRef} className="block h-full w-full" />

      {/* Retro atmosphere: accent core glow, vignette, and faint scanlines */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            "radial-gradient(circle at 50% 46%, var(--accent-soft) 0%, transparent 46%), radial-gradient(circle at 50% 50%, transparent 55%, rgba(0,0,0,0.55) 100%)",
        }}
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 opacity-60"
        style={{
          backgroundImage:
            "repeating-linear-gradient(0deg, rgba(255,255,255,0.025) 0px, rgba(255,255,255,0.025) 1px, transparent 1px, transparent 3px)",
        }}
      />

      {/* Ariya "A" logo reveal, synced with the particle gather/ignite phases;
          the whole overlay fades out during the burst phase */}
      <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center gap-5">
        <span className="ariya-intro-logo block">
          <AriyaLogoMark className="h-24 w-24 sm:h-28 sm:w-28" />
        </span>
        <span className="ariya-intro-wordmark font-display text-xl font-bold tracking-[0.35em] text-[var(--text-primary)] uppercase">
          {t("brand_name")}
        </span>
      </div>

      <div className="pointer-events-none absolute bottom-8 left-1/2 -translate-x-1/2 font-mono text-xs tracking-widest text-[var(--text-muted)] uppercase">
        {t("intro_skip_hint")}
      </div>
    </div>
  );
}
