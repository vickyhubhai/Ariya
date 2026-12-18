/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import type { LyricLineAlign, LyricWordGroup, ParsedLyricLine } from "./parseTtmlLyrics";

export interface YumaCubicBezier {
  readonly x1: number;
  readonly y1: number;
  readonly x2: number;
  readonly y2: number;
}

export interface TimingTokens {
  readonly richsyncOffsetMs: number;
  readonly lineOffsetMs: number;
  readonly scrollOffsetMs: number;
  readonly earlyScrollMs: number;
  readonly endingThresholdMs: number;
  readonly timeJumpMs: number;
  readonly swipeLeadRatio: number;
  readonly swipeDurationRatio: number;
  readonly swipeStart: readonly [number, number];
  readonly swipeEnd: readonly [number, number];
  readonly glowRatio: number;
  readonly glowMinSec: number;
  readonly exitFadeSec: number;
  readonly lineFadeSec: number;
  readonly lineStaggerSec: number;
  readonly userScrollResumeSec: number;
  readonly minInstrumentalGapMs: number;
  readonly instrumentalCollapseLeadSec: number;
  readonly instrumentalDotFadeInSec: number;
  readonly lineEndTailSec: number;
  readonly driftSnapThresholdMs: number;
  readonly driftCorrectionFactor: number;
}

export interface LetterWaveTokens {
  readonly enabled: boolean;
  readonly crestEm: number;
  readonly settleEm: number;
  readonly secs: number;
  readonly emphasis: number;
  readonly longWordSecs: number;
  readonly crestFraction: number;
  readonly restScale: number;
}

export interface WobbleTokens {
  readonly enabled: boolean;
  readonly secs: number;
  readonly peakTranslateEm: number;
  readonly peakScaleX: number;
}

export interface MotionTokens {
  readonly ease: YumaCubicBezier;
  readonly easeIn: YumaCubicBezier;
  readonly easeOut: YumaCubicBezier;
  readonly easeInOut: YumaCubicBezier;
  readonly scrollEase: YumaCubicBezier;
  readonly restScale: number;
  readonly activeScale: number;
  readonly scaleSecs: number;
  readonly opacityTransitionSecs: number;
  readonly blurTransitionSecs: number;
  readonly scrollBaseSecs: number;
  readonly letterWave: LetterWaveTokens;
  readonly wobble: WobbleTokens;
}

export interface LineDistanceStyle {
  readonly alpha: number;
  readonly blurFraction: number;
}

export interface VisualTokens {
  readonly anchorRatio: number;
  readonly dimAlpha: number;
  readonly activeAlpha: number;
  readonly glowAlpha: number;
  readonly longGlowAlpha: number;
  readonly glowRemRatio: number;
  readonly glowInvisibleAlpha: number;
  readonly lineHeightMultiplier: number;
  readonly baseFontSizePx: number;
  readonly lineVerticalPaddingEm: number;
  readonly maxBlurRadiusPx: number;
  readonly instrumentalDotFloatEm: number;
  readonly instrumentalDotWavePeriodSec: number;
  readonly instrumentalDotPhaseOffsetRad: number;
  readonly instrumentalDotPulseScale: number;
  readonly instrumentalCollapseDropEm: number;
  readonly instrumentalDotSizeEm: number;
  readonly instrumentalDotGapEm: number;
  readonly topEdgeFadePx: number;
  readonly bottomEdgeFadePx: number;
  readonly past: readonly LineDistanceStyle[];
  readonly upcoming: readonly LineDistanceStyle[];
}

export interface YumaLyricsTokens {
  readonly timing: TimingTokens;
  readonly motion: MotionTokens;
  readonly visual: VisualTokens;
}

