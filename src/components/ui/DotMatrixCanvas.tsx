/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";

interface DotMatrixCanvasProps {
  analyser: AnalyserNode | null;
  isPlaying: boolean;
  accentKey: string;
}

const COLUMNS = 28;
const ROWS = 9;

export function DotMatrixCanvas({
  analyser,
  isPlaying,
  accentKey,
}: DotMatrixCanvasProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [inView, setInView] = useState(true);

  // Stop FFT rAF loop whenever canvas leaves the viewport
  useEffect(() => {
    const el = containerRef.current;
    if (!el || typeof IntersectionObserver === "undefined") return;

    const observer = new IntersectionObserver(
      (entries) => {
        const entry = entries[0];
        if (entry) setInView(entry.isIntersecting);
      },
      { threshold: 0.05 }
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

    const readTokens = () => {
      const style = getComputedStyle(document.documentElement);
      return {
        accent: style.getPropertyValue("--accent").trim(),
        ledOff: style.getPropertyValue("--dot-led-off").trim(),
        peak: style.getPropertyValue("--text-primary").trim(),
      };
    };

    const syncCanvasSize = () => {
      const rect = container.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = Math.max(120, Math.floor(rect.width));
      const h = Math.max(72, Math.floor(rect.height));
      canvas.width = Math.floor(w * dpr);
      canvas.height = Math.floor(h * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      return { w, h };
    };

    let { w, h } = syncCanvasSize();
    const bins = analyser ? new Uint8Array(analyser.frequencyBinCount) : null;
    const peaks = new Float32Array(COLUMNS);
    const levels = new Float32Array(COLUMNS);

    const drawGrid = (live: boolean) => {
      const tokens = readTokens();
      ctx.clearRect(0, 0, w, h);

      const padX = 10;
      const padY = 10;
      const cellW = (w - padX * 2) / COLUMNS;
      const cellH = (h - padY * 2) / ROWS;
      const dotRadius = Math.max(1.6, Math.min(cellW, cellH) * 0.28);

      if (live && analyser && bins) {
        analyser.getByteFrequencyData(bins);
        const usableBins = Math.max(COLUMNS, Math.floor(bins.length * 0.72));
        for (let col = 0; col < COLUMNS; col++) {
          const start = Math.floor((col / COLUMNS) * usableBins);
          const end = Math.max(
            start + 1,
            Math.floor(((col + 1) / COLUMNS) * usableBins)
          );
          let sum = 0;
          for (let b = start; b < end; b++) {
            sum += bins[b];
          }
          const avg = sum / (end - start) / 255;
          // Gentle frequency weighting so highs stay responsive
          const shaped = Math.min(1, Math.pow(avg, 0.85) * (0.92 + col * 0.012));
          levels[col] = levels[col] * 0.62 + shaped * 0.38;
          peaks[col] = Math.max(levels[col], peaks[col] - 0.022);
        }
      } else {
        // Static resting profile when paused (no continuous animation loop)
        for (let col = 0; col < COLUMNS; col++) {
          const rest = 0.14 + Math.sin(col * 0.42) * 0.06 + (col % 3 === 0 ? 0.05 : 0);
          levels[col] = rest;
          peaks[col] = rest;
        }
      }

      for (let col = 0; col < COLUMNS; col++) {
        const litRows = Math.round(levels[col] * ROWS);
        const peakRow = Math.min(ROWS - 1, Math.floor(peaks[col] * ROWS));
        const cx = padX + col * cellW + cellW * 0.5;

        for (let row = 0; row < ROWS; row++) {
          const invertedRow = ROWS - 1 - row;
          const cy = padY + invertedRow * cellH + cellH * 0.5;

          const isLit = row < litRows;
          const isPeak = live && row === peakRow && litRows > 0;

          if (isPeak) {
            ctx.fillStyle = tokens.peak;
          } else if (isLit) {
            ctx.fillStyle = tokens.accent;
            ctx.globalAlpha = live ? 0.45 + (row / ROWS) * 0.55 : 0.28;
          } else {
            ctx.fillStyle = tokens.ledOff;
            ctx.globalAlpha = 1;
          }

          ctx.beginPath();
          ctx.arc(cx, cy, dotRadius, 0, Math.PI * 2);
          ctx.fill();
          ctx.globalAlpha = 1;
        }
      }
    };

    const handleResize = () => {
      const next = syncCanvasSize();
      w = next.w;
      h = next.h;
      if (!isPlaying || !inView) {
        drawGrid(false);
      }
    };

    window.addEventListener("resize", handleResize);

    // Pause or off-screen: draw once and do not schedule rAF
    if (!isPlaying || !inView || !analyser) {
      drawGrid(false);
      return () => {
        window.removeEventListener("resize", handleResize);
      };
    }

    let rafId = 0;
    const renderLoop = () => {
      drawGrid(true);
      rafId = window.requestAnimationFrame(renderLoop);
    };

    rafId = window.requestAnimationFrame(renderLoop);

    return () => {
      window.cancelAnimationFrame(rafId);
      window.removeEventListener("resize", handleResize);
    };
  }, [accentKey, analyser, inView, isPlaying]);

  return (
    <div
      ref={containerRef}
      className="h-24 w-full overflow-hidden rounded-[var(--radius-sm)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]"
    >
      <canvas
        ref={canvasRef}
        aria-hidden="true"
        className="block h-full w-full"
      />
    </div>
  );
}
