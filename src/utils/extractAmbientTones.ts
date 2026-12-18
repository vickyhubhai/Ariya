/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export interface RgbTuple {
  r: number;
  g: number;
  b: number;
}

export interface AmbientToneSet {
  seamLeft: RgbTuple;
  seamRight: RgbTuple;
  deep: RgbTuple;
  accent: RgbTuple;
  gradientColor: RgbTuple;
  darkMuted: RgbTuple;
}

const PICTURE_PX = 32;
const SEAM_REGION_START_Y = 0.6;

// Exact HSL region & boost constants ported from Ariya AmbientColors.kt
const SEAM_LEFT_SAT_BOOST = 1.2;
const SEAM_LEFT_MIN_SAT = 0.2;
const SEAM_LEFT_MAX_SAT = 0.85;
const SEAM_LEFT_MIN_LIGHT = 0.08;
const SEAM_LEFT_MAX_LIGHT = 0.24;

const SEAM_RIGHT_SAT_BOOST = 1.35;
const SEAM_RIGHT_MIN_SAT = 0.35;
const SEAM_RIGHT_MAX_SAT = 0.95;
const SEAM_RIGHT_MIN_LIGHT = 0.28;
const SEAM_RIGHT_MAX_LIGHT = 0.48;

const DEEP_SAT_BOOST = 1.15;
const DEEP_MAX_SAT = 0.8;
const DEEP_MIN_LIGHT = 0.03;
const DEEP_MAX_LIGHT = 0.11;

const GRAYSCALE_SAT_THRESHOLD = 0.08;
const ACCENT_TARGET_BRIGHTNESS = 0.82;
const ACCENT_SAT_WEIGHT = 0.7;
const ACCENT_LUMA_WEIGHT = 0.6;
const ACCENT_SAT_BOOST = 1.15;
const ACCENT_MIN_SAT = 0.15;
const ACCENT_MAX_SAT = 0.9;
const ACCENT_MIN_LIGHT = 0.55;
const ACCENT_MAX_LIGHT = 0.86;

const DEFAULT_BASE: RgbTuple = { r: 43, g: 42, b: 45 };

export const DEFAULT_AMBIENT_TONES: AmbientToneSet = {
  seamLeft: { r: 34, g: 24, b: 36 },
  seamRight: { r: 108, g: 44, b: 68 },
  deep: { r: 16, g: 12, b: 18 },
  accent: { r: 220, g: 118, b: 148 },
  gradientColor: { r: 112, g: 38, b: 60 },
  darkMuted: { r: 32, g: 24, b: 30 },
};

const toneCache = new Map<string, AmbientToneSet>();

function clamp(v: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, v));
}

function rgbToHsl(r: number, g: number, b: number): [number, number, number] {
  const rn = r / 255;
  const gn = g / 255;
  const bn = b / 255;
  const max = Math.max(rn, gn, bn);
  const min = Math.min(rn, gn, bn);
  const l = (max + min) / 2;

  if (max === min) return [0, 0, l];
  const d = max - min;
  const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);

  let h = 0;
  if (max === rn) {
    h = (gn - bn) / d + (gn < bn ? 6 : 0);
  } else if (max === gn) {
    h = (bn - rn) / d + 2;
  } else {
    h = (rn - gn) / d + 4;
  }
  return [h / 6, s, l];
}

function hueToRgb(p: number, q: number, t: number): number {
  let tn = t;
  if (tn < 0) tn += 1;
  if (tn > 1) tn -= 1;
  if (tn < 1 / 6) return p + (q - p) * 6 * tn;
  if (tn < 1 / 2) return q;
  if (tn < 2 / 3) return p + (q - p) * (2 / 3 - tn) * 6;
  return p;
}

function hslToRgb(h: number, s: number, l: number): RgbTuple {
  if (s === 0) {
    const v = Math.round(l * 255);
    return { r: v, g: v, b: v };
  }
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
  const p = 2 * l - q;
  return {
    r: Math.round(hueToRgb(p, q, h + 1 / 3) * 255),
    g: Math.round(hueToRgb(p, q, h) * 255),
    b: Math.round(hueToRgb(p, q, h - 1 / 3) * 255),
  };
}

export function rgbTupleToCss(rgb: RgbTuple, alpha = 1): string {
  if (alpha >= 0.999) {
    return `rgb(${Math.round(rgb.r)}, ${Math.round(rgb.g)}, ${Math.round(rgb.b)})`;
  }
  return `rgba(${Math.round(rgb.r)}, ${Math.round(rgb.g)}, ${Math.round(rgb.b)}, ${alpha.toFixed(3)})`;
}

export function lerpRgb(a: RgbTuple, b: RgbTuple, t: number): RgbTuple {
  return {
    r: a.r + (b.r - a.r) * t,
    g: a.g + (b.g - a.g) * t,
    b: a.b + (b.b - a.b) * t,
  };
}

