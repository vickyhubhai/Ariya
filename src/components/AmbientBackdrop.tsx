/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef } from "react";

export type AmbientPreset =
  | "pixel-snow"
  | "aurora-snow"
  | "aurora-field"
  | "dot-grid"
  | "video-canvas"
  | "off";

export const AMBIENT_PRESETS: readonly AmbientPreset[] = [
  "aurora-snow",
  "pixel-snow",
  "aurora-field",
  "dot-grid",
  "video-canvas",
  "off",
] as const;

const AMBIENT_VIDEO_SRC = "assets/canvas/ambient-video.mp4";

interface AmbientBackdropProps {
  preset: AmbientPreset;
  accentRevision: string;
}

interface SnowFlake {
  x: number;
  y: number;
  size: number;
  speedY: number;
  driftX: number;
  phase: number;
  alpha: number;
  tinted: boolean;
}

interface Rgb {
  r: number;
  g: number;
  b: number;
}

function readCssRgb(varName: string, fallback: Rgb): Rgb {
  if (typeof document === "undefined") return fallback;
  const raw = getComputedStyle(document.documentElement)
    .getPropertyValue(varName)
    .trim();
  if (!raw) return fallback;
  const probe = document.createElement("canvas");
  probe.width = 1;
  probe.height = 1;
  const ctx = probe.getContext("2d");
  if (!ctx) return fallback;
  ctx.fillStyle = raw;
  ctx.fillRect(0, 0, 1, 1);
  const [r, g, b] = ctx.getImageData(0, 0, 1, 1).data;
  return { r, g, b };
}

function rgba(c: Rgb, a: number): string {
  return `rgba(${c.r}, ${c.g}, ${c.b}, ${Math.max(0, Math.min(1, a)).toFixed(3)})`;
}