export const YUMA_LYRICS_TOKENS: YumaLyricsTokens = {
  timing: {
    richsyncOffsetMs: 150,
    lineOffsetMs: 115,
    scrollOffsetMs: 500,
    earlyScrollMs: 540,
    endingThresholdMs: 500,
    timeJumpMs: 500,
    swipeLeadRatio: 0.1,
    swipeDurationRatio: 1.6,
    swipeStart: [-0.2, 1.4],
    swipeEnd: [-0.1, 1.5],
    glowRatio: 1.2,
    glowMinSec: 1.2,
    exitFadeSec: 0.5,
    lineFadeSec: 0.33,
    lineStaggerSec: 0.05,
    userScrollResumeSec: 25,
    minInstrumentalGapMs: 5000,
    instrumentalCollapseLeadSec: 0.25,
    instrumentalDotFadeInSec: 0.15,
    lineEndTailSec: 0.05,
    driftSnapThresholdMs: 250,
    driftCorrectionFactor: 0.5,
  },
  motion: {
    ease: { x1: 0.25, y1: 0.1, x2: 0.25, y2: 1.0 },
    easeIn: { x1: 0.42, y1: 0.0, x2: 1.0, y2: 1.0 },
    easeOut: { x1: 0.0, y1: 0.0, x2: 0.58, y2: 1.0 },
    easeInOut: { x1: 0.42, y1: 0.0, x2: 0.58, y2: 1.0 },
    scrollEase: { x1: 0.86, y1: 0.0, x2: 0.2, y2: 1.0 },
    restScale: 0.95,
    activeScale: 1.0,
    scaleSecs: 0.166,
    opacityTransitionSecs: 0.2,
    blurTransitionSecs: 0.2,
    scrollBaseSecs: 0.75,
    letterWave: {
      enabled: true,
      crestEm: 0.05,
      settleEm: 0.02,
      secs: 0.9,
      emphasis: 1.11,
      longWordSecs: 1.5,
      crestFraction: 0.4,
      restScale: 1.0,
    },
    wobble: {
      enabled: true,
      secs: 1.0,
      peakTranslateEm: 0.05,
      peakScaleX: 1.025,
    },
  },
  visual: {
    anchorRatio: 0.37,
    dimAlpha: 0.3,
    activeAlpha: 1.0,
    glowAlpha: 0.5,
    longGlowAlpha: 0.5,
    glowRemRatio: 0.8 / 3.0,
    glowInvisibleAlpha: 0.5 / 255,
    lineHeightMultiplier: 1.333,
    baseFontSizePx: 26,
    lineVerticalPaddingEm: 0.28,
    maxBlurRadiusPx: 4,
    instrumentalDotFloatEm: 0.06,
    instrumentalDotWavePeriodSec: 1.8,
    instrumentalDotPhaseOffsetRad: 1.0,
    instrumentalDotPulseScale: 0.12,
    instrumentalCollapseDropEm: 0.35,
    instrumentalDotSizeEm: 0.38,
    instrumentalDotGapEm: 0.22,
    topEdgeFadePx: 40,
    bottomEdgeFadePx: 56,
    past: [
      { alpha: 0.95, blurFraction: 0.35 },
      { alpha: 0.85, blurFraction: 0.67 },
      { alpha: 0.75, blurFraction: 1.0 },
    ],
    upcoming: [
      { alpha: 0.95, blurFraction: 0.35 },
      { alpha: 0.85, blurFraction: 0.67 },
      { alpha: 0.75, blurFraction: 1.0 },
    ],
  },
};

export interface YumaTimelineLine {
  readonly timeMs: number;
  readonly endTimeMs: number;
  readonly text: string;
  readonly timingMode: "word" | "line";
  readonly align: LyricLineAlign;
  readonly wordGroups: readonly LyricWordGroup[];
  readonly isInstrumental: boolean;
}

export interface LineSyncedPart {
  readonly text: string;
  readonly startSec: number;
  readonly isSpace: boolean;
}

export interface WordLook {
  readonly opacity: number;
  readonly start: number;
  readonly end: number;
  readonly glowRadiusPx: number;
  readonly glowAlpha: number;
}

