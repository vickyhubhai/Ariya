/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Sleep timer hook inspired by OpenTune web (sleepTimer.ts):
 * supports timed countdowns (5/15/30/60 min) and "end of track".
 */

import { useCallback, useEffect, useRef, useState } from "react";

export type SleepTimerMode = "off" | "timed" | "end_of_track";

export interface SleepTimerState {
  mode: SleepTimerMode;
  remainingSec: number;
  label: string | null;
  setMinutes: (minutes: number) => void;
  setEndOfTrack: () => void;
  cancel: () => void;
}

function formatRemaining(sec: number): string {
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, "0")}`;
}

export function useSleepTimer(
  activeTrackId: string,
  isPlaying: boolean,
  onPause: () => void
): SleepTimerState {
  const [mode, setMode] = useState<SleepTimerMode>("off");
  const [endsAtMs, setEndsAtMs] = useState<number | null>(null);
  const [remainingSec, setRemainingSec] = useState(0);
  const armedTrackIdRef = useRef<string>(activeTrackId);
  const onPauseRef = useRef(onPause);
  onPauseRef.current = onPause;

  const cancel = useCallback(() => {
    setMode("off");
    setEndsAtMs(null);
    setRemainingSec(0);
  }, []);

  const setMinutes = useCallback((minutes: number) => {
    if (minutes <= 0) {
      cancel();
      return;
    }
    const target = Date.now() + minutes * 60_000;
    setMode("timed");
    setEndsAtMs(target);
    setRemainingSec(minutes * 60);
  }, [cancel]);

  const setEndOfTrack = useCallback(() => {
    armedTrackIdRef.current = activeTrackId;
    setMode("end_of_track");
    setEndsAtMs(null);
    setRemainingSec(0);
  }, [activeTrackId]);

  // Trigger pause when timed countdown reaches zero
  useEffect(() => {
    if (mode !== "timed" || endsAtMs === null) return;
    const tick = () => {
      const left = Math.max(0, Math.ceil((endsAtMs - Date.now()) / 1000));
      setRemainingSec(left);
      if (left <= 0) {
        cancel();
        onPauseRef.current();
      }
    };
    tick();
    const id = window.setInterval(tick, 1000);
    return () => window.clearInterval(id);
  }, [cancel, endsAtMs, mode]);

  // Trigger pause when track changes under end_of_track mode
  useEffect(() => {
    if (mode !== "end_of_track") {
      armedTrackIdRef.current = activeTrackId;
      return;
    }
    if (activeTrackId !== armedTrackIdRef.current) {
      cancel();
      if (isPlaying) {
        onPauseRef.current();
      }
    }
  }, [activeTrackId, cancel, isPlaying, mode]);

  const label =
    mode === "timed"
      ? formatRemaining(remainingSec)
      : mode === "end_of_track"
        ? "End"
        : null;

  return {
    mode,
    remainingSec,
    label,
    setMinutes,
    setEndOfTrack,
    cancel,
  };
}
