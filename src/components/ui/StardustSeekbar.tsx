/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type KeyboardEvent,
  type PointerEvent,
} from "react";
import { t } from "../../locales/i18n";

interface Particle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  size: number;
  alpha: number;
  phase: number;
}

interface StardustSeekbarProps {
  currentTimeSec: number;
  durationSec: number;
  isPlaying: boolean;
  crossfadeEnabled?: boolean;
  onSeek: (timeSec: number) => void;
  onScrubClick?: (pitch?: number) => void;
}

const PARTICLE_COUNT = 44;

function formatTime(sec: number): string {
  const safe = Math.max(0, Math.floor(sec));
  const mins = Math.floor(safe / 60);
  const rem = safe % 60;
  return `${String(mins).padStart(2, "0")}:${String(rem).padStart(2, "0")}`;
}

/**
 * Cover-accented Stardust Seekbar ported directly from the user's React StardustSlider:
 * - Single stable requestAnimationFrame loop so stardust particles stay continuously
 *   alive during pause, playback, AND pointerdown/drag scrubbing.
 * - Slim resting line (7px) that smoothly expands on grab (20px) with continuous
 *   floating-point seeking and cover-accented gradient tokens.
 */
export function StardustSeekbar({
  currentTimeSec,
  durationSec,
  isPlaying,
  crossfadeEnabled = true,
  onSeek,
  onScrubClick,
}: StardustSeekbarProps) {
  const trackRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [isDragging, setIsDragging] = useState(false);
  const [isHovered, setIsHovered] = useState(false);
  const [dragSec, setDragSec] = useState<number | null>(null);

  const safeDuration = Math.max(1, durationSec);
  const effectiveSec = dragSec !== null ? dragSec : currentTimeSec;
  const ratio = Math.max(0, Math.min(1, effectiveSec / safeDuration));

  // Keep refs in sync so the single rAF loop never restarts on ratio/drag/play changes
  const ratioRef = useRef(ratio);
  ratioRef.current = ratio;

  const draggingRef = useRef(isDragging);
  draggingRef.current = isDragging;

  const playingRef = useRef(isPlaying);
  playingRef.current = isPlaying;

  const particlesRef = useRef<Particle[]>([]);
  if (particlesRef.current.length === 0) {
    particlesRef.current = Array.from({ length: PARTICLE_COUNT }, () => ({
      x: Math.random() * 140,
      y: Math.random() * 24,
      vx: (Math.random() - 0.5) * 0.45,
      vy: (Math.random() - 0.5) * 0.32,
      size: Math.random() * 1.5 + 0.7,
      alpha: Math.random() * 0.75 + 0.25,
      phase: Math.random() * Math.PI * 2,
    }));
  }

  // Continuous stardust animation loop (never killed on pause or drag)
  useEffect(() => {
    const cvs = canvasRef.current;
    const track = trackRef.current;
    if (!cvs || !track) return;
    const ctx = cvs.getContext("2d");
    if (!ctx) return;

    const reducedMotion =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    let cssW = 240;
    let cssH = 24;

    const syncCanvas = () => {
      const rect = track.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      cssW = Math.max(80, rect.width);
      cssH = 24;
      cvs.width = Math.round(cssW * dpr);
      cvs.height = Math.round(cssH * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    syncCanvas();
    const ro = new ResizeObserver(syncCanvas);
    ro.observe(track);

    const readParticleColor = () =>
      getComputedStyle(document.documentElement)
        .getPropertyValue("--text-primary")
        .trim() || "white";

    let particleColor = readParticleColor();
    let hidden = document.hidden;

    const onVisibility = () => {
      hidden = document.hidden;
      if (!hidden) {
        particleColor = readParticleColor();
      }
    };
    document.addEventListener("visibilitychange", onVisibility);

    let animId = 0;

    const render = (now: number) => {
      if (!hidden) {
        ctx.clearRect(0, 0, cssW, cssH);
        const activeWidth = ratioRef.current * cssW;

        if (activeWidth > 2) {
          const isGrab = draggingRef.current;
          const speedMul = isGrab ? 1.35 : playingRef.current ? 1 : 0.72;
          const parts = particlesRef.current;
          ctx.fillStyle = particleColor;

          for (let i = 0; i < parts.length; i++) {
            const p = parts[i];
            if (!reducedMotion) {
              p.x += p.vx * speedMul;
              p.y += p.vy * speedMul;

              if (p.x < 0) p.x = activeWidth;
              if (p.x > activeWidth) p.x = Math.random() * activeWidth;
              if (p.y < 1) p.y = cssH - 1;
              if (p.y > cssH - 1) p.y = 1;
            } else if (p.x > activeWidth) {
              p.x = (p.x % activeWidth) || 0;
            }

            const twinkle = reducedMotion
              ? 0.8
              : 0.65 + 0.35 * Math.sin(now * 0.004 + p.phase);
            const radius = p.size * (isGrab ? 1.15 : 0.92);

            ctx.beginPath();
            ctx.arc(p.x, p.y, radius, 0, Math.PI * 2);
            ctx.globalAlpha =
              p.x <= activeWidth ? Math.min(1, p.alpha * twinkle) : 0;
            ctx.fill();
          }
          ctx.globalAlpha = 1;
        }
      }

      animId = window.requestAnimationFrame(render);
    };

    animId = window.requestAnimationFrame(render);

    return () => {
      window.cancelAnimationFrame(animId);
      document.removeEventListener("visibilitychange", onVisibility);
      ro.disconnect();
    };
  }, []);

  const computeTimeFromClientX = useCallback(
    (clientX: number): number => {
      const el = trackRef.current;
      if (!el) return currentTimeSec;
      const rect = el.getBoundingClientRect();
      const nextRatio = Math.max(
        0,
        Math.min(1, (clientX - rect.left) / Math.max(1, rect.width))
      );
      return nextRatio * safeDuration;
    },
    [currentTimeSec, safeDuration]
  );

  const handlePointerDown = (e: PointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    const nextSec = computeTimeFromClientX(e.clientX);
    ratioRef.current = Math.max(0, Math.min(1, nextSec / safeDuration));
    draggingRef.current = true;
    setIsDragging(true);
    setDragSec(nextSec);
    onScrubClick?.(1.15);
  };

  const handlePointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (!draggingRef.current) return;
    const nextSec = computeTimeFromClientX(e.clientX);
    ratioRef.current = Math.max(0, Math.min(1, nextSec / safeDuration));
    setDragSec(nextSec);
  };

  const finishScrub = (clientX: number) => {
    if (!draggingRef.current) return;
    const finalSec = computeTimeFromClientX(clientX);
    ratioRef.current = Math.max(0, Math.min(1, finalSec / safeDuration));
    draggingRef.current = false;
    setIsDragging(false);
    setDragSec(null);
    onSeek(finalSec);
  };

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === "ArrowRight") {
      e.preventDefault();
      onSeek(Math.min(safeDuration, currentTimeSec + 5));
    } else if (e.key === "ArrowLeft") {
      e.preventDefault();
      onSeek(Math.max(0, currentTimeSec - 5));
    }
  };

  const pct = ratio * 100;
  const trackHeightClass = isDragging
    ? "h-[20px]"
    : isHovered
      ? "h-[10px]"
      : "h-[7px]";

  const crossfadeWidthPct = crossfadeEnabled
    ? Math.max(6, Math.min(13, (2.2 / safeDuration) * 100))
    : 0;

  return (
    <div className="space-y-1.5 select-none">
      {/* Generous invisible touch/pointer hitbox around the slim expanding track */}
      <div
        ref={trackRef}
        role="slider"
        tabIndex={0}
        aria-label={t("seekbar_aria_label")}
        aria-valuemin={0}
        aria-valuemax={Math.round(safeDuration)}
        aria-valuenow={Math.round(effectiveSec)}
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={(e) => finishScrub(e.clientX)}
        onPointerCancel={(e) => finishScrub(e.clientX)}
        onPointerEnter={() => setIsHovered(true)}
        onPointerLeave={() => setIsHovered(false)}
        onKeyDown={handleKeyDown}
        className="group relative flex h-10 w-full cursor-pointer touch-none items-center focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)]"
      >
        <div
          className={`relative w-full overflow-hidden rounded-[var(--radius-full)] bg-[var(--seekbar-track)] transition-[height,box-shadow] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)] ${trackHeightClass}`}
          style={{
            boxShadow: isDragging
              ? "0 0 24px -4px var(--accent-glow)"
              : "none",
          }}
        >
          {/* Optional Dual-Deck Crossfade Zone at the right tail */}
          {crossfadeWidthPct > 0 && (
            <div
              aria-hidden="true"
              className="accent-transition pointer-events-none absolute inset-y-0 right-0 rounded-r-[var(--radius-full)] bg-[var(--seekbar-crossfade-zone)]"
              style={{ width: `${crossfadeWidthPct}%` }}
            />
          )}

          {/* Smooth Cover-Accented Filled Bar */}
          <div
            className="pointer-events-none absolute inset-y-0 left-0 rounded-[var(--radius-full)]"
            style={{
              width: `${pct}%`,
              background:
                "linear-gradient(90deg, var(--seekbar-fill-start) 0%, var(--seekbar-fill-mid) 68%, var(--seekbar-fill-end) 100%)",
              boxShadow: "0 0 14px -2px var(--accent-glow)",
            }}
          />

          {/* Continuous Drifting Stardust Particles Canvas clipped to track */}
          <canvas
            ref={canvasRef}
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 h-full w-full"
          />

          {/* Luminous Head Dot / Expanding Capsule Thumb */}
          <div
            aria-hidden="true"
            className="pointer-events-none absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-[var(--radius-full)] bg-[var(--text-primary)] transition-[width,height] duration-200 ease-[cubic-bezier(0.22,1,0.36,1)]"
            style={{
              left: `clamp(3px, ${pct}%, calc(100% - 3px))`,
              width: isDragging ? "5px" : "6px",
              height: isDragging ? "12px" : "6px",
              boxShadow: "0 0 10px 1px var(--seekbar-head-glow)",
            }}
          />
        </div>
      </div>

      {/* Tabular Timecodes */}
      <div className="flex items-center justify-between font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
        <span
          className={
            isDragging
              ? "accent-transition font-semibold text-[var(--text-primary)]"
              : ""
          }
        >
          {formatTime(effectiveSec)}
        </span>
        <span>{formatTime(safeDuration)}</span>
      </div>
    </div>
  );
}
