/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { evictAmbientTone } from "../utils/extractAmbientTones";
import { DspChain, type EqSettings } from "./dspChain";
import { LocalAudioSource } from "./localAudioSource";
import {
  buildUserLocalTrack,
  isSupportedAudioFile,
} from "./parseLocalAudioFile";
import { DEMO_TRACKS, type DemoTrack } from "./tracksCatalog";
import { playTactileClick } from "./uiClickSynth";
import { WarmSynthEngine } from "./warmSynthEngine";

export type AudioSourceMode = "local" | "synth";

export const MAX_USER_TRACKS = 5;

export interface AddUserTracksResult {
  addedCount: number;
  skippedLimit: number;
  skippedUnsupported: number;
}

export interface AudioDeckState {
  tracks: readonly DemoTrack[];
  userTrackCount: number;
  maxUserTracks: number;
  activeIndex: number;
  activeTrack: DemoTrack;
  isPlaying: boolean;
  isLoading: boolean;
  playbackError: string | null;
  sourceMode: AudioSourceMode;
  currentTimeSec: number;
  durationSec: number;
  activeLyricIndex: number;
  eq: EqSettings;
  volume: number;
  muted: boolean;
  crossfeed: boolean;
  crossfade: boolean;
  shuffle: boolean;
  repeatOne: boolean;
  uiClicks: boolean;
  analyser: AnalyserNode | null;
  togglePlay: () => void;
  retryTrack: () => void;
  selectTrack: (index: number) => void;
  nextTrack: () => void;
  prevTrack: () => void;
  seekTo: (timeSec: number) => void;
  setEqBand: (band: keyof EqSettings, value: number) => void;
  resetEq: () => void;
  setVolume: (volume: number) => void;
  toggleMute: () => void;
  toggleCrossfeed: () => void;
  toggleCrossfade: () => void;
  toggleShuffle: () => void;
  toggleRepeat: () => void;
  toggleUiClicks: () => void;
  triggerClick: (pitch?: number) => void;
  addUserTracks: (files: FileList | File[]) => Promise<AddUserTracksResult>;
  removeUserTrack: (trackId: string) => void;
}

const DEFAULT_EQ: EqSettings = { bassDb: 0, midDb: 0, trebleDb: 0 };
const CROSSFADE_LEAD_SEC = 1.1;

function revokeTrackObjectUrls(track: DemoTrack): void {
  if (!track.revokeUrls) return;
  for (const url of track.revokeUrls) {
    try {
      URL.revokeObjectURL(url);
    } catch {
      // Ignore already-revoked URLs
    }
  }
}