export function AmbientBackdrop({
  preset,
  accentRevision,
}: AmbientBackdropProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const videoRef = useRef<HTMLVideoElement | null>(null);

  useEffect(() => {
    if (preset !== "video-canvas") return;
    const video = videoRef.current;
    if (!video) return;

    video.defaultMuted = true;
    video.muted = true;
    video.playsInline = true;

    const tryPlay = () => {
      if (document.visibilityState === "hidden") {
        video.pause();
        return;
      }
      if (video.paused) {
        void video.play().catch(() => {
          // Retry on first user interaction if browser deferred autoplay
        });
      }
    };

    tryPlay();
    document.addEventListener("visibilitychange", tryPlay);
    window.addEventListener("pointerdown", tryPlay, { passive: true, once: true });
    return () => {
      document.removeEventListener("visibilitychange", tryPlay);
      window.removeEventListener("pointerdown", tryPlay);
      video.pause();
    };
  }, [preset]);

  useEffect(() => {
    if (preset === "off" || preset === "video-canvas") return;
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const prefersReduced =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    let width = window.innerWidth;
    let height = window.innerHeight;

    const syncSize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 1.5);
      width = window.innerWidth;
      height = window.innerHeight;
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      canvas.style.width = `${width}px`;
      canvas.style.height = `${height}px`;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    syncSize();

    let accentRgb = readCssRgb("--accent", { r: 225, g: 29, b: 56 });
    let inkRgb = readCssRgb("--text-primary", { r: 244, g: 244, b: 245 });

    // Re-read computed tokens slightly after accent transitions settle
    const colorRefreshTimer = window.setTimeout(() => {
      accentRgb = readCssRgb("--accent", accentRgb);
      inkRgb = readCssRgb("--text-primary", inkRgb);
    }, 60);

    const flakeCount = Math.min(90, Math.max(40, Math.floor((width * height) / 22000)));
    const flakes: SnowFlake[] = Array.from({ length: flakeCount }, (_, idx) => ({
      x: Math.random() * width,
      y: Math.random() * height,
      size: idx % 5 === 0 ? 3 : 2,
      speedY: 12 + Math.random() * 24,
      driftX: 6 + Math.random() * 14,
      phase: Math.random() * Math.PI * 2,
      alpha: 0.14 + Math.random() * 0.34,
      tinted: idx % 4 === 0,
    }));

    const drawAurora = (timeSec: number) => {
      const blobs = [
        {
          cx: width * (0.22 + Math.sin(timeSec * 0.24) * 0.12),
          cy: height * (0.24 + Math.cos(timeSec * 0.19) * 0.1),
          r: Math.max(width, height) * 0.48,
          a: 0.14,
        },
        {
          cx: width * (0.78 + Math.cos(timeSec * 0.21) * 0.1),
          cy: height * (0.58 + Math.sin(timeSec * 0.17) * 0.12),
          r: Math.max(width, height) * 0.44,
          a: 0.1,
        },
        {
          cx: width * (0.48 + Math.sin(timeSec * 0.15 + 1.4) * 0.14),
          cy: height * (0.86 + Math.cos(timeSec * 0.16) * 0.08),
          r: Math.max(width, height) * 0.36,
          a: 0.08,
        },
      ];

      for (const b of blobs) {
        const grad = ctx.createRadialGradient(b.cx, b.cy, 0, b.cx, b.cy, b.r);
        grad.addColorStop(0, rgba(accentRgb, b.a));
        grad.addColorStop(0.45, rgba(accentRgb, b.a * 0.38));
        grad.addColorStop(1, rgba(accentRgb, 0));
        ctx.fillStyle = grad;
        ctx.fillRect(0, 0, width, height);
      }
    };

    const drawPixelSnow = (dt: number, timeSec: number) => {
      for (const f of flakes) {
        f.y += f.speedY * dt;
        f.x += Math.sin(timeSec * 0.65 + f.phase) * f.driftX * dt;

        if (f.y > height + 8) {
          f.y = -8;
          f.x = Math.random() * width;
        }
        if (f.x < -8) f.x = width + 8;
        if (f.x > width + 8) f.x = -8;

        ctx.fillStyle = rgba(f.tinted ? accentRgb : inkRgb, f.alpha);
        ctx.fillRect(Math.round(f.x), Math.round(f.y), f.size, f.size);
      }
    };

    const drawDotGrid = (timeSec: number) => {
      const spacing = 28;
      const cols = Math.ceil(width / spacing);
      const rows = Math.ceil(height / spacing);
      for (let r = 0; r < rows; r++) {
        for (let c = 0; c < cols; c++) {
          const x = c * spacing + 14;
          const y = r * spacing + 14;
          const wave = Math.sin(c * 0.22 + r * 0.18 - timeSec * 1.15);
          const highlight = Math.max(0, (wave - 0.55) / 0.45);
          if (highlight > 0.05) {
            ctx.fillStyle = rgba(accentRgb, 0.08 + highlight * 0.24);
          } else {
            ctx.fillStyle = rgba(inkRgb, 0.045);
          }
          ctx.fillRect(x, y, 2, 2);
        }
      }
    };

    const renderFrame = (dt: number, timeSec: number) => {
      ctx.clearRect(0, 0, width, height);
      if (preset === "aurora-field") {
        drawAurora(timeSec);
      } else if (preset === "pixel-snow") {
        drawPixelSnow(dt, timeSec);
      } else if (preset === "aurora-snow") {
        drawAurora(timeSec);
        drawPixelSnow(dt, timeSec);
      } else if (preset === "dot-grid") {
        drawDotGrid(timeSec);
      }
    };

    // Single static render when user prefers reduced motion
    if (prefersReduced) {
      renderFrame(0, 1.2);
      return () => window.clearTimeout(colorRefreshTimer);
    }

    let rafId = 0;
    let running = false;
    let lastNow = performance.now();

    const loop = (now: number) => {
      if (!running) return;
      const dt = Math.min(0.05, Math.max(0.001, (now - lastNow) / 1000));
      lastNow = now;
      renderFrame(dt, now / 1000);
      rafId = window.requestAnimationFrame(loop);
    };

    const startLoop = () => {
      if (running || document.visibilityState === "hidden") return;
      running = true;
      lastNow = performance.now();
      rafId = window.requestAnimationFrame(loop);
    };

    const stopLoop = () => {
      running = false;
      window.cancelAnimationFrame(rafId);
    };

    const handleVisibilityChange = () => {
      if (document.visibilityState === "hidden") {
        stopLoop();
      } else {
        startLoop();
      }
    };

    const handleResize = () => {
      syncSize();
    };

    window.addEventListener("resize", handleResize);
    document.addEventListener("visibilitychange", handleVisibilityChange);

    // Defer ambient canvas loop start until browser is idle after first paint
    let cancelled = false;
    const scheduleStart = () => {
      if (!cancelled) startLoop();
    };
    const idleApi = window as Window & {
      requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number;
      cancelIdleCallback?: (id: number) => void;
    };
    const idleId =
      typeof idleApi.requestIdleCallback === "function"
        ? idleApi.requestIdleCallback(scheduleStart, { timeout: 600 })
        : null;
    const fallbackTimer =
      idleId === null ? window.setTimeout(scheduleStart, 180) : null;

    return () => {
      cancelled = true;
      if (idleId !== null && typeof idleApi.cancelIdleCallback === "function") {
        idleApi.cancelIdleCallback(idleId);
      }
      if (fallbackTimer !== null) {
        window.clearTimeout(fallbackTimer);
      }
      stopLoop();
      window.clearTimeout(colorRefreshTimer);
      window.removeEventListener("resize", handleResize);
      document.removeEventListener("visibilitychange", handleVisibilityChange);
    };
  }, [accentRevision, preset]);

  if (preset === "off") return null;

  if (preset === "video-canvas") {
    return (
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 z-0 overflow-hidden bg-[var(--bg-canvas)]"
      >
        <video
          ref={videoRef}
          src={AMBIENT_VIDEO_SRC}
          autoPlay
          loop
          muted
          playsInline
          preload="none"
          onLoadedData={() => {
            const v = videoRef.current;
            if (v && v.paused && document.visibilityState !== "hidden") {
              v.muted = true;
              void v.play().catch(() => {});
            }
          }}
          onCanPlay={() => {
            const v = videoRef.current;
            if (v && v.paused && document.visibilityState !== "hidden") {
              v.muted = true;
              void v.play().catch(() => {});
            }
          }}
          className="h-full w-full scale-[1.02] object-cover opacity-70 saturate-115"
        />
        <div
          className="absolute inset-0"
          style={{
            background:
              "radial-gradient(circle at 50% 35%, rgba(12, 8, 12, 0.12) 0%, rgba(12, 8, 12, 0.72) 92%)",
          }}
        />
      </div>
    );
  }

  return (
    <canvas
      ref={canvasRef}
      aria-hidden="true"
      className="pointer-events-none fixed inset-0 z-0 block h-full w-full"
    />
  );
}
