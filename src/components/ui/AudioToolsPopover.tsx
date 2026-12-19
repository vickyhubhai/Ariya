/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * DSP Equalizer, Stereo Crossfeed, Volume, and Sleep Timer popover
 * exposing Ariya's Web Audio DSP chain + OpenTune web playback controls.
 */

import {
  Headphones,
  Moon,
  RotateCcw,
  Sliders,
  Volume2,
  VolumeX,
  X,
} from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import type { EqSettings } from "../../audio/dspChain";
import type { AudioDeckState } from "../../audio/useAudioDeck";
import { popoverVariants } from "../../motion/motionSystem";
import type { SleepTimerState } from "../../utils/useSleepTimer";

interface AudioToolsPopoverProps {
  deck: AudioDeckState;
  sleepTimer: SleepTimerState;
}

const EQ_PRESETS: ReadonlyArray<{ label: string; eq: EqSettings }> = [
  { label: "Flat", eq: { bassDb: 0, midDb: 0, trebleDb: 0 } },
  { label: "Bass+", eq: { bassDb: 5.5, midDb: -0.5, trebleDb: 1.5 } },
  { label: "Vocal", eq: { bassDb: -1.5, midDb: 4, trebleDb: 2.5 } },
  { label: "Warm", eq: { bassDb: 3.5, midDb: 1, trebleDb: -1.5 } },
];

