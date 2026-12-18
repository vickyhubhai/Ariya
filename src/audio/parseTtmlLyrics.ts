/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export type LyricsTimingMode = "word" | "line" | "none";

export interface LyricSpanSegment {
  text: string;
  startSec: number;
  endSec: number;
  /** True when directly attached to the preceding syllable with no space (e.g. "Ano" + "ther"). */
  joinedWithPrev: boolean;
}

export interface LyricWordGroup {
  segments: readonly LyricSpanSegment[];
}

export type LyricLineAlign = "left" | "right" | "center";

export interface ParsedLyricLine {
  timeSec: number;
  endSec: number;
  text: string;
  timingMode: "word" | "line";
  align: LyricLineAlign;
  wordGroups: readonly LyricWordGroup[];
}

export interface ParsedTtmlLyrics {
  timingMode: LyricsTimingMode;
  lines: readonly ParsedLyricLine[];
}

export const EMPTY_PARSED_LYRICS: ParsedTtmlLyrics = {
  timingMode: "none",
  lines: [],
};

function decodeXmlEntities(raw: string): string {
  return raw
    .replace(/&#x([0-9a-fA-F]+);/g, (_, hex: string) => {
      const code = Number.parseInt(hex, 16);
      return Number.isFinite(code) ? String.fromCodePoint(code) : _;
    })
    .replace(/&#(\d+);/g, (_, dec: string) => {
      const code = Number.parseInt(dec, 10);
      return Number.isFinite(code) ? String.fromCodePoint(code) : _;
    })
    .replace(/&apos;/g, "'")
    .replace(/&quot;/g, '"')
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&amp;/g, "&");
}

/**
 * Parses TTML timestamps: HH:MM:SS.mmm, MM:SS.mmm, SS.mmm, 12.5s, 12500ms.
 */
export function parseTtmlTimestamp(raw?: string | null): number | null {
  if (!raw) return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;

  if (trimmed.endsWith("ms")) {
    const ms = Number.parseFloat(trimmed.slice(0, -2));
    return Number.isFinite(ms) ? ms / 1000 : null;
  }
  if (trimmed.endsWith("s")) {
    const s = Number.parseFloat(trimmed.slice(0, -1));
    return Number.isFinite(s) ? s : null;
  }

  const parts = trimmed.split(":");
  if (parts.length === 1) {
    const sec = Number.parseFloat(parts[0]);
    return Number.isFinite(sec) ? sec : null;
  }
  if (parts.length === 2) {
    const mins = Number.parseInt(parts[0], 10);
    const sec = Number.parseFloat(parts[1]);
    if (!Number.isFinite(mins) || !Number.isFinite(sec)) return null;
    return mins * 60 + sec;
  }
  if (parts.length === 3) {
    const hrs = Number.parseInt(parts[0], 10);
    const mins = Number.parseInt(parts[1], 10);
    const sec = Number.parseFloat(parts[2]);
    if (!Number.isFinite(hrs) || !Number.isFinite(mins) || !Number.isFinite(sec)) {
      return null;
    }
    return hrs * 3600 + mins * 60 + sec;
  }
  return null;
}

function readAttr(attrs: string, name: string): string | null {
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const re = new RegExp(`(?:^|\\s)${escaped}\\s*=\\s*["']([^"']*)["']`, "i");
  const match = re.exec(attrs);
  return match ? match[1] : null;
}

function resolveAgentAlign(agent?: string | null): LyricLineAlign {
  if (!agent) return "left";
  const lower = agent.trim().toLowerCase();
  if (lower === "v2" || lower === "voice2") return "right";
  if (lower === "v1000" || lower === "chorus" || lower === "all") return "center";
  return "left";
}

function stripTags(raw: string): string {
  return decodeXmlEntities(raw.replace(/<[^>]+>/g, ""))
    .replace(/\s+/g, " ")
    .trim();
}

/**
 * Resilient TTML parser with automatic Word-sync vs Line-sync detection.
 * - Reads `itunes:timing="Word" | "Line"` and verifies timed `<span>` children.
 * - Preserves syllable joins (no whitespace between adjacent `<span>` tags).
 * - Safely ignores incomplete trailing tags if a TTML file was truncated.
 */
