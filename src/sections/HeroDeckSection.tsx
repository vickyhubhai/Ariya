/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";
import { Download, Github, Globe, Pause, Play, Sparkles, Star } from "lucide-react";
import {
  AMBIENT_PRESETS,
  type AmbientPreset,
} from "../components/AmbientBackdrop";
import { DotButton } from "../components/ui/DotButton";
import { MagneticButton } from "../components/ui/MagneticButton";
import { t, type LocaleKey } from "../locales/i18n";
import type { SplashShape } from "../splash/splashConfig";
import { useTilt3d } from "../utils/useTilt3d";
import {
  RELEASES_URL,
  REPO_URL,
  PLAY_STORE_URL,
  WEB_PLAYER_URL,
} from "./TopBar";
import { motion, useScroll, useTransform } from "motion/react";
import {
  staggerContainer,
  staggerItemCard,
  fadeInUpVariants,
  sectionRevealVariants,
} from "../motion/motionSystem";

const ARIYA_PORTRAIT_SRC = "assets/mascot/spiderman-in-m-town.webp";

export type ReplayIntroShape = SplashShape;

const REPLAY_SHAPES: readonly ReplayIntroShape[] = ["wave", "lightning"];

interface HeroDeckSectionProps {
  replayShape: ReplayIntroShape;
  ambientPreset: AmbientPreset;
  isPlaying: boolean;
  onSelectAmbientPreset: (preset: AmbientPreset) => void;
  onSelectReplayShape: (shape: ReplayIntroShape) => void;
  onReplayIntro: (shape: ReplayIntroShape) => void;
  onPlayConstellation: () => void;
  onOpenMobilePlayer: () => void;
  onActionClick: (pitch?: number) => void;
}

const SHAPE_LABELS: Record<
  Extract<ReplayIntroShape, "wave" | "lightning">,
  LocaleKey
> = {
  wave: "intro_shape_wave",
  lightning: "intro_shape_lightning",
};

const PRESET_LABELS: Record<AmbientPreset, LocaleKey> = {
  "aurora-snow": "canvas_preset_aurora_snow",
  "pixel-snow": "canvas_preset_pixel_snow",
  "aurora-field": "canvas_preset_aurora_field",
  "dot-grid": "canvas_preset_dot_grid",
  "video-canvas": "canvas_preset_video",
  off: "canvas_preset_off",
};

/**
 * YDS 2.2 Morphing Pill style:
 * unselected -> circular pill (rounded-full);
 * selected -> solid accent fill + morphed rounded square (14px);
 * press -> subtle uniform push-down without sideways squishing.
 */
function getMorphPillClass(selected: boolean): string {
  return selected
    ? "rounded-[var(--radius-morph-active)] border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)] shadow-[0_6px_18px_-6px_var(--accent-glow)]"
    : "rounded-[var(--radius-full)] border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]";
}

