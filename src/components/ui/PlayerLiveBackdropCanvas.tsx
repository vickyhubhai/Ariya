/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";
import {
  lerpRgb,
  type AmbientToneSet,
  type RgbTuple,
} from "../../utils/extractAmbientTones";

interface PlayerLiveBackdropCanvasProps {
  tones: AmbientToneSet;
  running: boolean;
}

const LOOP_SECONDS = 52;
const DOWNSCALE = 4;
const FRAME_INTERVAL_MS = 1000 / 30;
const TONE_FADE_MS = 1200;
const TAU = Math.PI * 2;
const OMEGA = TAU / 26;

function fastOutSlowIn(t: number): number {
  const c = Math.max(0, Math.min(1, t));
  return c * c * (3 - 2 * c);
}

interface ShownTones {
  seamLeft: RgbTuple;
  seamRight: RgbTuple;
  deep: RgbTuple;
  accent: RgbTuple;
}

/**
 * 2D Canvas port of Ariya's AmbientBackdrop.kt + AmbientShaderSource.
 * Renders at 1/4 resolution (Downscale = 4) capped at 30 FPS with 1200ms
 * smooth tone crossfading and automatic pause when offscreen or hidden.
 */
export function PlayerLiveBackdropCanvas({
  tones,
  running,
}: PlayerLiveBackdropCanvasProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [inView, setInView] = useState(true);

  const shownRef = useRef<ShownTones>({
    seamLeft: tones.seamLeft,
    seamRight: tones.seamRight,
    deep: tones.deep,
    accent: tones.accent,
  });
  const fromRef = useRef<ShownTones>(shownRef.current);
  const targetRef = useRef<ShownTones>(shownRef.current);
  const fadeStartRef = useRef<number>(0);

  // Trigger smooth 1200ms tone transition whenever active cover tones change
  useEffect(() => {
    fromRef.current = { ...shownRef.current };
    targetRef.current = {
      seamLeft: tones.seamLeft,
      seamRight: tones.seamRight,
      deep: tones.deep,
      accent: tones.accent,
    };
    fadeStartRef.current = performance.now();
  }, [tones]);

  useEffect(() => {
    const el = containerRef.current;
    if (!el || typeof IntersectionObserver === "undefined") return;

    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];
        if (entry) setInView(entry.isIntersecting);
      },
      { threshold: 0.02 }
    );

    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    const canvas = canvasRef.current;
    const container = containerRef.current;
    if (!canvas || !container) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const reducedMotion =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    let bufW = 96;
    let bufH = 64;
    let imageData = ctx.createImageData(bufW, bufH);

    const syncSize = () => {
      const rect = container.getBoundingClientRect();
      bufW = Math.max(36, Math.min(180, Math.ceil(rect.width / DOWNSCALE)));
      bufH = Math.max(36, Math.min(180, Math.ceil(rect.height / DOWNSCALE)));
      canvas.width = bufW;
      canvas.height = bufH;
      imageData = ctx.createImageData(bufW, bufH);
    };

    syncSize();
    const ro = new ResizeObserver(syncSize);
    ro.observe(container);

    const startTime = performance.now();
    let lastDraw = 0;
    let rafId = 0;

    const renderFrame = (now: number) => {
      const elapsedSec = ((now - startTime) / 1000) % LOOP_SECONDS;
      const fadeProgress = fastOutSlowIn(
        (now - fadeStartRef.current) / TONE_FADE_MS
      );

      const cur: ShownTones = {
        seamLeft: lerpRgb(
          fromRef.current.seamLeft,
          targetRef.current.seamLeft,
          fadeProgress
        ),
        seamRight: lerpRgb(
          fromRef.current.seamRight,
          targetRef.current.seamRight,
          fadeProgress
        ),
        deep: lerpRgb(fromRef.current.deep, targetRef.current.deep, fadeProgress),
        accent: lerpRgb(
          fromRef.current.accent,
          targetRef.current.accent,
          fadeProgress
        ),
      };
      shownRef.current = cur;

      const data = imageData.data;
      const aspect = bufH / Math.max(bufW, 1);
      const t = reducedMotion ? 4.2 : elapsedSec;

      const pLeftX = 0.25 + 0.25 * Math.sin(t * OMEGA + 0.4);
      const pLeftY = (0.75 + 0.18 * Math.cos(t * OMEGA * 2.0)) * aspect;
      const waveBase = 0.5 + 0.24 * Math.sin(t * OMEGA + 1.3);
      const wavePhase = t * OMEGA * 2.0;
      const pLightX = 0.48 + 0.36 * Math.sin(t * OMEGA * 2.0 + 2.6);
      const pLightY = (0.5 + 0.34 * Math.cos(t * OMEGA + 0.9)) * aspect;

      const dR = cur.deep.r;
      const dG = cur.deep.g;
      const dB = cur.deep.b;
      const lR = cur.seamLeft.r;
      const lG = cur.seamLeft.g;
      const lB = cur.seamLeft.b;
      const rR = cur.seamRight.r;
      const rG = cur.seamRight.g;
      const rB = cur.seamRight.b;
      const aR = cur.accent.r;
      const aG = cur.accent.g;
      const aB = cur.accent.b;

      let ptr = 0;
      for (let y = 0; y < bufH; y++) {
        const uvY = (y + 0.5) / bufH;
        const py = uvY * aspect;
        const dyL = py - pLeftY;
        const dyL2 = dyL * dyL;
        const dyA = py - pLightY;
        const dyA2 = dyA * dyA;
        const cy = uvY - 0.5;
        const cy2 = cy * cy;

        // smoothstep(0.65, 1.0, uvY)
        const sy = Math.max(0, Math.min(1, (uvY - 0.65) / 0.35));
        const bottomFade = 1 - 0.16 * (sy * sy * (3 - 2 * sy));

        for (let x = 0; x < bufW; x++) {
          const uvX = (x + 0.5) / bufW;

          // Pool 1: seamLeft
          const dxL = uvX - pLeftX;
          const mLeft = Math.exp(-(dxL * dxL + dyL2) * 1.6) * 0.85;
          let r = dR + (lR - dR) * mLeft;
          let g = dG + (lG - dG) * mLeft;
          let b = dB + (lB - dB) * mLeft;

          // Ribbon: seamRight
          const waveY = waveBase + 0.14 * Math.sin(uvX * 4.0 + wavePhase);
          const distR = uvY - waveY;
          const mRight = Math.exp(-(distR * distR) * 24.0) * 0.88;
          r += (rR - r) * mRight;
          g += (rG - g) * mRight;
          b += (rB - b) * mRight;

          // Pool 2: accent highlight
          const dxA = uvX - pLightX;
          const mAccent = Math.exp(-(dxA * dxA + dyA2) * 2.0) * 0.8;
          r += (aR - r) * mAccent;
          g += (aG - g) * mAccent;
          b += (aB - b) * mAccent;

          // Vignette & bottom darkening
          const cx = uvX - 0.5;
          const vig = (1 - (cx * cx + cy2) * 0.22) * bottomFade;
          r *= vig;
          g *= vig;
          b *= vig;

          // Subtle micro-dither to eliminate banding
          const grain = (((x * 12.9898 + y * 78.233) % 1) - 0.5) * 1.2;

          data[ptr++] = Math.max(0, Math.min(255, r + grain));
          data[ptr++] = Math.max(0, Math.min(255, g + grain));
          data[ptr++] = Math.max(0, Math.min(255, b + grain));
          data[ptr++] = 255;
        }
      }

      ctx.putImageData(imageData, 0, 0);
    };

    if (!running || !inView || reducedMotion) {
      renderFrame(performance.now());
      return () => ro.disconnect();
    }

    let hidden = document.hidden;
    const onVisibility = () => {
      hidden = document.hidden;
    };
    document.addEventListener("visibilitychange", onVisibility);

    const loop = (now: number) => {
      if (!hidden && now - lastDraw >= FRAME_INTERVAL_MS) {
        lastDraw = now;
        renderFrame(now);
      }
      rafId = window.requestAnimationFrame(loop);
    };

    renderFrame(performance.now());
    rafId = window.requestAnimationFrame(loop);

    return () => {
      window.cancelAnimationFrame(rafId);
      document.removeEventListener("visibilitychange", onVisibility);
      ro.disconnect();
    };
  }, [inView, running]);

  return (
    <div
      ref={containerRef}
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 overflow-hidden"
    >
      <canvas
        ref={canvasRef}
        className="block h-full w-full"
        style={{ imageRendering: "auto" }}
      />
    </div>
  );
}