function extractTonesFromPixels(
  data: Uint8ClampedArray,
  width: number,
  height: number
): AmbientToneSet {
  if (data.length === 0 || width <= 0 || height <= 0) {
    return DEFAULT_AMBIENT_TONES;
  }

  const midX = Math.max(1, Math.floor(width / 2));
  const seamY = clamp(Math.floor(height * SEAM_REGION_START_Y), 0, height - 1);

  const averageRgb = (
    x0: number,
    x1: number,
    y0: number,
    y1: number
  ): RgbTuple => {
    let r = 0;
    let g = 0;
    let b = 0;
    let count = 0;
    for (let y = y0; y < y1; y++) {
      const rowOffset = y * width;
      for (let x = x0; x < x1; x++) {
        const i = (rowOffset + x) * 4;
        r += data[i];
        g += data[i + 1];
        b += data[i + 2];
        count++;
      }
    }
    if (count === 0) return DEFAULT_BASE;
    return {
      r: Math.round(r / count),
      g: Math.round(g / count),
      b: Math.round(b / count),
    };
  };

  // 1. seamLeft (lower-left dark undertone)
  const leftAvg = averageRgb(0, midX, seamY, height);
  const [lh, ls, ll] = rgbToHsl(leftAvg.r, leftAvg.g, leftAvg.b);
  const seamLeft = hslToRgb(
    lh,
    clamp(ls * SEAM_LEFT_SAT_BOOST, SEAM_LEFT_MIN_SAT, SEAM_LEFT_MAX_SAT),
    clamp(ll, SEAM_LEFT_MIN_LIGHT, SEAM_LEFT_MAX_LIGHT)
  );

  // 2. seamRight (right-half rich saturated ribbon color)
  const rightAvg = averageRgb(midX, width, 0, height);
  const [rh, rs, rl] = rgbToHsl(rightAvg.r, rightAvg.g, rightAvg.b);
  const seamRight = hslToRgb(
    rh,
    clamp(rs * SEAM_RIGHT_SAT_BOOST, SEAM_RIGHT_MIN_SAT, SEAM_RIGHT_MAX_SAT),
    clamp(rl, SEAM_RIGHT_MIN_LIGHT, SEAM_RIGHT_MAX_LIGHT)
  );

  // 3. deep (full-frame deep dark base)
  const fullAvg = averageRgb(0, width, 0, height);
  const [dh, ds, dl] = rgbToHsl(fullAvg.r, fullAvg.g, fullAvg.b);
  const deep = hslToRgb(
    dh,
    Math.min(ds * DEEP_SAT_BOOST, DEEP_MAX_SAT),
    clamp(dl, DEEP_MIN_LIGHT, DEEP_MAX_LIGHT)
  );

  // 4. accent (highest-scoring bright highlight pixel)
  let bestRgb: RgbTuple = fullAvg;
  let bestScore = -1;
  let maxSat = 0;

  for (let i = 0; i < data.length; i += 4) {
    const r = data[i];
    const g = data[i + 1];
    const b = data[i + 2];
    const maxChannel = Math.max(r, g, b) / 255;
    const [, sat] = rgbToHsl(r, g, b);
    if (sat > maxSat) maxSat = sat;

    const score =
      (sat * ACCENT_SAT_WEIGHT + maxChannel * ACCENT_LUMA_WEIGHT) *
      (1 - Math.abs(maxChannel - ACCENT_TARGET_BRIGHTNESS));
    if (score > bestScore) {
      bestScore = score;
      bestRgb = { r, g, b };
    }
  }

  const accentBase =
    maxSat < GRAYSCALE_SAT_THRESHOLD
      ? averageRgb(0, width, 0, Math.max(1, Math.floor(height / 3)))
      : bestRgb;
  const [ah, as, al] = rgbToHsl(accentBase.r, accentBase.g, accentBase.b);
  const accent = hslToRgb(
    ah,
    clamp(as * ACCENT_SAT_BOOST, ACCENT_MIN_SAT, ACCENT_MAX_SAT),
    clamp(al, ACCENT_MIN_LIGHT, ACCENT_MAX_LIGHT)
  );

  // Gradient base derived from dominant cover hue so regular gradient always matches the active artwork
  const gradientColor = hslToRgb(
    ah,
    clamp(as * 1.1, 0.28, 0.78),
    clamp(al * 0.52, 0.18, 0.34)
  );
  const darkMuted = hslToRgb(
    ah,
    clamp(as * 0.85, 0.16, 0.48),
    clamp(dl, 0.11, 0.2)
  );

  return { seamLeft, seamRight, deep, accent, gradientColor, darkMuted };
}

/**
 * Loads a cover URL into a 32x32 offscreen canvas, extracts the 4-tone ambient palette,
 * and caches results by URL (analogous to LruCache in AmbientColors.kt).
 */
export function loadAmbientTones(
  coverUrl?: string
): Promise<AmbientToneSet> {
  if (!coverUrl) {
    return Promise.resolve(DEFAULT_AMBIENT_TONES);
  }
  const cached = toneCache.get(coverUrl);
  if (cached) {
    return Promise.resolve(cached);
  }

  return new Promise((resolve) => {
    const img = new Image();
    // Never set crossOrigin on blob:/data: object URLs (prevents WebKit/Chromium CORS failures)
    if (/^https?:\/\//i.test(coverUrl)) {
      img.crossOrigin = "anonymous";
    }

    img.onload = () => {
      try {
        const canvas = document.createElement("canvas");
        canvas.width = PICTURE_PX;
        canvas.height = PICTURE_PX;
        const ctx = canvas.getContext("2d", { willReadFrequently: true });
        if (!ctx) {
          resolve(DEFAULT_AMBIENT_TONES);
          return;
        }
        ctx.drawImage(img, 0, 0, PICTURE_PX, PICTURE_PX);
        const { data } = ctx.getImageData(0, 0, PICTURE_PX, PICTURE_PX);
        const tones = extractTonesFromPixels(data, PICTURE_PX, PICTURE_PX);
        toneCache.set(coverUrl, tones);
        resolve(tones);
      } catch {
        resolve(DEFAULT_AMBIENT_TONES);
      }
    };

    img.onerror = () => resolve(DEFAULT_AMBIENT_TONES);
    img.src = coverUrl;
  });
}

export function evictAmbientTone(coverUrl?: string): void {
  if (coverUrl) {
    toneCache.delete(coverUrl);
  }
}