export function HeroDeckSection({
  replayShape,
  ambientPreset,
  isPlaying,
  onSelectAmbientPreset,
  onSelectReplayShape,
  onReplayIntro,
  onPlayConstellation,
  onOpenMobilePlayer,
  onActionClick,
}: HeroDeckSectionProps) {
  const portraitCardRef = useRef<HTMLDivElement | null>(null);
  const portraitSheenRef = useRef<HTMLDivElement | null>(null);
  useTilt3d(portraitCardRef, { maxDeg: 9, sheenRef: portraitSheenRef });

  // Subtle scroll parallax on the portrait (transform-only).
  // Enabled only after mount so SSR HTML and the first client render match
  // exactly (no server/client reduced-motion branch during hydration).
  const [parallaxReady, setParallaxReady] = useState(false);
  useEffect(() => {
    setParallaxReady(
      !window.matchMedia("(prefers-reduced-motion: reduce)").matches
    );
  }, []);
  const { scrollY } = useScroll();
  const portraitParallaxY = useTransform(scrollY, [0, 700], [0, 52]);

  return (
    <section className="relative z-10">
      <motion.div
        variants={sectionRevealVariants}
        initial={false}
        animate="visible"
        className="mx-auto max-w-7xl px-5 pt-10 pb-14 sm:px-8 lg:pt-14 lg:pb-18"
      >
        <div className="grid grid-cols-1 items-center gap-8 lg:grid-cols-12 lg:gap-10">
          <div className="flex flex-col gap-6 lg:col-span-7">
            <motion.div
              variants={staggerContainer}
              initial={false}
              animate="visible"
              className="space-y-4"
            >
              <motion.p
                variants={staggerItemCard}
                className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase"
              >
                {t("hero_meta_line")}
              </motion.p>

              <motion.h1
                variants={staggerItemCard}
                className="font-display text-[clamp(2.35rem,4.4vw,4rem)] leading-[1.03] font-bold tracking-tight text-[var(--text-primary)]"
                style={{ textWrap: "balance" }}
              >
                {t("hero_headline")}
              </motion.h1>

              <motion.p
                variants={staggerItemCard}
                className="max-w-2xl font-sans text-base leading-relaxed text-[var(--text-secondary)]"
              >
                {t("hero_subheadline")}
              </motion.p>
            </motion.div>

            <motion.div
              variants={staggerContainer}
              initial="hidden"
              animate="visible"
              className="flex flex-wrap items-center gap-3 mt-6"
            >
              <MagneticButton
                href={PLAY_STORE_URL}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => onActionClick(1.12)}
              >
                <Download className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{t("cta_download_apk")}</span>
              </MagneticButton>

              <DotButton
                variant="secondary"
                size="lg"
                href={WEB_PLAYER_URL}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => onActionClick(1.06)}
              >
                <Globe className="h-4 w-4" aria-hidden="true" />
                <span>{t("cta_web_player")}</span>
              </DotButton>

              <DotButton
                variant="secondary"
                size="lg"
                href={REPO_URL}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => onActionClick(0.95)}
              >
                <Github className="h-4 w-4" aria-hidden="true" />
                <span>{t("cta_source_code")}</span>
              </DotButton>

              {/* Mobile-only instant player launcher while mini-player stays hidden at top of Hero */}
              <DotButton
                variant="ghost"
                size="lg"
                onClick={() => {
                  onActionClick(1.1);
                  onOpenMobilePlayer();
                }}
                className="border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--text-primary)] lg:hidden"
              >
                {isPlaying ? (
                  <Pause
                    className="h-4 w-4 text-[var(--accent)]"
                    aria-hidden="true"
                  />
                ) : (
                  <Play
                    className="h-4 w-4 text-[var(--accent)]"
                    aria-hidden="true"
                  />
                )}
                <span>{t("hero_open_player")}</span>
              </DotButton>
            </motion.div>

            {/* Ariya Canvas Preset & Constellation Replay Controls (YDS Morphing Pills) */}
            <motion.div
              variants={staggerContainer}
              initial="hidden"
              animate="visible"
              className="flex flex-col gap-3.5 border-t border-[var(--border-hairline)] pt-5 mt-8"
            >
              <div className="flex flex-col gap-2 sm:flex-row sm:flex-wrap sm:items-center">
                <span className="font-mono text-[11px] tracking-wider text-[var(--text-muted)] uppercase">
                  {t("canvas_preset_label")}
                </span>
                <div
                  role="radiogroup"
                  aria-label={t("canvas_preset_label")}
                  className="flex flex-wrap gap-1.5"
                >
                  {AMBIENT_PRESETS.map((preset) => {
                    const selected = preset === ambientPreset;
                    return (
                      <motion.button
                        key={preset}
                        type="button"
                        role="radio"
                        aria-checked={selected}
                        onClick={() => {
                          onActionClick(1.06);
                          onSelectAmbientPreset(preset);
                        }}
                        whileHover={{ scale: 1.05 }}
                        whileTap={{ scale: 0.95 }}
                        className={`active:translate-y-[1px] active:brightness-95 cursor-pointer border px-3.5 py-1.5 font-mono text-[11px] tracking-wide whitespace-nowrap transition-[border-radius,background-color,color,border-color,box-shadow,transform] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)] ${getMorphPillClass(
                          selected
                        )}`}
                      >
                        {t(PRESET_LABELS[preset])}
                      </motion.button>
                    );
                  })}
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <DotButton
                  variant="ghost"
                  size="sm"
                  onClick={() => {
                    onActionClick(1.2);
                    onReplayIntro(replayShape);
                  }}
                >
                  <Sparkles
                    className="h-3.5 w-3.5 text-[var(--accent)]"
                    aria-hidden="true"
                  />
                  <span>{t("cta_replay_intro")}</span>
                </DotButton>

                {/* Constellation "A" play button — sits before WAVE/LIGHTNING */}
                <DotButton
                  variant="ghost"
                  size="sm"
                  onClick={() => {
                    onActionClick(1.15);
                    onPlayConstellation();
                  }}
                >
                  <Star
                    className="h-3.5 w-3.5 text-[var(--accent)]"
                    aria-hidden="true"
                  />
                  <span>{t("cta_constellation")}</span>
                </DotButton>

                <div
                  role="radiogroup"
                  aria-label={t("cta_replay_intro")}
                  className="flex flex-wrap items-center gap-1.5"
                >
                  {REPLAY_SHAPES.map((shape) => {
                    const selected = shape === replayShape;
                    return (
                      <motion.button
                        key={shape}
                        type="button"
                        role="radio"
                        aria-checked={selected}
                        onClick={() => {
                          onActionClick(1.05);
                          onSelectReplayShape(shape);
                          onReplayIntro(shape);
                        }}
                        whileHover={{ scale: 1.05 }}
                        whileTap={{ scale: 0.95 }}
                        className={`active:translate-y-[1px] active:brightness-95 cursor-pointer border px-3.5 py-1 font-mono text-[11px] tracking-wider uppercase transition-[border-radius,background-color,color,border-color,box-shadow,transform] duration-250 ease-[cubic-bezier(0.22,1,0.36,1)] ${getMorphPillClass(
                          selected
                        )}`}
                      >
                        {t(SHAPE_LABELS[shape])}
                      </motion.button>
                    );
                  })}
                </div>
              </div>
            </motion.div>
          </div>

          {/* Frameless Hero Portrait with interactive 3D tilt + specular sheen */}
          <motion.div
            style={parallaxReady ? { y: portraitParallaxY } : undefined}
            className="relative mx-auto w-full max-w-[300px] will-change-transform sm:max-w-[340px] lg:col-span-5 lg:max-w-[400px]"
          >
          <motion.div
            suppressHydrationWarning
            variants={fadeInUpVariants}
            initial={false}
            animate="visible"
            className="relative mx-auto flex w-full max-w-[300px] items-end justify-center will-change-transform sm:max-w-[340px] lg:max-w-[400px]"
            style={{ transitionDelay: "0.2s" }}
          >
            <div
              ref={portraitCardRef}
              className="relative mx-auto flex w-full max-w-[300px] items-end justify-center will-change-transform sm:max-w-[340px] lg:max-w-[400px]"
            >
              <div
                aria-hidden="true"
                className="accent-transition pointer-events-none absolute inset-0 rounded-[var(--radius-full)] opacity-45"
                style={{
                  background:
                    "radial-gradient(circle at 50% 44%, var(--accent-glow) 0%, transparent 68%)",
                }}
              />
              <div className="yds-portrait-fade relative z-10 aspect-square w-full overflow-hidden">
                <img
                  src={ARIYA_PORTRAIT_SRC}
                  alt={t("ariya_portrait_alt")}
                  width={736}
                  height={736}
                  loading="eager"
                  fetchPriority="high"
                  decoding="sync"
                  className="block h-full w-full select-none object-cover object-center"
                />
                <div
                  ref={portraitSheenRef}
                  aria-hidden="true"
                  className="pointer-events-none absolute -inset-1/4 opacity-0 transition-opacity duration-300"
                  style={{
                    background:
                      "radial-gradient(circle at 32% 24%, rgba(255,255,255,0.22) 0%, transparent 56%)",
                  }}
                />
              </div>
            </div>
          </motion.div>
          </motion.div>
        </div>

        {/* OpenTune-inspired multi-platform availability strip */}
        <motion.ul
          variants={staggerContainer}
          initial="hidden"
          animate="visible"
          aria-label="Supported platforms"
          className="mt-10 flex flex-wrap items-center justify-center gap-x-8 gap-y-2 border-y border-[var(--border-hairline)] py-3.5 font-mono text-xs text-[var(--text-muted)] lg:justify-between"
        >
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">Android</strong> phones
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">Android TV</strong> &amp; Google TV
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">Windows</strong> ·{" "}
            <strong className="font-semibold text-[var(--text-primary)]">macOS</strong> ·{" "}
            <strong className="font-semibold text-[var(--text-primary)]">Linux</strong>
          </li>
          <li>
            <a
              href={WEB_PLAYER_URL}
              target="_blank"
              rel="noopener noreferrer"
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              <strong className="font-semibold text-[var(--text-primary)]">Web</strong> live player
            </a>
          </li>
          <li>
            <strong className="font-semibold text-[var(--text-primary)]">Lossless</strong> add-ons
          </li>
        </motion.ul>
      </motion.div>
    </section>
  );
}