export function AudioToolsPopover({
  deck,
  sleepTimer,
}: AudioToolsPopoverProps) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open) return;
    const onDown = (e: MouseEvent) => {
      if (!rootRef.current?.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [open]);

  const hasEqOffset =
    deck.eq.bassDb !== 0 || deck.eq.midDb !== 0 || deck.eq.trebleDb !== 0;
  const activeBadge = Boolean(sleepTimer.label) || hasEqOffset || deck.crossfeed;

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        aria-expanded={open}
        aria-label="DSP Equalizer and Sleep Timer"
        onClick={() => {
          deck.triggerClick(1.06);
          setOpen((v) => !v);
        }}
        className={`active:translate-y-[1px] flex shrink-0 cursor-pointer items-center gap-1.5 rounded-[var(--radius-full)] border px-3 py-1.5 font-mono text-[11px] whitespace-nowrap tracking-wider uppercase transition-colors ${
          open || activeBadge
            ? "border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--accent-luminous)]"
            : "border-[var(--border-hairline)] bg-[var(--bg-surface-elevated)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
        }`}
      >
        <Sliders className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
        <span>DSP</span>
        {sleepTimer.label && (
          <span className="rounded-full bg-[var(--accent)] px-1.5 py-0.2 font-mono text-[10px] font-semibold text-[var(--text-on-accent)]">
            {sleepTimer.label}
          </span>
        )}
      </button>

      <AnimatePresence>
        {open && (
          <motion.div
            role="dialog"
            aria-label="Audio DSP and Sleep Timer"
            variants={popoverVariants}
            initial="hidden"
            animate="visible"
            exit="exit"
            className="glass-frosted absolute right-0 top-full z-50 mt-2.5 w-80 origin-top-right rounded-[var(--radius-segment-outer)] border p-4"
          >
          <div className="mb-3 flex items-center justify-between border-b border-[var(--border-hairline)] pb-2.5">
            <span className="font-mono text-[11px] font-semibold tracking-[0.16em] text-[var(--text-primary)] uppercase">
              Audio DSP &amp; Timer
            </span>
            <button
              type="button"
              aria-label="Close Audio DSP panel"
              onClick={() => setOpen(false)}
              className="flex h-6 w-6 cursor-pointer items-center justify-center rounded-full text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
            >
              <X className="h-3.5 w-3.5" aria-hidden="true" />
            </button>
          </div>

          {/* Master Volume */}
          <div className="mb-4 space-y-2">
            <div className="flex items-center justify-between">
              <button
                type="button"
                onClick={deck.toggleMute}
                className="flex cursor-pointer items-center gap-1.5 font-mono text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
              >
                {deck.muted || deck.volume === 0 ? (
                  <VolumeX className="h-3.5 w-3.5 text-[var(--accent)]" />
                ) : (
                  <Volume2 className="h-3.5 w-3.5 text-[var(--accent)]" />
                )}
                <span>Output Gain</span>
              </button>
              <span className="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
                {deck.muted ? "Muted" : `${Math.round(deck.volume * 100)}%`}
              </span>
            </div>
            <input
              type="range"
              min={0}
              max={1}
              step={0.02}
              value={deck.muted ? 0 : deck.volume}
              aria-label="Master volume"
              onChange={(e) => deck.setVolume(parseFloat(e.target.value))}
              className="ariya-slider"
            />
          </div>

          {/* 3-Band EQ */}
          <div className="mb-4 space-y-2.5 border-t border-[var(--border-hairline)] pt-3">
            <div className="flex items-center justify-between">
              <span className="font-mono text-[11px] tracking-wider text-[var(--text-secondary)] uppercase">
                3-Band EQ
              </span>
              <button
                type="button"
                onClick={deck.resetEq}
                className="inline-flex cursor-pointer items-center gap-1 font-mono text-[10px] text-[var(--text-muted)] hover:text-[var(--text-primary)]"
              >
                <RotateCcw className="h-3 w-3" aria-hidden="true" />
                <span>Reset</span>
              </button>
            </div>

            <div className="grid grid-cols-4 gap-1.5">
              {EQ_PRESETS.map((preset) => (
                <button
                  key={preset.label}
                  type="button"
                  onClick={() => {
                    deck.triggerClick(1.06);
                    deck.setEqBand("bassDb", preset.eq.bassDb);
                    deck.setEqBand("midDb", preset.eq.midDb);
                    deck.setEqBand("trebleDb", preset.eq.trebleDb);
                  }}
                  className="cursor-pointer rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-2 py-1 font-mono text-[10px] text-[var(--text-secondary)] transition-colors hover:border-[var(--accent-border)] hover:text-[var(--text-primary)]"
                >
                  {preset.label}
                </button>
              ))}
            </div>

            {(
              [
                ["bassDb", "Bass (115Hz)"],
                ["midDb", "Mid (1kHz)"],
                ["trebleDb", "Treble (5.8kHz)"],
              ] as const
            ).map(([band, label]) => (
              <div key={band} className="space-y-1">
                <div className="flex items-center justify-between font-mono text-[10px] text-[var(--text-muted)]">
                  <span>{label}</span>
                  <span className="tabular-nums text-[var(--text-secondary)]">
                    {deck.eq[band] > 0 ? `+${deck.eq[band].toFixed(1)}` : deck.eq[band].toFixed(1)} dB
                  </span>
                </div>
                <input
                  type="range"
                  min={-9}
                  max={9}
                  step={0.5}
                  value={deck.eq[band]}
                  aria-label={label}
                  onChange={(e) => deck.setEqBand(band, parseFloat(e.target.value))}
                  className="ariya-slider"
                />
              </div>
            ))}

            <button
              type="button"
              aria-pressed={deck.crossfeed}
              onClick={deck.toggleCrossfeed}
              className={`mt-1 flex w-full cursor-pointer items-center justify-between rounded-[var(--radius-md)] border px-3 py-2 text-left transition-colors ${
                deck.crossfeed
                  ? "border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--text-primary)]"
                  : "border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)]"
              }`}
            >
              <span className="flex items-center gap-2 font-sans text-xs font-semibold">
                <Headphones className="h-3.5 w-3.5 text-[var(--accent)]" aria-hidden="true" />
                <span>Headphone Crossfeed</span>
              </span>
              <span className="font-mono text-[10px] uppercase">
                {deck.crossfeed ? "ON" : "OFF"}
              </span>
            </button>
          </div>

          {/* Sleep Timer */}
          <div className="space-y-2 border-t border-[var(--border-hairline)] pt-3">
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5 font-mono text-[11px] tracking-wider text-[var(--text-secondary)] uppercase">
                <Moon className="h-3.5 w-3.5 text-[var(--accent)]" aria-hidden="true" />
                <span>Sleep Timer</span>
              </span>
              {sleepTimer.label && (
                <span className="font-mono text-[11px] text-[var(--accent-luminous)]">
                  {sleepTimer.mode === "end_of_track"
                    ? "Stops after track"
                    : sleepTimer.label}
                </span>
              )}
            </div>
            <div className="flex flex-wrap gap-1.5">
              {[
                { id: "off", label: "Off", onClick: sleepTimer.cancel, active: sleepTimer.mode === "off" },
                { id: "5", label: "5m", onClick: () => sleepTimer.setMinutes(5), active: false },
                { id: "15", label: "15m", onClick: () => sleepTimer.setMinutes(15), active: false },
                { id: "30", label: "30m", onClick: () => sleepTimer.setMinutes(30), active: false },
                {
                  id: "eot",
                  label: "End of Track",
                  onClick: sleepTimer.setEndOfTrack,
                  active: sleepTimer.mode === "end_of_track",
                },
              ].map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => {
                    deck.triggerClick(1.04);
                    item.onClick();
                  }}
                  className={`cursor-pointer rounded-full border px-2.5 py-1 font-mono text-[10px] transition-colors ${
                    item.active
                      ? "border-[var(--accent)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)]"
                      : "border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                  }`}
                >
                  {item.label}
                </button>
              ))}
            </div>
          </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