export function useAudioDeck(): AudioDeckState {
  const [tracks, setTracks] = useState<readonly DemoTrack[]>(() => DEMO_TRACKS);
  const [activeIndex, setActiveIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [playbackError, setPlaybackError] = useState<string | null>(null);
  const [sourceMode, setSourceMode] = useState<AudioSourceMode>("local");
  const [currentTimeSec, setCurrentTimeSec] = useState(0);
  const [durationSec, setDurationSec] = useState<number>(
    DEMO_TRACKS[0]?.loopDurationSec ?? 40
  );
  const [eq, setEq] = useState<EqSettings>(DEFAULT_EQ);
  const [volume, setVolumeState] = useState(1);
  const [muted, setMuted] = useState(false);
  const [crossfeed, setCrossfeed] = useState(false);
  const [crossfade, setCrossfade] = useState(true);
  const [shuffle, setShuffle] = useState(false);
  const [repeatOne, setRepeatOne] = useState(false);
  const [uiClicks, setUiClicks] = useState(true);
  const [analyser, setAnalyser] = useState<AnalyserNode | null>(null);

  const audioCtxRef = useRef<AudioContext | null>(null);
  const dspRef = useRef<DspChain | null>(null);
  const localRef = useRef<LocalAudioSource | null>(null);
  const synthRef = useRef<WarmSynthEngine | null>(null);
  const sourceModeRef = useRef<AudioSourceMode>("local");
  const playRequestIdRef = useRef(0);
  const autoAdvanceTimerRef = useRef<number | null>(null);
  const tracksRef = useRef<readonly DemoTrack[]>(tracks);
  const activeIndexRef = useRef(0);
  const isPlayingRef = useRef(false);
  const crossfadeRef = useRef(true);
  const shuffleRef = useRef(false);
  const repeatOneRef = useRef(false);

  tracksRef.current = tracks;
  activeIndexRef.current = activeIndex;
  isPlayingRef.current = isPlaying;
  crossfadeRef.current = crossfade;
  shuffleRef.current = shuffle;
  repeatOneRef.current = repeatOne;

  const activeTrack = tracks[activeIndex] ?? tracks[0];
  const userTrackCount = useMemo(
    () => tracks.filter((tr) => tr.isUserTrack).length,
    [tracks]
  );

  const clearAutoAdvanceTimer = useCallback(() => {
    if (autoAdvanceTimerRef.current !== null) {
      window.clearTimeout(autoAdvanceTimerRef.current);
      autoAdvanceTimerRef.current = null;
    }
  }, []);

  const ensureEngine = useCallback(() => {
    if (!audioCtxRef.current) {
      const AudioCtx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext: typeof AudioContext })
          .webkitAudioContext;
      const ctx = new AudioCtx();
      const dsp = new DspChain(ctx);
      dsp.setEq(eq);
      dsp.setCrossfeed(crossfeed);
      dsp.setVolume(muted ? 0 : volume);

      audioCtxRef.current = ctx;
      dspRef.current = dsp;
      localRef.current = new LocalAudioSource(ctx, dsp.input);
      synthRef.current = new WarmSynthEngine(ctx, dsp.input);
      setAnalyser(dsp.analyser);
    }

    if (audioCtxRef.current.state === "suspended") {
      void audioCtxRef.current.resume();
    }
  }, [crossfeed, eq, muted, volume]);

  const startPlaybackRef = useRef<
    (
      trackIndex: number,
      offsetSec: number,
      useCrossfade: boolean
    ) => Promise<void>
  >(async () => {});

  const scheduleAutoAdvance = useCallback(
    (trackIndex: number, offsetSec: number, totalDurationSec: number) => {
      clearAutoAdvanceTimer();
      const remainingSec = Math.max(
        0.5,
        totalDurationSec - offsetSec - CROSSFADE_LEAD_SEC
      );
      autoAdvanceTimerRef.current = window.setTimeout(() => {
        const list = tracksRef.current;
        if (list.length === 0) return;

        let nextIndex = Math.min(trackIndex, list.length - 1);
        if (!repeatOneRef.current) {
          if (shuffleRef.current && list.length > 1) {
            const candidates = list
              .map((_, i) => i)
              .filter((i) => i !== nextIndex);
            nextIndex =
              candidates[Math.floor(Math.random() * candidates.length)] ??
              (nextIndex + 1) % list.length;
          } else {
            nextIndex = (nextIndex + 1) % list.length;
          }
        }
        setActiveIndex(nextIndex);
        setCurrentTimeSec(0);
        void startPlaybackRef.current(nextIndex, 0, crossfadeRef.current);
      }, remainingSec * 1000);
    },
    [clearAutoAdvanceTimer]
  );

  const startPlayback = useCallback(
    async (
      trackIndex: number,
      offsetSec: number,
      useCrossfade: boolean
    ): Promise<void> => {
      const list = tracksRef.current;
      const track = list[trackIndex] ?? list[0];
      if (!track) return;

      ensureEngine();
      clearAutoAdvanceTimer();
      const requestId = ++playRequestIdRef.current;
      setPlaybackError(null);
      setIsLoading(true);

      const local = localRef.current;
      const synth = synthRef.current;
      if (!local || !synth) {
        setIsLoading(false);
        return;
      }

      const loadedLocal = await local.playTrack(track, offsetSec, useCrossfade);

      if (requestId !== playRequestIdRef.current) {
        return;
      }

      let resolvedDuration = track.loopDurationSec;

      if (loadedLocal) {
        synth.stop();
        sourceModeRef.current = "local";
        setSourceMode("local");
        resolvedDuration = local.getDuration();
        setDurationSec(resolvedDuration);
      } else if (track.disableSynthFallback) {
        local.stop(0.12);
        synth.stop();
        sourceModeRef.current = "local";
        setSourceMode("local");
        setIsLoading(false);
        setIsPlaying(false);
        setPlaybackError(
          `Authorized preview audio unavailable for "${track.title}". Check your network connection and retry, or add a local audio file.`
        );
        return;
      } else {
        local.stop(0.12);
        synth.start(track, offsetSec, useCrossfade);
        sourceModeRef.current = "synth";
        setSourceMode("synth");
        resolvedDuration = track.loopDurationSec;
        setDurationSec(resolvedDuration);
      }

      setIsLoading(false);
      setIsPlaying(true);
      scheduleAutoAdvance(trackIndex, offsetSec, resolvedDuration);
    },
    [clearAutoAdvanceTimer, ensureEngine, scheduleAutoAdvance]
  );

  startPlaybackRef.current = startPlayback;

  const triggerClick = useCallback(
    (pitch = 1) => {
      playTactileClick(uiClicks, pitch);
    },
    [uiClicks]
  );

  const togglePlay = useCallback(() => {
    triggerClick(isPlaying ? 0.85 : 1.15);
    if (isPlaying) {
      playRequestIdRef.current++;
      clearAutoAdvanceTimer();
      const t =
        sourceModeRef.current === "local"
          ? (localRef.current?.pause() ?? currentTimeSec)
          : (synthRef.current?.pause() ?? currentTimeSec);
      setCurrentTimeSec(t);
      setIsPlaying(false);
      setIsLoading(false);
    } else {
      void startPlayback(activeIndexRef.current, currentTimeSec, false);
    }
  }, [clearAutoAdvanceTimer, currentTimeSec, isPlaying, startPlayback, triggerClick]);

  const selectTrack = useCallback(
    (index: number) => {
      const list = tracksRef.current;
      if (list.length === 0) return;

      const normalized = ((index % list.length) + list.length) % list.length;
      triggerClick(1.05);
      clearAutoAdvanceTimer();
      setPlaybackError(null);
      setActiveIndex(normalized);
      setCurrentTimeSec(0);
      const next = list[normalized];
      setDurationSec(next.loopDurationSec);

      if (isPlayingRef.current) {
        void startPlayback(normalized, 0, crossfadeRef.current);
      } else {
        localRef.current?.stop(0.06);
        synthRef.current?.stop();
      }
    },
    [clearAutoAdvanceTimer, startPlayback, triggerClick]
  );

  const retryTrack = useCallback(() => {
    triggerClick(1.08);
    setPlaybackError(null);
    void startPlayback(activeIndexRef.current, currentTimeSec, false);
  }, [currentTimeSec, startPlayback, triggerClick]);

  const nextTrack = useCallback(() => {
    const list = tracksRef.current;
    if (shuffleRef.current && list.length > 1) {
      const current = activeIndexRef.current;
      const candidates = list.map((_, i) => i).filter((i) => i !== current);
      const picked =
        candidates[Math.floor(Math.random() * candidates.length)] ??
        current + 1;
      selectTrack(picked);
      return;
    }
    selectTrack(activeIndexRef.current + 1);
  }, [selectTrack]);

  const prevTrack = useCallback(() => {
    selectTrack(activeIndexRef.current - 1);
  }, [selectTrack]);

  const addUserTracks = useCallback(
    async (filesInput: FileList | File[]): Promise<AddUserTracksResult> => {
      const fileArray = Array.from(filesInput);
      const currentList = tracksRef.current;
      const existingUserCount = currentList.filter((tr) => tr.isUserTrack).length;
      const remainingSlots = Math.max(0, MAX_USER_TRACKS - existingUserCount);

      let skippedUnsupported = 0;
      const validFiles: File[] = [];
      for (const file of fileArray) {
        if (isSupportedAudioFile(file)) {
          validFiles.push(file);
        } else {
          skippedUnsupported++;
        }
      }

      const filesToLoad = validFiles.slice(0, remainingSlots);
      const skippedLimit = Math.max(0, validFiles.length - filesToLoad.length);

      if (filesToLoad.length === 0) {
        return { addedCount: 0, skippedLimit, skippedUnsupported };
      }

      const createdTracks = await Promise.all(
        filesToLoad.map((file) => buildUserLocalTrack(file))
      );

      // Re-check latest list after async tag extraction in case another call raced
      const latestList = tracksRef.current;
      const latestUserCount = latestList.filter((tr) => tr.isUserTrack).length;
      const allowedCount = Math.max(0, MAX_USER_TRACKS - latestUserCount);
      const accepted = createdTracks.slice(0, allowedCount);
      const rejected = createdTracks.slice(allowedCount);
      for (const extra of rejected) {
        revokeTrackObjectUrls(extra);
      }

      if (accepted.length === 0) {
        return {
          addedCount: 0,
          skippedLimit: skippedLimit + createdTracks.length,
          skippedUnsupported,
        };
      }

      const firstAddedIndex = latestList.length;
      const nextList = [...latestList, ...accepted];
      tracksRef.current = nextList;
      setTracks(nextList);

      triggerClick(1.12);
      clearAutoAdvanceTimer();
      setActiveIndex(firstAddedIndex);
      activeIndexRef.current = firstAddedIndex;
      setCurrentTimeSec(0);
      setDurationSec(accepted[0].loopDurationSec);

      // Immediately start the first newly added track with smooth Dual-Deck crossfade
      void startPlayback(firstAddedIndex, 0, crossfadeRef.current);

      return {
        addedCount: accepted.length,
        skippedLimit: skippedLimit + rejected.length,
        skippedUnsupported,
      };
    },
    [clearAutoAdvanceTimer, startPlayback, triggerClick]
  );

  const removeUserTrack = useCallback(
    (trackId: string) => {
      const currentList = tracksRef.current;
      const removeIdx = currentList.findIndex(
        (tr) => tr.id === trackId && tr.isUserTrack
      );
      if (removeIdx < 0) return;

      const removed = currentList[removeIdx];
      const nextList = currentList.filter((tr) => tr.id !== trackId);
      if (nextList.length === 0) return;

      triggerClick(0.92);
      tracksRef.current = nextList;
      setTracks(nextList);

      // Free browser object URLs, decoded AudioBuffer, and ambient tone cache
      localRef.current?.evictTrack(trackId);
      evictAmbientTone(removed.coverUrl);
      revokeTrackObjectUrls(removed);

      const currentIdx = activeIndexRef.current;
      if (removeIdx < currentIdx) {
        const shifted = currentIdx - 1;
        activeIndexRef.current = shifted;
        setActiveIndex(shifted);
      } else if (removeIdx === currentIdx) {
        playRequestIdRef.current++;
        clearAutoAdvanceTimer();
        const wasPlaying = isPlayingRef.current;
        const fallbackIdx = Math.min(removeIdx, nextList.length - 1);
        activeIndexRef.current = fallbackIdx;
        setActiveIndex(fallbackIdx);
        setCurrentTimeSec(0);
        setDurationSec(nextList[fallbackIdx].loopDurationSec);

        if (wasPlaying) {
          void startPlayback(fallbackIdx, 0, crossfadeRef.current);
        } else {
          localRef.current?.stop(0.06);
          synthRef.current?.stop();
          setIsPlaying(false);
          setIsLoading(false);
        }
      }
    },
    [clearAutoAdvanceTimer, startPlayback, triggerClick]
  );

  const seekTo = useCallback(
    (timeSec: number) => {
      triggerClick(1.1);
      const clamped = Math.max(0, Math.min(durationSec - 0.3, timeSec));
      setCurrentTimeSec(clamped);

      if (isPlaying) {
        if (sourceModeRef.current === "local") {
          localRef.current?.seek(clamped);
        } else {
          synthRef.current?.seek(clamped);
        }
        scheduleAutoAdvance(activeIndexRef.current, clamped, durationSec);
      } else {
        void startPlayback(activeIndexRef.current, clamped, false);
      }
    },
    [durationSec, isPlaying, scheduleAutoAdvance, startPlayback, triggerClick]
  );

  const setEqBand = useCallback((band: keyof EqSettings, value: number) => {
    setEq((prev) => {
      const next = { ...prev, [band]: value };
      dspRef.current?.setEq(next);
      return next;
    });
  }, []);

  const resetEq = useCallback(() => {
    triggerClick(0.95);
    setEq(DEFAULT_EQ);
    dspRef.current?.setEq(DEFAULT_EQ);
  }, [triggerClick]);

  const setVolume = useCallback((nextVolume: number) => {
    const clamped = Math.max(0, Math.min(1, nextVolume));
    setVolumeState(clamped);
    if (clamped > 0) setMuted(false);
    dspRef.current?.setVolume(clamped);
  }, []);

  const toggleMute = useCallback(() => {
    triggerClick(1.04);
    setMuted((prev) => {
      const next = !prev;
      dspRef.current?.setVolume(next ? 0 : volume);
      return next;
    });
  }, [triggerClick, volume]);

  const toggleCrossfeed = useCallback(() => {
    triggerClick(1.12);
    setCrossfeed((prev) => {
      const next = !prev;
      dspRef.current?.setCrossfeed(next);
      return next;
    });
  }, [triggerClick]);

  const toggleCrossfade = useCallback(() => {
    triggerClick(1.08);
    setCrossfade((prev) => !prev);
  }, [triggerClick]);

  const toggleShuffle = useCallback(() => {
    triggerClick(1.06);
    setShuffle((prev) => !prev);
  }, [triggerClick]);

  const toggleRepeat = useCallback(() => {
    triggerClick(1.06);
    setRepeatOne((prev) => !prev);
  }, [triggerClick]);

  const toggleUiClicks = useCallback(() => {
    setUiClicks((prev) => {
      const next = !prev;
      if (next) playTactileClick(true, 1.2);
      return next;
    });
  }, []);

  // Poll playhead smoothly only while playing
  useEffect(() => {
    if (!isPlaying) return;
    let rafId = 0;

    const tick = () => {
      const t =
        sourceModeRef.current === "local"
          ? (localRef.current?.getCurrentTime() ?? 0)
          : (synthRef.current?.getCurrentTime() ?? 0);
      setCurrentTimeSec(t);
      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => window.cancelAnimationFrame(rafId);
  }, [isPlaying]);

  // Revoke all temporary user Object URLs and dispose Web Audio on unmount
  useEffect(() => {
    return () => {
      clearAutoAdvanceTimer();
      localRef.current?.stop(0.02);
      synthRef.current?.stop();
      dspRef.current?.dispose();
      void audioCtxRef.current?.close();
      for (const tr of tracksRef.current) {
        if (tr.isUserTrack) {
          evictAmbientTone(tr.coverUrl);
          revokeTrackObjectUrls(tr);
        }
      }
    };
  }, [clearAutoAdvanceTimer]);

  const activeLyricIndex = useMemo(() => {
    const lines = activeTrack.lyrics;
    let current = 0;
    for (let i = 0; i < lines.length; i++) {
      if (currentTimeSec >= lines[i].timeSec) {
        current = i;
      } else {
        break;
      }
    }
    return current;
  }, [activeTrack.lyrics, currentTimeSec]);

  return {
    tracks,
    userTrackCount,
    maxUserTracks: MAX_USER_TRACKS,
    activeIndex,
    activeTrack,
    isPlaying,
    isLoading,
    playbackError,
    sourceMode,
    currentTimeSec,
    durationSec,
    activeLyricIndex,
    eq,
    volume,
    muted,
    crossfeed,
    crossfade,
    shuffle,
    repeatOne,
    uiClicks,
    analyser,
    togglePlay,
    retryTrack,
    selectTrack,
    nextTrack,
    prevTrack,
    seekTo,
    setEqBand,
    resetEq,
    setVolume,
    toggleMute,
    toggleCrossfeed,
    toggleCrossfade,
    toggleShuffle,
    toggleRepeat,
    toggleUiClicks,
    triggerClick,
    addUserTracks,
    removeUserTrack,
  };
}
