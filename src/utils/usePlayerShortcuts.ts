/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Global player keyboard shortcuts ported from OpenTune web (useKeyboardShortcuts.ts).
 */

import { useEffect } from "react";
import type { AudioDeckState } from "../audio/useAudioDeck";

interface UsePlayerShortcutsOptions {
  deck: AudioDeckState;
  introActive: boolean;
  onToggleLyricsPanel: () => void;
  onToggleShortcutsHelp: () => void;
}

function isEditableElement(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  const tag = target.tagName;
  return (
    tag === "INPUT" ||
    tag === "TEXTAREA" ||
    tag === "SELECT" ||
    target.isContentEditable
  );
}

export function usePlayerShortcuts({
  deck,
  introActive,
  onToggleLyricsPanel,
  onToggleShortcutsHelp,
}: UsePlayerShortcutsOptions): void {
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (introActive || isEditableElement(e.target)) return;

      if (e.key === "?" || (e.key === "/" && e.shiftKey)) {
        e.preventDefault();
        onToggleShortcutsHelp();
        return;
      }

      if (e.code === "Space" && !e.metaKey && !e.ctrlKey && !e.altKey) {
        e.preventDefault();
        deck.togglePlay();
        return;
      }

      if (e.key === "ArrowLeft") {
        e.preventDefault();
        if (e.shiftKey || e.metaKey || e.ctrlKey) {
          deck.prevTrack();
        } else {
          deck.seekTo(Math.max(0, deck.currentTimeSec - 10));
        }
        return;
      }

      if (e.key === "ArrowRight") {
        e.preventDefault();
        if (e.shiftKey || e.metaKey || e.ctrlKey) {
          deck.nextTrack();
        } else {
          deck.seekTo(Math.min(deck.durationSec, deck.currentTimeSec + 10));
        }
        return;
      }

      if (e.key === "ArrowUp" && !e.metaKey && !e.ctrlKey) {
        e.preventDefault();
        deck.setVolume(Math.min(1, deck.volume + 0.1));
        return;
      }

      if (e.key === "ArrowDown" && !e.metaKey && !e.ctrlKey) {
        e.preventDefault();
        deck.setVolume(Math.max(0, deck.volume - 0.1));
        return;
      }

      const lower = e.key.toLowerCase();
      if (e.metaKey || e.ctrlKey || e.altKey) return;

      if (lower === "m") {
        e.preventDefault();
        deck.toggleMute();
      } else if (lower === "s") {
        e.preventDefault();
        deck.toggleShuffle();
      } else if (lower === "r") {
        e.preventDefault();
        deck.toggleRepeat();
      } else if (lower === "l") {
        e.preventDefault();
        onToggleLyricsPanel();
      }
    };

    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [deck, introActive, onToggleLyricsPanel, onToggleShortcutsHelp]);
}
