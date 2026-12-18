/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useState } from "react";
import {
  EMPTY_PARSED_LYRICS,
  getCachedTtmlLyrics,
  loadTtmlLyrics,
  type ParsedLyricLine,
  type ParsedTtmlLyrics,
} from "../../audio/parseTtmlLyrics";

/**
 * Loads and caches real TTML lyrics for a track.
 * Tracks without a `ttmlUrl` (or local user sandbox files) return an empty
 * `timingMode: "none"` result with zero fake placeholder stubs.
 */
export function useTrackLyrics(
  ttmlUrl?: string,
  isUserTrack = false
): ParsedTtmlLyrics {
  const [resolved, setResolved] = useState<ParsedTtmlLyrics>(() => {
    if (isUserTrack || !ttmlUrl) return EMPTY_PARSED_LYRICS;
    return getCachedTtmlLyrics(ttmlUrl) ?? EMPTY_PARSED_LYRICS;
  });

  useEffect(() => {
    if (isUserTrack || !ttmlUrl) {
      setResolved(EMPTY_PARSED_LYRICS);
      return;
    }

    const cached = getCachedTtmlLyrics(ttmlUrl);
    if (cached) {
      setResolved(cached);
      return;
    }

    let cancelled = false;
    void loadTtmlLyrics(ttmlUrl).then((parsed) => {
      if (!cancelled) {
        setResolved(parsed);
      }
    });

    return () => {
      cancelled = true;
    };
  }, [isUserTrack, ttmlUrl]);

  return resolved;
}

/**
 * Finds the currently active lyric line index for `currentTimeSec`, or -1 before vocals enter.
 */
export function findActiveLyricIndex(
  lines: readonly ParsedLyricLine[],
  currentTimeSec: number
): number {
  if (lines.length === 0) return -1;
  if (currentTimeSec < lines[0].timeSec) return -1;

  let idx = 0;
  for (let i = 0; i < lines.length; i++) {
    if (currentTimeSec >= lines[i].timeSec) {
      idx = i;
    } else {
      break;
    }
  }
  return idx;
}

/**
 * Splits the active line into sung vs remaining text for the compact single-line
 * mobile inline lyric preview:
 * - Word-sync: splits accurately by TTML `<span>` timestamps.
 * - Line-sync: returns the entire line highlighted without fake word-sweeping.
 */
export function getInlineLyricSplit(
  lyrics: ParsedTtmlLyrics,
  currentTimeSec: number
): { sungText: string; remainingText: string } | null {
  if (lyrics.timingMode === "none" || lyrics.lines.length === 0) return null;

  const idx = findActiveLyricIndex(lyrics.lines, currentTimeSec);
  const line = idx >= 0 ? lyrics.lines[idx] : lyrics.lines[0];
  if (!line) return null;

  if (line.timingMode === "line" || line.wordGroups.length === 0) {
    return {
      sungText: line.text,
      remainingText: "",
    };
  }

  const sungWords: string[] = [];
  const remainingWords: string[] = [];

  for (const group of line.wordGroups) {
    const wordText = group.segments.map((s) => s.text).join("");
    const groupStart = group.segments[0]?.startSec ?? line.timeSec;
    if (currentTimeSec >= groupStart) {
      sungWords.push(wordText);
    } else {
      remainingWords.push(wordText);
    }
  }

  if (sungWords.length === 0 && remainingWords.length > 0) {
    sungWords.push(remainingWords.shift()!);
  }

  return {
    sungText: sungWords.join(" "),
    remainingText: remainingWords.join(" "),
  };
}
