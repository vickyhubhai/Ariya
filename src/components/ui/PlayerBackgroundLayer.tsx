/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";
import {
  lerpRgb,
  rgbTupleToCss,
  type AmbientToneSet,
  type RgbTuple,
} from "../../utils/extractAmbientTones";
import type { PlayerCustomizationState } from "./PlayerCustomizationTypes";
import { PlayerLiveBackdropCanvas } from "./PlayerLiveBackdropCanvas";
import { TrackCanvasVideo } from "./TrackCanvasVideo";

interface PlayerBackgroundLayerProps {
  customization: PlayerCustomizationState;
  tones: AmbientToneSet;
  coverUrl?: string;
  canvasVideoUrl?: string;
  trackKey?: string;
  slideDirection?: 1 | -1;
  isLyricsOverlay?: boolean;
  immersivePlacement?: "top" | "left";
  immersiveBottomScrim?: boolean;
  isPlaying?: boolean;
  running?: boolean;
}

const CHARCOAL_BASE: RgbTuple = { r: 8, g: 8, b: 8 };
const MID_BASE: RgbTuple = { r: 16, g: 16, b: 16 };
const DEEP_BASE: RgbTuple = { r: 6, g: 6, b: 6 };
const LAYER_FADE_MS = 500;

/**
 * Keeps a background layer mounted only while active or fading out (500ms),
 * then unmounts it completely so hidden canvas/blur layers consume zero CPU/GPU.
 */
function useLayerPresence(active: boolean, fadeMs = LAYER_FADE_MS) {
  const [mounted, setMounted] = useState(active);
  const [visible, setVisible] = useState(active);

  useEffect(() => {
    if (active) {
      setMounted(true);
      let raf2 = 0;
      const raf1 = window.requestAnimationFrame(() => {
        raf2 = window.requestAnimationFrame(() => {
          setVisible(true);
        });
      });
      return () => {
        window.cancelAnimationFrame(raf1);
        window.cancelAnimationFrame(raf2);
      };
    }

    setVisible(false);
    const timer = window.setTimeout(() => {
      setMounted(false);
    }, fadeMs + 40);
    return () => window.clearTimeout(timer);
  }, [active, fadeMs]);

  return { mounted, visible };
}

function buildGradientCss(tones: AmbientToneSet, glowEnabled: boolean): string {
  const bg = tones.gradientColor;
  const charcoalTone = lerpRgb(CHARCOAL_BASE, bg, 0.05);
  const midTone = lerpRgb(bg, MID_BASE, 0.5);
  const deepTone = lerpRgb(bg, DEEP_BASE, 0.9);

  if (glowEnabled) {
    return `linear-gradient(180deg, ${rgbTupleToCss(charcoalTone)} 0%, ${rgbTupleToCss(charcoalTone)} 35%, ${rgbTupleToCss(bg, 0.72)} 70%, ${rgbTupleToCss(charcoalTone)} 100%)`;
  }
  return `linear-gradient(180deg, ${rgbTupleToCss(bg)} 0%, ${rgbTupleToCss(bg)} 35%, ${rgbTupleToCss(midTone)} 70%, ${rgbTupleToCss(deepTone)} 100%)`;
}

/**
 * Independent, resource-aware background layer switcher:
 * - Only the active backdrop layer (Gradient | Live Canvas | Blur) + optional Immersive
 *   overlay stay mounted; inactive layers fade out cleanly over 500ms and unmount
 *   completely so hidden blur/canvas layers consume zero GPU/CPU.
 * - Regular Gradient crossfades smoothly between tracks whenever tones change.
 */