export interface LetterWaveTiming {
  readonly delaySec: number;
  readonly durationSec: number;
}

export interface ScrollTriggerEval {
  readonly activeIndices: readonly number[];
  readonly shouldScroll: boolean;
}

function clamp(v: number, minVal: number, maxVal: number): number {
  return v < minVal ? minVal : v > maxVal ? maxVal : v;
}

export function lerpFloat(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

export function cubicBezierAt(bezier: YumaCubicBezier, x: number): number {
  if (x <= 0) return 0;
  if (x >= 1) return 1;

  const { x1, y1, x2, y2 } = bezier;

  const curve = (t: number, a: number, b: number): number => {
    const u = 1 - t;
    return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
  };

  const slope = (t: number, a: number, b: number): number => {
    const u = 1 - t;
    return 3 * u * u * a + 6 * u * t * (b - a) + 3 * t * t * (1 - b);
  };

  let t = x;
  for (let i = 0; i < 8; i++) {
    const err = curve(t, x1, x2) - x;
    if (Math.abs(err) < 1e-6) {
      return curve(t, y1, y2);
    }
    const d = slope(t, x1, x2);
    if (Math.abs(d) < 1e-6) break;
    t = clamp(t - err / d, 0, 1);
  }

  let lo = 0;
  let hi = 1;
  t = x;
  for (let i = 0; i < 40; i++) {
    const v = curve(t, x1, x2);
    if (Math.abs(v - x) < 1e-6) break;
    if (v < x) lo = t;
    else hi = t;
    t = (lo + hi) * 0.5;
  }
  return curve(t, y1, y2);
}

/**
 * Splits a Line-synced line into staggered word chunks matching YumaPlayer's
 * `buildLineSyncedParts(line, staggerSec = 0.05)`.
 */
export function buildLineSyncedParts(
  text: string,
  lineStartSec: number,
  staggerSec: number = YUMA_LYRICS_TOKENS.timing.lineStaggerSec
): LineSyncedPart[] {
  if (!text) return [];
  const chunks: Array<{ text: string; isSpace: boolean }> = [];
  for (const ch of text) {
    const isSpace = /\s/.test(ch);
    const last = chunks[chunks.length - 1];
    if (last && last.isSpace === isSpace) {
      last.text += ch;
    } else {
      chunks.push({ text: ch, isSpace });
    }
  }

  const out: LineSyncedPart[] = [];
  let wordIndex = 0;
  for (const chunk of chunks) {
    const startSec = lineStartSec + wordIndex * staggerSec;
    out.push({
      text: chunk.text,
      startSec,
      isSpace: chunk.isSpace,
    });
    if (!chunk.isSpace) {
      wordIndex++;
    }
  }
  return out;
}

export function glowRadius(
  elapsedSec: number,
  durSec: number,
  fromPx: number,
  ease: YumaCubicBezier
): number {
  if (elapsedSec < 0 || elapsedSec >= durSec || durSec <= 0) return 0;
  return fromPx * (1 - cubicBezierAt(ease, elapsedSec / durSec));
}

export function computeWordLook(
  wordStartSec: number,
  wordDurSec: number,
  isLineSynced: boolean,
  isLong: boolean,
  tSec: number,
  isLive: boolean,
  exitSinceWallSec: number | null,
  exitSongSec: number,
  glowFromPx: number,
  tokens: YumaLyricsTokens = YUMA_LYRICS_TOKENS
): WordLook {
  const { timing, motion, visual } = tokens;
  const glowAlpha = isLong ? visual.longGlowAlpha : visual.glowAlpha;
  const [swipeStartFrom, swipeStartTo] = timing.swipeStart;
  const [swipeEndFrom, swipeEndTo] = timing.swipeEnd;

  if (exitSinceWallSec !== null) {
    if (exitSongSec < wordStartSec) {
      return {
        opacity: 0,
        start: swipeStartFrom,
        end: swipeEndFrom,
        glowRadiusPx: 0,
        glowAlpha,
      };
    }
    const p = clamp(exitSinceWallSec / Math.max(timing.exitFadeSec, 0.01), 0, 1);
    const opacity = clamp(lerpFloat(1, 0, cubicBezierAt(motion.ease, p)), 0, 1);
    return {
      opacity,
      start: swipeStartTo,
      end: swipeEndTo,
      glowRadiusPx: 0,
      glowAlpha,
    };
  }

  if (!isLive) {
    return {
      opacity: 0,
      start: swipeStartFrom,
      end: swipeEndFrom,
      glowRadiusPx: 0,
      glowAlpha,
    };
  }

  const elapsed = tSec - wordStartSec;
  if (elapsed < 0) {
    return {
      opacity: 0,
      start: swipeStartFrom,
      end: swipeEndFrom,
      glowRadiusPx: 0,
      glowAlpha,
    };
  }

  const effectiveGlowFrom = glowAlpha < visual.glowInvisibleAlpha ? 0 : glowFromPx;

  if (isLineSynced) {
    const p = cubicBezierAt(
      motion.ease,
      elapsed / Math.max(timing.lineFadeSec, 0.01)
    );
    const glow = glowRadius(
      elapsed,
      timing.glowMinSec,
      effectiveGlowFrom,
      motion.ease
    );
    return {
      opacity: p,
      start: swipeStartTo,
      end: swipeEndTo,
      glowRadiusPx: glow,
      glowAlpha,
    };
  }

  const d = Math.max(wordDurSec, 0);
  const sd = d * timing.swipeDurationRatio;
  const p =
    sd <= 0
      ? 1
      : clamp((elapsed + d * timing.swipeLeadRatio) / sd, 0, 1);
  const glowDur = Math.max(d * timing.glowRatio, timing.glowMinSec);
  return {
    opacity: 1,
    start: lerpFloat(swipeStartFrom, swipeStartTo, p),
    end: lerpFloat(swipeEndFrom, swipeEndTo, p),
    glowRadiusPx: glowRadius(elapsed, glowDur, effectiveGlowFrom, motion.ease),
    glowAlpha,
  };
}

export function letterWaves(
  letterCount: number,
  wordDurSec: number,
  floatSec: number,
  timing: TimingTokens = YUMA_LYRICS_TOKENS.timing,
  crestFraction: number = YUMA_LYRICS_TOKENS.motion.letterWave.crestFraction
): LetterWaveTiming[] {
  if (letterCount <= 0) return [];
  const sd = wordDurSec * timing.swipeDurationRatio;
  const lead = wordDurSec * timing.swipeLeadRatio;
  const rise = floatSec * crestFraction;
  const [sf, st] = timing.swipeStart;
  const [ef, et] = timing.swipeEnd;

  const result: LetterWaveTiming[] = [];
  for (let i = 0; i < letterCount; i++) {
    if (sd <= 0) {
      result.push({ delaySec: 0, durationSec: floatSec });
    } else {
      const begin = clamp((sd * (i / letterCount - ef)) / (et - ef), 0, sd);
      const finish = clamp(
        (sd * ((i + 1) / letterCount - sf)) / (st - sf),
        0,
        sd
      );
      const dur = Math.max(finish - begin, 0.001);
      const touched = begin - lead;
      const lit = touched + dur;
      if (lit - rise > touched) {
        result.push({
          delaySec: touched,
          durationSec: (lit - touched) / crestFraction,
        });
      } else {
        result.push({
          delaySec: lit - rise,
          durationSec: floatSec,
        });
      }
    }
  }
  return result;
}

export function letterFloat(
  elapsedSec: number,
  wave: LetterWaveTiming,
  isLong: boolean,
  tokens: LetterWaveTokens = YUMA_LYRICS_TOKENS.motion.letterWave,
  easeInOut: YumaCubicBezier = YUMA_LYRICS_TOKENS.motion.easeInOut,
  easeOut: YumaCubicBezier = YUMA_LYRICS_TOKENS.motion.easeOut
): readonly [number, number] {
  const rawP = (elapsedSec - wave.delaySec) / Math.max(wave.durationSec, 0.001);
  if (rawP < 0) return [0, tokens.restScale];
  const p = Math.min(rawP, 1);
  const peak = isLong ? tokens.emphasis : 1;
  const crest = tokens.crestFraction;
  if (p < crest) {
    const k = cubicBezierAt(easeInOut, p / crest);
    return [tokens.crestEm * k, lerpFloat(tokens.restScale, peak, k)];
  }
  const k = cubicBezierAt(easeOut, (p - crest) / (1 - crest));
  return [
    lerpFloat(tokens.crestEm, tokens.settleEm, k),
    lerpFloat(peak, 1, k),
  ];
}

export function wobble(
  elapsedSec: number,
  tokens: WobbleTokens = YUMA_LYRICS_TOKENS.motion.wobble,
  ease: YumaCubicBezier = YUMA_LYRICS_TOKENS.motion.ease,
  easeInOut: YumaCubicBezier = YUMA_LYRICS_TOKENS.motion.easeInOut
): readonly [number, number] {
  const secs = tokens.secs;
  if (!tokens.enabled || elapsedSec < 0 || elapsedSec >= secs || secs <= 0) {
    return [0, 1];
  }
  const p = cubicBezierAt(ease, elapsedSec / secs);
  if (p < 0.125) {
    const k = p / 0.125;
    return [tokens.peakTranslateEm * k, lerpFloat(1, tokens.peakScaleX, k)];
  }
  if (p < 0.75) {
    const k = cubicBezierAt(easeInOut, (p - 0.125) / 0.625);
    return [
      lerpFloat(tokens.peakTranslateEm, 0, k),
      lerpFloat(tokens.peakScaleX, 1, k),
    ];
  }
  return [0, 1];
}

export function scrollDurationSec(
  relIndex: number,
  deltaPx: number,
  baseSecs: number = YUMA_LYRICS_TOKENS.motion.scrollBaseSecs
): number {
  const up = deltaPx < 0;
  const above = (relIndex < 0 && !up) || (relIndex > 0 && up);
  const i = Math.abs(relIndex);
  const baseMs = baseSecs * 1000;
  if (above) {
    return (baseMs + Math.min(i, 6) * 20) / 1000;
  }
  return (baseMs + Math.log(i + 2) * 80 + (i + 1) * 20) / 1000;
}

export function ladderStyle(
  table: readonly LineDistanceStyle[],
  distance: number
): LineDistanceStyle {
  if (table.length === 0) return { alpha: 1, blurFraction: 0 };
  const idx = Math.max(distance - 1, 0);
  return table[idx] ?? table[table.length - 1];
}

export function insertInstrumentalBreaks(
  parsedLines: readonly ParsedLyricLine[],
  minGapMs: number = YUMA_LYRICS_TOKENS.timing.minInstrumentalGapMs
): YumaTimelineLine[] {
  if (parsedLines.length === 0) return [];
  const baseLines: YumaTimelineLine[] = parsedLines.map((line) => ({
    timeMs: Math.round(line.timeSec * 1000),
    endTimeMs: Math.round(line.endSec * 1000),
    text: line.text,
    timingMode: line.timingMode,
    align: line.align,
    wordGroups: line.wordGroups,
    isInstrumental: false,
  }));

  if (minGapMs <= 0) return baseLines;

  const out: YumaTimelineLine[] = [];
  const first = baseLines[0];
  if (first.timeMs >= minGapMs) {
    out.push({
      timeMs: 0,
      endTimeMs: first.timeMs,
      text: "",
      timingMode: "line",
      align: first.align,
      wordGroups: [],
      isInstrumental: true,
    });
  }

  for (let i = 0; i < baseLines.length; i++) {
    const current = baseLines[i];
    out.push(current);
    const next = baseLines[i + 1];
    if (!next) continue;
    const gapMs = next.timeMs - current.endTimeMs;
    if (gapMs >= minGapMs) {
      out.push({
        timeMs: current.endTimeMs,
        endTimeMs: next.timeMs,
        text: "",
        timingMode: "line",
        align: next.align,
        wordGroups: [],
        isInstrumental: true,
      });
    }
  }

  return out;
}

export function evaluateScrollTrigger(
  lines: readonly YumaTimelineLine[],
  positionMs: number,
  lastScrollActive: readonly number[],
  timing: TimingTokens = YUMA_LYRICS_TOKENS.timing,
  jumped = false,
  exitedUserScroll = false,
  hasInitialScroll = true
): ScrollTriggerEval {
  if (lines.length === 0) return { activeIndices: [], shouldScroll: false };
  const scrollTimeMs = positionMs + timing.scrollOffsetMs;
  const active: number[] = [];
  let newLyric = jumped || exitedUserScroll || !hasInitialScroll;

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const nextStart = lines[i + 1]?.timeMs ?? Number.MAX_SAFE_INTEGER;
    if (
      scrollTimeMs >= line.timeMs - timing.earlyScrollMs &&
      (scrollTimeMs < nextStart || scrollTimeMs < line.endTimeMs)
    ) {
      active.push(i);
      if (!lastScrollActive.includes(i) && scrollTimeMs >= line.timeMs) {
        newLyric = true;
      }
    }
  }

  return { activeIndices: active, shouldScroll: newLyric };
}