export function parseTtmlLyrics(xmlText: string): ParsedTtmlLyrics {
  if (!xmlText || !xmlText.includes("<p")) {
    return EMPTY_PARSED_LYRICS;
  }

  const timingAttrMatch = /itunes:timing\s*=\s*["'](Word|Line)["']/i.exec(xmlText);
  const declaredTiming = timingAttrMatch
    ? (timingAttrMatch[1].toLowerCase() as "word" | "line")
    : null;

  const lines: ParsedLyricLine[] = [];
  let hasAnyWordSpans = false;

  // Match only complete <p ...>...</p> elements so truncated files never emit half-lines
  const pRegex = /<p\b([^>]*)>([\s\S]*?)<\/p>/gi;
  let pMatch: RegExpExecArray | null;

  while ((pMatch = pRegex.exec(xmlText)) !== null) {
    const pAttrs = pMatch[1] ?? "";
    const pInner = pMatch[2] ?? "";

    const pBegin = parseTtmlTimestamp(readAttr(pAttrs, "begin"));
    const pEnd = parseTtmlTimestamp(readAttr(pAttrs, "end"));
    const align = resolveAgentAlign(readAttr(pAttrs, "ttm:agent"));

    const spanRegex = /<span\b([^>]*)>([\s\S]*?)<\/span>/gi;
    const segments: LyricSpanSegment[] = [];
    let sMatch: RegExpExecArray | null;
    let lastSpanEndIndex = 0;

    while ((sMatch = spanRegex.exec(pInner)) !== null) {
      const sAttrs = sMatch[1] ?? "";
      const sText = decodeXmlEntities(sMatch[2] ?? "");
      const sBegin = parseTtmlTimestamp(readAttr(sAttrs, "begin"));
      const sEnd = parseTtmlTimestamp(readAttr(sAttrs, "end"));

      // Skip metadata-only spans (e.g. role="x-bg" wrappers without timing)
      if (sBegin === null || sEnd === null) continue;
      const cleanText = sText.trim();
      if (!cleanText) continue;

      const between = pInner.slice(lastSpanEndIndex, sMatch.index);
      const joinedWithPrev =
        segments.length > 0 && !/\s/.test(between) && !/^\s/.test(sText);

      segments.push({
        text: cleanText,
        startSec: sBegin,
        endSec: Math.max(sBegin + 0.04, sEnd),
        joinedWithPrev,
      });
      lastSpanEndIndex = sMatch.index + sMatch[0].length;
    }

    if (segments.length > 0) {
      hasAnyWordSpans = true;
      const wordGroups: LyricWordGroup[] = [];
      let currentGroup: LyricSpanSegment[] = [];

      for (const seg of segments) {
        if (!seg.joinedWithPrev && currentGroup.length > 0) {
          wordGroups.push({ segments: currentGroup });
          currentGroup = [];
        }
        currentGroup.push(seg);
      }
      if (currentGroup.length > 0) {
        wordGroups.push({ segments: currentGroup });
      }

      const fullText = wordGroups
        .map((g) => g.segments.map((s) => s.text).join(""))
        .join(" ");

      const firstSpanStart = segments[0].startSec;
      const lastSpanEnd = segments[segments.length - 1].endSec;
      const lineStart =
        pBegin !== null ? Math.min(pBegin, firstSpanStart) : firstSpanStart;
      const lineEnd =
        pEnd !== null ? Math.max(pEnd, lastSpanEnd) : lastSpanEnd;

      lines.push({
        timeSec: lineStart,
        endSec: Math.max(lineStart + 0.2, lineEnd),
        text: fullText,
        timingMode: "word",
        align,
        wordGroups,
      });
      continue;
    }

    // Line-synced <p> (no timed <span> children)
    const plainText = stripTags(pInner);
    if (!plainText || pBegin === null) continue;

    lines.push({
      timeSec: pBegin,
      endSec: pEnd !== null ? Math.max(pBegin + 0.3, pEnd) : pBegin + 3.0,
      text: plainText,
      timingMode: "line",
      align,
      wordGroups: [],
    });
  }

  if (lines.length === 0) {
    return EMPTY_PARSED_LYRICS;
  }

  lines.sort((a, b) => a.timeSec - b.timeSec);

  const timingMode: LyricsTimingMode = hasAnyWordSpans
    ? "word"
    : declaredTiming ?? "line";

  return { timingMode, lines };
}

const ttmlCache = new Map<string, ParsedTtmlLyrics>();
const inflightRequests = new Map<string, Promise<ParsedTtmlLyrics>>();

export function getCachedTtmlLyrics(url?: string): ParsedTtmlLyrics | null {
  if (!url) return null;
  return ttmlCache.get(url) ?? null;
}

export async function loadTtmlLyrics(url?: string): Promise<ParsedTtmlLyrics> {
  if (!url) return EMPTY_PARSED_LYRICS;

  const cached = ttmlCache.get(url);
  if (cached) return cached;

  const inflight = inflightRequests.get(url);
  if (inflight) return inflight;

  const req = fetch(url)
    .then(async (res) => {
      if (!res.ok) return EMPTY_PARSED_LYRICS;
      const text = await res.text();
      const parsed = parseTtmlLyrics(text);
      ttmlCache.set(url, parsed);
      return parsed;
    })
    .catch(() => EMPTY_PARSED_LYRICS)
    .finally(() => {
      inflightRequests.delete(url);
    });

  inflightRequests.set(url, req);
  return req;
}
