/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { Disc3 } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { extractDominantColor } from "../../utils/extractDominantColor";
import type { PlayerLook } from "./PlayerCustomizationTypes";
import { TrackCanvasVideo } from "./TrackCanvasVideo";

interface TrackArtworkProps {
  coverUrl?: string;
  canvasVideoUrl?: string;
  canvasEnabled?: boolean;
  isPlaying?: boolean;
  running?: boolean;
  alt: string;
  size?: "sm" | "lg" | "mobile-lg" | "xl";
  glowEnabled?: boolean;
  playerLook?: PlayerLook;
  trackKey?: string;
  slideDirection?: 1 | -1;
  onColorExtracted?: (color: string | null) => void;
}

/**
 * Renders real track artwork if available and extracts its dominant color via
 * hidden <canvas> sampling; supports OpenTune-inspired Now Playing layouts
 * (classic, vinyl, cassette, halo, polaroid, minimal) plus Track Canvas video.
 */
export function TrackArtwork({
  coverUrl,
  canvasVideoUrl,
  canvasEnabled = false,
  isPlaying = false,
  running = true,
  alt,
  size = "lg",
  glowEnabled = false,
  playerLook = "classic",
  trackKey,
  slideDirection = 1,
  onColorExtracted,
}: TrackArtworkProps) {
  const imgRef = useRef<HTMLImageElement | null>(null);
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const initialKeyRef = useRef(trackKey);
  const [animateSlide, setAnimateSlide] = useState(false);

  const effectiveLook: PlayerLook = size === "sm" ? "classic" : playerLook;
  const hasCover = Boolean(coverUrl) && failedUrl !== coverUrl;
  const showCanvasVideo =
    size !== "sm" &&
    canvasEnabled &&
    Boolean(canvasVideoUrl) &&
    effectiveLook !== "vinyl" &&
    effectiveLook !== "cassette";

  useEffect(() => {
    if (trackKey !== undefined && trackKey !== initialKeyRef.current) {
      setAnimateSlide(true);
    }
  }, [trackKey]);

  const runExtraction = useCallback(() => {
    if (!onColorExtracted) return;
    if (!hasCover) {
      onColorExtracted(null);
      return;
    }
    const img = imgRef.current;
    if (!img || !img.complete || img.naturalWidth === 0) return;
    const extracted = extractDominantColor(img);
    onColorExtracted(extracted);
  }, [hasCover, onColorExtracted]);

  useEffect(() => {
    if (!hasCover) {
      onColorExtracted?.(null);
      return;
    }
    runExtraction();
  }, [hasCover, onColorExtracted, runExtraction, coverUrl]);

  const wrapperSizeClass =
    size === "sm"
      ? "h-11 w-11"
      : size === "mobile-lg"
        ? "w-[82vw] max-w-[320px]"
        : size === "xl"
          ? "w-full max-w-[300px]"
          : "w-full max-w-[260px]";

  const frameShapeClass =
    size === "sm"
      ? "h-11 w-11 rounded-[var(--radius-sm)]"
      : effectiveLook === "vinyl" || effectiveLook === "halo"
        ? "aspect-square w-full rounded-full"
        : effectiveLook === "polaroid"
          ? "aspect-square w-full rounded-[6px]"
          : "aspect-square w-full rounded-[var(--radius-artwork)]";

  const showGlow =
    glowEnabled &&
    size !== "sm" &&
    effectiveLook !== "minimal" &&
    hasCover &&
    Boolean(coverUrl);

  const slideAnimClass =
    animateSlide && size !== "sm"
      ? slideDirection >= 0
        ? "yds-cover-enter-next"
        : "yds-cover-enter-prev"
      : "";

  const coverElement =
    hasCover && coverUrl ? (
      <img
        ref={imgRef}
        src={coverUrl}
        alt={alt}
        decoding="async"
        crossOrigin={/^https?:\/\//i.test(coverUrl) ? "anonymous" : undefined}
        onLoad={runExtraction}
        onError={() => {
          setFailedUrl(coverUrl);
          onColorExtracted?.(null);
        }}
        className="block h-full w-full object-cover select-none"
      />
    ) : (
      <div className="flex h-full w-full items-center justify-center bg-[var(--bg-surface-elevated)] text-[var(--text-muted)]">
        <Disc3
          className={size === "sm" ? "h-5 w-5" : "h-12 w-12 opacity-65"}
          aria-hidden="true"
        />
      </div>
    );

  // Cassette layout: deck shell with twin animated tape reels over dimmed cover
  if (effectiveLook === "cassette") {
    return (
      <div className={`relative shrink-0 ${wrapperSizeClass}`}>
        {showGlow && coverUrl && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute -inset-1 z-0 opacity-65"
          >
            <img
              src={coverUrl}
              alt=""
              className="h-full w-full scale-[1.01] rounded-[var(--radius-artwork)] object-cover select-none"
              style={{
                filter:
                  "blur(var(--player-glow-blur)) brightness(1.15) saturate(1.2)",
              }}
            />
          </div>
        )}

        <div className="accent-transition relative z-10 flex aspect-square w-full flex-col justify-between overflow-hidden rounded-[var(--radius-artwork)] border border-[var(--border-strong)] bg-[#141418] p-4 shadow-[0_18px_40px_rgba(0,0,0,0.5)]">
          {/* Hidden/dimmed album background */}
          <div className="pointer-events-none absolute inset-0 opacity-28">
            {coverElement}
          </div>
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-black/55 via-black/40 to-black/75" />

          {/* Top cassette label */}
          <div className="relative z-10 flex items-center justify-between rounded-md border border-white/15 bg-black/45 px-3 py-1.5 backdrop-blur-sm">
            <span className="font-mono text-[10px] font-semibold tracking-[0.2em] text-[var(--accent-luminous)] uppercase">
              SIDE A · HI-RES
            </span>
            <span className="font-mono text-[10px] text-white/60">C-90</span>
          </div>

          {/* Center tape window + twin spinning reels */}
          <div className="relative z-10 my-auto flex items-center justify-around rounded-xl border border-white/15 bg-black/65 px-4 py-5 shadow-inner backdrop-blur-sm">
            {[0, 1].map((reel) => (
              <div
                key={reel}
                className="ariya-reel-spin relative flex h-16 w-16 items-center justify-center rounded-full border-2 border-white/30 bg-[#1e1e24]"
                style={{
                  animationPlayState: isPlaying && running ? "running" : "paused",
                }}
              >
                <div className="h-10 w-10 rounded-full border border-dashed border-white/35" />
                <div className="absolute h-4 w-4 rounded-full border border-[var(--accent-border)] bg-[var(--bg-canvas)]" />
              </div>
            ))}
          </div>

          {/* Bottom cassette trapezoid bridge */}
          <div className="relative z-10 mx-auto flex h-7 w-4/5 items-center justify-center gap-6 rounded-t-lg border border-b-0 border-white/15 bg-black/55">
            <span className="h-2 w-2 rounded-full bg-white/35" />
            <span className="max-w-[140px] truncate font-mono text-[10px] tracking-wider text-white/75 uppercase">
              {alt}
            </span>
            <span className="h-2 w-2 rounded-full bg-white/35" />
          </div>
        </div>
      </div>
    );
  }

  // Polaroid layout: slightly tilted instant photo card with crisp bottom label
  if (effectiveLook === "polaroid") {
    return (
      <div className={`relative shrink-0 ${wrapperSizeClass}`}>
        <div className="relative z-10 -rotate-2 rounded-[10px] border border-white/20 bg-[#f4f1ea] p-3 pb-7 text-[#16141a] shadow-[0_20px_48px_rgba(0,0,0,0.55)] transition-transform duration-300 hover:rotate-0">
          <div className="aspect-square w-full overflow-hidden rounded-[4px] bg-black/10">
            <div
              key={trackKey ?? coverUrl ?? "fallback"}
              className={`relative h-full w-full ${slideAnimClass}`}
            >
              {coverElement}
            </div>
          </div>
          <p className="mt-3 truncate text-center font-mono text-[11px] font-semibold tracking-wider text-[#2d2934] uppercase">
            {alt}
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className={`relative shrink-0 ${wrapperSizeClass}`}>
      {/* Tighter PlayerCoverGlow / Halo ring */}
      {effectiveLook === "halo" ? (
        <div
          aria-hidden="true"
          className="ariya-halo-pulse pointer-events-none absolute -inset-3 z-0 rounded-full"
          style={{
            animationPlayState: isPlaying && running ? "running" : "paused",
            background:
              "radial-gradient(circle, var(--accent-glow) 0%, transparent 72%)",
            boxShadow: "0 0 42px 4px var(--accent-glow)",
          }}
        />
      ) : (
        size !== "sm" &&
        hasCover &&
        coverUrl && (
          <div
            aria-hidden="true"
            className="pointer-events-none absolute -inset-1 z-0 transition-opacity duration-500"
            style={{ opacity: showGlow ? 0.78 : 0 }}
          >
            <img
              src={coverUrl}
              alt=""
              className={`h-full w-full scale-[1.01] object-cover select-none ${
                effectiveLook === "vinyl"
                  ? "rounded-full"
                  : "rounded-[var(--radius-artwork)]"
              }`}
              style={{
                filter:
                  "blur(var(--player-glow-blur)) brightness(1.18) saturate(1.2)",
              }}
            />
          </div>
        )
      )}

      <div
        className={`accent-transition relative z-10 overflow-hidden ${
          effectiveLook === "minimal"
            ? "border-0"
            : effectiveLook === "halo"
              ? "border-2 border-[var(--accent)] shadow-[0_0_28px_-4px_var(--accent-glow)]"
              : "border border-[var(--border-strong)]"
        } bg-[var(--bg-surface)] ${frameShapeClass}`}
      >
        {effectiveLook === "vinyl" ? (
          <div
            className="ariya-vinyl-spin relative flex h-full w-full items-center justify-center rounded-full bg-[#0d0d10] p-[16%]"
            style={{
              animationPlayState: isPlaying && running ? "running" : "paused",
              backgroundImage:
                "repeating-radial-gradient(circle at center, rgba(255,255,255,0.05) 0px, rgba(255,255,255,0.05) 1px, transparent 2px, transparent 5px)",
            }}
          >
            <div className="relative h-full w-full overflow-hidden rounded-full border-2 border-white/20 shadow-lg">
              {coverElement}
            </div>
            <span
              aria-hidden="true"
              className="absolute h-5 w-5 rounded-full border border-white/30 bg-[var(--bg-canvas)] shadow-inner"
            />
          </div>
        ) : (
          <div
            key={trackKey ?? coverUrl ?? "fallback"}
            className={`relative h-full w-full ${slideAnimClass}`}
          >
            {coverElement}

            {showCanvasVideo && canvasVideoUrl && (
              <div className="pointer-events-none absolute inset-0">
                <TrackCanvasVideo
                  src={canvasVideoUrl}
                  posterUrl={coverUrl}
                  playing={isPlaying}
                  running={running}
                />
              </div>
            )}

            {/* Subtle specular reflection sweep across large artwork frames */}
            {size !== "sm" && (
              <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-0 bg-[linear-gradient(145deg,rgba(255,255,255,0.10),transparent_42%)]"
              />
            )}
          </div>
        )}
      </div>
    </div>
  );
}