export function computeActiveLinesScrollTop(
  lines: readonly YumaTimelineLine[],
  activeIndices: readonly number[],
  scrollTimeMs: number,
  lineTops: readonly number[],
  lineHeights: readonly number[],
  anchorOffsetPx: number,
  viewportHeightPx: number,
  maxScrollTop: number,
  endingThresholdMs: number = YUMA_LYRICS_TOKENS.timing.endingThresholdMs
): number {
  if (lines.length === 0 || lineTops.length === 0 || lineHeights.length === 0) {
    return 0;
  }
  const active = activeIndices.length === 0 ? [0] : activeIndices;
  const sung = active.filter(
    (idx, k) =>
      scrollTimeMs < lines[idx].endTimeMs - endingThresholdMs ||
      k === active.length - 1
  );

  let anchor = sung[0];
  for (let k = sung.length - 1; k >= 0; k--) {
    const idx = sung[k];
    if (lines[idx].timeMs <= scrollTimeMs && scrollTimeMs < lines[idx].endTimeMs) {
      anchor = idx;
      break;
    }
  }
  if (anchor === sung[0] && !(lines[anchor].timeMs <= scrollTimeMs && scrollTimeMs < lines[anchor].endTimeMs)) {
    for (let k = sung.length - 1; k >= 0; k--) {
      const idx = sung[k];
      if (lines[idx].timeMs <= scrollTimeMs) {
        anchor = idx;
        break;
      }
    }
  }

  const first = sung[0];
  const lastl = sung[sung.length - 1];
  let centreSum = 0;
  for (const idx of sung) {
    centreSum += lineTops[idx] + lineHeights[idx] * 0.5;
  }
  const centre = centreSum / sung.length;

  let top = centre - anchorOffsetPx;
  top = Math.max(top, lineTops[lastl] + lineHeights[lastl] - viewportHeightPx);
  top = Math.min(top, Math.min(lineTops[lastl], lineTops[first]));
  top = Math.max(top, lineTops[anchor] + lineHeights[anchor] - viewportHeightPx);
  top = Math.min(top, lineTops[anchor]);
  return clamp(top, 0, Math.max(0, maxScrollTop));
}
