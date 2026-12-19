/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import {
  Pause,
  Play,
  Repeat,
  Repeat1,
  Shuffle,
  SkipBack,
  SkipForward,
} from "lucide-react";
import { ThunderLoader } from "./ThunderLoader";
import { motion } from "motion/react";
import { t } from "../../locales/i18n";
import { ARIYA_SPRING_SNAPPY } from "../../motion/motionSystem";

interface PlayerTransportBarProps {
  isPlaying: boolean;
  isLoading: boolean;
  shuffle: boolean;
  repeatOne: boolean;
  onTogglePlay: () => void;
  onPrev: () => void;
  onNext: () => void;
  onToggleShuffle: () => void;
  onToggleRepeat: () => void;
  compact?: boolean;
}

/**
 * Authentic port of Ariya's Now Playing transport controls:
 * Shuffle — [ Prev | Luminous Circular Accent Play/Pause | Next ] — Repeat.
 */
export function PlayerTransportBar({
  isPlaying,
  isLoading,
  shuffle,
  repeatOne,
  onTogglePlay,
  onPrev,
  onNext,
  onToggleShuffle,
  onToggleRepeat,
  compact = false,
}: PlayerTransportBarProps) {
  return (
    <div className="flex w-full items-center justify-center gap-3 sm:gap-5">
      {/* Shuffle */}
      <button
        type="button"
        aria-label={t("player_shuffle")}
        aria-pressed={shuffle}
        onClick={onToggleShuffle}
        className={`accent-transition active:translate-y-[1px] flex h-10 w-10 cursor-pointer items-center justify-center rounded-[var(--radius-full)] transition-colors ${
          shuffle
            ? "bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
            : "text-[var(--text-secondary)] hover:bg-[var(--bg-transport-capsule)] hover:text-[var(--text-primary)]"
        }`}
      >
        <Shuffle className="h-[18px] w-[18px]" aria-hidden="true" />
      </button>

      {/* Center Unified Pill Capsule: Prev | Play/Pause Circle | Next */}
      <div
        className={`glass-blur-only flex items-center rounded-[var(--radius-full)] border border-[var(--border-transport-capsule)] bg-[var(--bg-transport-capsule)] shadow-[var(--elev-1)] ${
          compact ? "gap-2 px-2.5 py-1.5" : "gap-3 px-3.5 py-2"
        }`}
      >
        <button
          type="button"
          aria-label={t("deck_prev")}
          onClick={onPrev}
          className="accent-transition active:translate-y-[1px] flex h-11 w-11 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-transport-capsule)]"
        >
          <SkipBack
            className="h-5 w-5 fill-current"
            aria-hidden="true"
          />
        </button>

        <button
          type="button"
          aria-label={isPlaying ? t("deck_pause") : t("deck_play")}
          onClick={onTogglePlay}
          className={`accent-transition active:scale-[0.94] flex cursor-pointer items-center justify-center rounded-[var(--radius-full)] bg-[var(--accent-luminous)] text-[var(--player-base)] shadow-[0_8px_24px_-6px_var(--accent-glow)] hover:brightness-105 ${
            compact ? "h-13 w-13" : "h-15 w-15"
          }`}
        >
          <motion.span
            key={isLoading ? "loading" : isPlaying ? "pause" : "play"}
            initial={{ scale: 0.55, opacity: 0, rotate: -10 }}
            animate={{ scale: 1, opacity: 1, rotate: 0 }}
            transition={ARIYA_SPRING_SNAPPY}
            className="flex items-center justify-center"
          >
            {isLoading ? (
              <ThunderLoader className="h-6 w-6" />
            ) : isPlaying ? (
              <Pause className="h-6 w-6 fill-current" aria-hidden="true" />
            ) : (
              <Play
                className="h-6 w-6 translate-x-0.5 fill-current"
                aria-hidden="true"
              />
            )}
          </motion.span>
        </button>

        <button
          type="button"
          aria-label={t("deck_next")}
          onClick={onNext}
          className="accent-transition active:translate-y-[1px] flex h-11 w-11 cursor-pointer items-center justify-center rounded-[var(--radius-full)] text-[var(--text-primary)] transition-colors hover:bg-[var(--bg-transport-capsule)]"
        >
          <SkipForward
            className="h-5 w-5 fill-current"
            aria-hidden="true"
          />
        </button>
      </div>

      {/* Repeat */}
      <button
        type="button"
        aria-label={t("player_repeat")}
        aria-pressed={repeatOne}
        onClick={onToggleRepeat}
        className={`accent-transition active:translate-y-[1px] flex h-10 w-10 cursor-pointer items-center justify-center rounded-[var(--radius-full)] transition-colors ${
          repeatOne
            ? "bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
            : "text-[var(--text-secondary)] hover:bg-[var(--bg-transport-capsule)] hover:text-[var(--text-primary)]"
        }`}
      >
        {repeatOne ? (
          <Repeat1 className="h-[18px] w-[18px]" aria-hidden="true" />
        ) : (
          <Repeat className="h-[18px] w-[18px]" aria-hidden="true" />
        )}
      </button>
    </div>
  );
}