export function PlayerBackgroundLayer({
  customization,
  tones,
  coverUrl,
  canvasVideoUrl,
  trackKey,
  slideDirection = 1,
  isLyricsOverlay = false,
  immersivePlacement = "top",
  immersiveBottomScrim = false,
  isPlaying = false,
  running = true,
}: PlayerBackgroundLayerProps) {
  const {
    isBlurBackgroundEnabled,
    isLiveBackgroundEnabled,
    isCanvasEnabled,
    isImmersiveEnabled,
    isAlbumCoverGlowEnabled,
  } = customization;

  const initialKeyRef = useRef(trackKey);
  const [animateSlide, setAnimateSlide] = useState(false);

  useEffect(() => {
    if (trackKey !== undefined && trackKey !== initialKeyRef.current) {
      setAnimateSlide(true);
    }
  }, [trackKey]);

  const slideAnimClass = animateSlide
    ? slideDirection >= 0
      ? "yds-cover-enter-next"
      : "yds-cover-enter-prev"
    : "";

  // Independent mutually-exclusive base mode + optional Immersive layer
  const activeBaseMode: "blur" | "live" | "gradient" = isBlurBackgroundEnabled
    ? "blur"
    : isLiveBackgroundEnabled
      ? "live"
      : "gradient";

  const gradientLayer = useLayerPresence(
    !isLyricsOverlay && activeBaseMode === "gradient"
  );
  const liveLayer = useLayerPresence(
    !isLyricsOverlay && activeBaseMode === "live"
  );
  const blurLayer = useLayerPresence(
    isLyricsOverlay ? isBlurBackgroundEnabled : activeBaseMode === "blur"
  );
  const showImmersiveCanvas = isCanvasEnabled && Boolean(canvasVideoUrl);
  const showImmersiveCover =
    !isLyricsOverlay &&
    isImmersiveEnabled &&
    Boolean(coverUrl || showImmersiveCanvas);
  const immersiveLayer = useLayerPresence(showImmersiveCover);

  // Smooth crossfade for regular CSS gradient whenever track tones or glow toggle change
  const targetGradient = buildGradientCss(tones, isAlbumCoverGlowEnabled);
  const [gradientStack, setGradientStack] = useState<{
    prev: string;
    curr: string;
    rev: number;
    fadingIn: boolean;
  }>(() => ({
    prev: targetGradient,
    curr: targetGradient,
    rev: 0,
    fadingIn: true,
  }));

  useEffect(() => {
    setGradientStack((prevState) => {
      if (prevState.curr === targetGradient) return prevState;
      return {
        prev: prevState.curr,
        curr: targetGradient,
        rev: prevState.rev + 1,
        fadingIn: false,
      };
    });
  }, [targetGradient]);

  useEffect(() => {
    if (gradientStack.fadingIn) return;
    let raf2 = 0;
    const raf1 = window.requestAnimationFrame(() => {
      raf2 = window.requestAnimationFrame(() => {
        setGradientStack((prevState) => ({ ...prevState, fadingIn: true }));
      });
    });
    return () => {
      window.cancelAnimationFrame(raf1);
      window.cancelAnimationFrame(raf2);
    };
  }, [gradientStack.rev, gradientStack.fadingIn]);

  // Dedicated LyricsBackgroundLayers mode (mobile full-screen Lyrics tab)
  if (isLyricsOverlay) {
    return (
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 overflow-hidden bg-[var(--player-base)]"
      >
        <div
          className="absolute inset-0 transition-opacity duration-500"
          style={{
            background: `linear-gradient(180deg, ${rgbTupleToCss(tones.darkMuted)} 0%, var(--player-lyrics-bottom) 100%)`,
          }}
        />
        {blurLayer.mounted && (
          <div
            className="absolute inset-0 transition-opacity duration-500"
            style={{ opacity: blurLayer.visible ? 1 : 0 }}
          >
            {coverUrl && (
              <img
                src={coverUrl}
                alt=""
                className="h-full w-full scale-110 object-cover"
                style={{ filter: "blur(var(--player-blur-radius))" }}
              />
            )}
            <div className="absolute inset-0 bg-[var(--player-lyrics-blur-tint)]" />
          </div>
        )}
      </div>
    );
  }

  return (
    <div
      aria-hidden="true"
      className="pointer-events-none absolute inset-0 overflow-hidden bg-[var(--player-base)]"
    >
      {/* Independent Layer 1A: Adaptive 4-stop Gradient (crossfades smoothly on track/color change, unmounts when hidden) */}
      {gradientLayer.mounted && (
        <div
          className="absolute inset-0 transition-opacity duration-500"
          style={{ opacity: gradientLayer.visible ? 1 : 0 }}
        >
          <div
            className="absolute inset-0"
            style={{ background: gradientStack.prev }}
          />
          <div
            key={gradientStack.rev}
            className="absolute inset-0 transition-opacity duration-500 ease-out"
            style={{
              background: gradientStack.curr,
              opacity: gradientStack.fadingIn ? 1 : 0,
            }}
          />
        </div>
      )}

      {/* Independent Layer 1B: Live 4-tone Ambient Canvas (mounts only when Live Background is active, unmounts completely when off) */}
      {liveLayer.mounted && (
        <div
          className="absolute inset-0 transition-opacity duration-500"
          style={{ opacity: liveLayer.visible ? 1 : 0 }}
        >
          <PlayerLiveBackdropCanvas
            tones={tones}
            running={running && liveLayer.visible}
          />
          {/* Inverted dark top scrim when Ambient Glow is active over Live Background */}
          <div
            className="absolute inset-0 transition-opacity duration-500"
            style={{
              opacity: isAlbumCoverGlowEnabled ? 1 : 0,
              background:
                "linear-gradient(180deg, var(--player-glow-scrim-top) 0%, var(--player-glow-scrim-mid) 45%, transparent 85%)",
            }}
          />
        </div>
      )}

      {/* Independent Layer 2: Blurred Cover Backdrop (mounts only when Blur theme is active, unmounts GPU filter when off) */}
      {blurLayer.mounted && (
        <div
          className="absolute inset-0 transition-opacity duration-500"
          style={{ opacity: blurLayer.visible ? 1 : 0 }}
        >
          {coverUrl && (
            <img
              key={trackKey ?? coverUrl}
              src={coverUrl}
              alt=""
              className="h-full w-full scale-115 object-cover"
              style={{ filter: "blur(var(--player-blur-radius))" }}
            />
          )}
          <div className="absolute inset-0 bg-[var(--player-blur-tint)]" />
        </div>
      )}

      {/* Independent Layer 3: Immersive Mode Artwork or Canvas Video (mounts only when Immersive Mode is active) */}
      {immersiveLayer.mounted &&
        (immersivePlacement === "left" ? (
          <div
            className="yds-immersive-fade-right absolute inset-y-0 left-0 w-[46%] overflow-hidden transition-opacity duration-500"
            style={{ opacity: immersiveLayer.visible ? 1 : 0 }}
          >
            <div
              key={trackKey ?? coverUrl ?? "immersive-left"}
              className={`relative h-full w-full ${slideAnimClass}`}
            >
              {coverUrl && (
                <img
                  src={coverUrl}
                  alt=""
                  className="h-full w-full object-cover object-center"
                />
              )}
              {showImmersiveCanvas && canvasVideoUrl && (
                <div className="pointer-events-none absolute inset-0">
                  <TrackCanvasVideo
                    src={canvasVideoUrl}
                    posterUrl={coverUrl}
                    playing={isPlaying}
                    running={running && immersiveLayer.visible}
                    className="h-full w-full object-cover object-center"
                  />
                </div>
              )}
            </div>
            <div
              className="absolute inset-0 transition-opacity duration-500"
              style={{
                background: "var(--bg-immersive-bottom-scrim)",
                opacity: immersiveBottomScrim ? 1 : 0,
              }}
            />
          </div>
        ) : (
          <div
            className="yds-immersive-fade absolute inset-x-0 top-0 h-[62%] overflow-hidden transition-opacity duration-500"
            style={{ opacity: immersiveLayer.visible ? 1 : 0 }}
          >
            <div
              key={trackKey ?? coverUrl ?? "immersive-top"}
              className={`relative h-full w-full ${slideAnimClass}`}
            >
              {coverUrl && (
                <img
                  src={coverUrl}
                  alt=""
                  className="h-full w-full object-cover object-top"
                />
              )}
              {showImmersiveCanvas && canvasVideoUrl && (
                <div className="pointer-events-none absolute inset-0">
                  <TrackCanvasVideo
                    src={canvasVideoUrl}
                    posterUrl={coverUrl}
                    playing={isPlaying}
                    running={running && immersiveLayer.visible}
                    className="h-full w-full object-cover object-top"
                  />
                </div>
              )}
            </div>
          </div>
        ))}
    </div>
  );
}
