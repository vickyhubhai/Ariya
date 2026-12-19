/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import {
  ArrowUp,
  ChevronUp,
  Pause,
  Play,
  SkipForward,
} from "lucide-react";
import { ThunderLoader } from "./ui/ThunderLoader";
import { useCallback, useRef, useState, type PointerEvent } from "react";
import type { AudioDeckState } from "../audio/useAudioDeck";
import { t } from "../locales/i18n";
import { TrackArtwork } from "./ui/TrackArtwork";

interface FloatingMiniPlayerProps {
  visibleMobile: boolean;
  visibleDesktop: boolean;
  mobileSheetOpen: boolean;
  deck: AudioDeckState;
  onOpenMobileSheet: () => void;
  onCoverColorExtracted: (color: string | null) => void;
}

export function FloatingMiniPlayer({
  visibleMobile,
  visibleDesktop,
  mobileSheetOpen,
  deck,
  onOpenMobileSheet,
  onCoverColorExtracted,
}: FloatingMiniPlayerProps) {
  const { activeTrack } = deck;
  const barRef = useRef<HTMLDivElement | null>(null);
  const [isScrubbing, setIsScrubbing] = useState(false);
  const [scrubSec, setScrubSec] = useState<number | null>(null);

  const safeDuration = Math.max(1, deck.durationSec);
  const effectiveSec = scrubSec !== null ? scrubSec : deck.currentTimeSec;
  const progressPct = Math.max(
    0,
    Math.min(100, (effectiveSec / safeDuration) * 100)
  );

  const computeSeekSec = useCallback(
    (clientX: number): number => {
      const el = barRef.current;
      if (!el) return deck.currentTimeSec;
      const rect = el.getBoundingClientRect();
      const ratio = Math.max(
        0,
        Math.min(1, (clientX - rect.left) / Math.max(1, rect.width))
      );
      return ratio * safeDuration;
    },
    [deck.currentTimeSec, safeDuration]
  );

  const handleBarPointerDown = (e: PointerEvent<HTMLDivElement>) => {
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    const nextSec = computeSeekSec(e.clientX);
    setIsScrubbing(true);
    setScrubSec(nextSec);
    deck.triggerClick(1.12);
  };

  const handleBarPointerMove = (e: PointerEvent<HTMLDivElement>) => {
    if (!isScrubbing) return;
    e.stopPropagation();
    setScrubSec(computeSeekSec(e.clientX));
  };

  const finishBarScrub = (e: PointerEvent<HTMLDivElement>) => {
    if (!isScrubbing) return;
    e.stopPropagation();
    const finalSec = computeSeekSec(e.clientX);
    setIsScrubbing(false);
    setScrubSec(null);
    deck.seekTo(finalSec);
  };

  // Slides up smoothly from bottom on scroll down (both mobile and desktop)
  const mobileVisClass =
    visibleMobile && !mobileSheetOpen
      ? "pointer-events-auto translate-y-0 opacity-100"
      : "pointer-events-none translate-y-[120%] opacity-0";

  const desktopVisClass = visibleDesktop
    ? "lg:pointer-events-auto lg:translate-y-0 lg:opacity-100"
    : "lg:pointer-events-none lg:translate-y-[120%] lg:opacity-0";

  return (
    <div
      className={`fixed inset-x-0 bottom-4 z-40 mx-auto flex max-w-xl justify-center px-4 transition-[transform,opacity] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${mobileVisClass} ${desktopVisClass}`}
    >
      <div className="yds-chrome-blur accent-transition relative w-full overflow-hidden rounded-[var(--radius-mini-player)] border border-[var(--border-strong)] bg-[var(--bg-mini-player)] px-3.5 pt-2.5 pb-1.5 shadow-[var(--shadow-mini)]">
        {/* Specular top-edge light catch */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-8 top-0 h-px bg-gradient-to-r from-transparent via-white/30 to-transparent"
        />
        <div className="flex items-center justify-between gap-3">
          {/* Mobile (< lg): tap track area to open full-screen MobilePlayerSheet */}
          <button
            type="button"
            onClick={() => {
              deck.triggerClick(1.08);
              onOpenMobileSheet();
            }}
            className="active:scale-[0.98] flex min-w-0 flex-1 cursor-pointer items-center gap-3 text-left transition-transform focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)] lg:hidden"
          >
            <TrackArtwork
              coverUrl={activeTrack.coverUrl}
              alt={activeTrack.title}
              size="sm"
              onColorExtracted={onCoverColorExtracted}
            />
            <div className="min-w-0 flex-1">
              <p className="font-sans truncate text-sm font-bold tracking-tight text-[var(--text-primary)]">
                {activeTrack.title}
              </p>
              <p className="truncate font-mono text-[11px] text-[var(--text-secondary)]">
                {activeTrack.artist} ·{" "}
                <span className="text-[var(--accent)]">
                  {t("mini_player_tap_hint")}
                </span>
              </p>
            </div>
          </button>

          {/* Desktop (lg+): clicking track area scrolls smoothly back to DesktopPlayerSection */}
          <a
            href="#demo"
            onClick={(e) => {
              e.preventDefault();
              deck.triggerClick(1);
              document
                .getElementById("demo")
                ?.scrollIntoView({ behavior: "smooth", block: "start" });
            }}
            className="hidden min-w-0 flex-1 items-center gap-3 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)] lg:flex"
          >
            <TrackArtwork
              coverUrl={activeTrack.coverUrl}
              alt={activeTrack.title}
              size="sm"
              onColorExtracted={onCoverColorExtracted}
            />
            <div className="min-w-0">
              <p className="font-sans truncate text-sm font-bold tracking-tight text-[var(--text-primary)]">
                {activeTrack.title}
              </p>
              <p className="truncate font-mono text-[11px] text-[var(--text-secondary)]">
                {activeTrack.artist}
              </p>
            </div>
          </a>

          <div className="flex shrink-0 items-center gap-1.5">
            <button
              type="button"
              aria-label={deck.isPlaying ? t("deck_pause") : t("deck_play")}
              onClick={(e) => {
                e.stopPropagation();
                deck.togglePlay();
              }}
              className="btn-glass accent-transition active:scale-[0.96] flex h-10 w-10 cursor-pointer items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent)] text-[var(--text-on-accent)] shadow-[0_0_20px_-4px_var(--accent-glow)] hover:brightness-110"
            >
              {deck.isLoading ? (
                <ThunderLoader className="h-4 w-4" />
              ) : deck.isPlaying ? (
                <Pause className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Play className="h-4 w-4 translate-x-0.5" aria-hidden="true" />
              )}
            </button>

            <button
              type="button"
              aria-label={t("deck_next")}
              onClick={(e) => {
                e.stopPropagation();
                deck.nextTrack();
              }}
              className="accent-transition active:scale-[0.96] flex h-9 w-9 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
            >
              <SkipForward className="h-4 w-4" aria-hidden="true" />
            </button>

            {/* Mobile expand chevron */}
            <button
              type="button"
              aria-label={t("mini_player_open_sheet")}
              onClick={(e) => {
                e.stopPropagation();
                deck.triggerClick(1.08);
                onOpenMobileSheet();
              }}
              className="accent-transition active:scale-[0.96] flex h-9 w-9 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)] lg:hidden"
            >
              <ChevronUp className="h-4 w-4" aria-hidden="true" />
            </button>

            {/* Desktop scroll-to-player button */}
            <a
              href="#demo"
              aria-label={t("mini_player_back")}
              onClick={(e) => {
                e.preventDefault();
                deck.triggerClick(1.05);
                document
                  .getElementById("demo")
                  ?.scrollIntoView({ behavior: "smooth", block: "start" });
              }}
              className="accent-transition active:scale-[0.96] hidden h-9 w-9 items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-muted)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)] lg:flex"
            >
              <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
          </div>
        </div>

        {/* Interactive scrubbable mini-seekbar (stopPropagation prevents accidental sheet open) */}
        <div
          ref={barRef}
          role="slider"
          tabIndex={0}
          aria-label={t("mini_player_seek_aria")}
          aria-valuemin={0}
          aria-valuemax={Math.round(safeDuration)}
          aria-valuenow={Math.round(effectiveSec)}
          onClick={(e) => e.stopPropagation()}
          onPointerDown={handleBarPointerDown}
          onPointerMove={handleBarPointerMove}
          onPointerUp={finishBarScrub}
          onPointerCancel={finishBarScrub}
          onKeyDown={(e) => {
            if (e.key === "ArrowRight") {
              e.preventDefault();
              deck.seekTo(Math.min(safeDuration, deck.currentTimeSec + 5));
            } else if (e.key === "ArrowLeft") {
              e.preventDefault();
              deck.seekTo(Math.max(0, deck.currentTimeSec - 5));
            }
          }}
          className="group relative mt-1 flex h-5 w-full cursor-pointer touch-none items-center focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--accent)]"
        >
          <div
            className={`relative w-full overflow-hidden rounded-[var(--radius-full)] bg-[var(--border-hairline)] transition-[height] duration-150 ${
              isScrubbing ? "h-[6px]" : "h-[3px] group-hover:h-[5px]"
            }`}
          >
            <div
              className="h-full rounded-[var(--radius-full)] bg-[var(--accent)]"
              style={{ width: `${progressPct}%` }}
            />
          </div>

          {/* Subtle glowing thumb dot during hover or active drag */}
          <span
            aria-hidden="true"
            className={`pointer-events-none absolute top-1/2 -translate-x-1/2 -translate-y-1/2 rounded-[var(--radius-full)] bg-[var(--text-primary)] transition-opacity duration-150 ${
              isScrubbing
                ? "h-2.5 w-2.5 opacity-100"
                : "h-2 w-2 opacity-0 group-hover:opacity-100"
            }`}
            style={{
              left: `clamp(4px, ${progressPct}%, calc(100% - 4px))`,
              boxShadow: "0 0 8px var(--seekbar-head-glow)",
            }}
          />
        </div>
      </div>
    </div>
  );
}
