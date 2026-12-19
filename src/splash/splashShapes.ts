/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { SplashConfig, type SplashShape } from "./splashConfig";

export interface Point2D {
  x: number;
  y: number;
}

export interface LoopRange {
  start: number;
  end: number;
  closed: boolean;
}

export interface ShapeSlots {
  slots: Point2D[];
  loops: LoopRange[];
  tips: Point2D[];
}

interface SubPathDefinition {
  d: string;
  closed: boolean;
}

/**
 * Ariya constellation "A" outline (normalized −0.65..0.65 space), ported from
 * the reference AriyaConstellationSplash: 25-point outer A contour + inner
 * triangle. Converted to a 200×200 SVG box for the shared slot sampler.
 */
const CONSTELLATION_OUTER: ReadonlyArray<readonly [number, number]> = [
  [-0.085, -0.585], [0.085, -0.585], [0.245, -0.455], [0.325, -0.305],
  [0.405, -0.155], [0.485, -0.015], [0.555, 0.155], [0.618, 0.318],
  [0.628, 0.468], [0.515, 0.602], [0.305, 0.488], [0.195, 0.465],
  [0.075, 0.36], [-0.04, 0.255], [-0.185, 0.345], [-0.298, 0.48],
  [-0.428, 0.595], [-0.592, 0.558], [-0.648, 0.372], [-0.572, 0.242],
  [-0.518, 0.082], [-0.418, -0.055], [-0.338, -0.205], [-0.254, -0.358],
  [-0.168, -0.51],
];
const CONSTELLATION_INNER: ReadonlyArray<readonly [number, number]> = [
  [-0.005, -0.195], [0.068, -0.032], [-0.072, -0.032],
];

function constellationPath(
  pts: ReadonlyArray<readonly [number, number]>
): string {
  const coords = pts.map(
    ([x, y]) => `${(x * 100 + 100).toFixed(1)} ${(y * 100 + 100).toFixed(1)}`
  );
  return `M${coords.join(" L")} Z`;
}

const SHAPE_SVG_PATHS: Record<SplashShape, SubPathDefinition[]> = {
  // Audio waveform silhouette (default Constellation Intro shape)
  wave: [
    {
      d: "M0 50 L14 50 L24 18 L36 82 L48 8 L60 92 L72 22 L84 74 L94 50 L108 50",
      closed: false,
    },
  ],
  // Lightning bolt geometry
  lightning: [
    {
      d: "M72 0 L24 52 L54 52 L28 100 L76 48 L46 48 Z",
      closed: true,
    },
  ],
  // Ariya "A" constellation outline + inner triangle (reference port)
  constellation: [
    { d: constellationPath(CONSTELLATION_OUTER), closed: true },
    { d: constellationPath(CONSTELLATION_INNER), closed: true },
  ],
};

const SVG_NS = "http://www.w3.org/2000/svg";

export function getSplashCenter(width: number, height: number): Point2D {
  return { x: width * 0.5, y: height * 0.5 };
}

export function getSplashBoxSize(
  shape: SplashShape,
  width: number,
  height: number
): number {
  const minDim = Math.min(width, height);
  if (shape === "constellation") {
    return Math.min(SplashConfig.Effects.TARGET_SIZE_PX * 1.08, minDim * 0.5);
  }
  return shape === "wave"
    ? Math.min(SplashConfig.Effects.TARGET_SIZE_PX, minDim * 0.42)
    : Math.min(SplashConfig.Effects.TARGET_SIZE_PX * 0.94, minDim * 0.38);
}

function sampleSubPath(d: string, count: number, closed: boolean): Point2D[] {
  if (typeof document === "undefined" || count <= 0) return [];
  const pathEl = document.createElementNS(SVG_NS, "path");
  pathEl.setAttribute("d", d);
  const totalLen = pathEl.getTotalLength();
  if (!Number.isFinite(totalLen) || totalLen <= 0) return [];

  const points: Point2D[] = [];
  const divisor = closed ? count : Math.max(1, count - 1);
  for (let i = 0; i < count; i++) {
    const dist = (i / divisor) * totalLen;
    const pt = pathEl.getPointAtLength(dist);
    points.push({ x: pt.x, y: pt.y });
  }
  return points;
}

function extractTips(points: Point2D[]): Point2D[] {
  if (points.length === 0) return [];
  let minY = points[0];
  let maxY = points[0];
  let maxX = points[0];
  let minX = points[0];
  for (const p of points) {
    if (p.y < minY.y) minY = p;
    if (p.y > maxY.y) maxY = p;
    if (p.x > maxX.x) maxX = p;
    if (p.x < minX.x) minX = p;
  }
  const candidates = [minY, maxX, maxY, minX];
  const unique: Point2D[] = [];
  for (const c of candidates) {
    const tooClose = unique.some(
      (u) => Math.hypot(u.x - c.x, u.y - c.y) < 18
    );
    if (!tooClose) unique.push(c);
  }
  return unique.slice(0, 3);
}

export function buildShapeSlots(
  shape: SplashShape,
  width: number,
  height: number
): ShapeSlots {
  const totalSlots = SplashConfig.getSlotCount(shape);
  if (width <= 0 || height <= 0) {
    return { slots: [], loops: [], tips: [] };
  }

  const definitions = SHAPE_SVG_PATHS[shape];
  const center = getSplashCenter(width, height);
  const boxSize = getSplashBoxSize(shape, width, height);

  const lengths = definitions.map((def) => {
    if (typeof document === "undefined") return 1;
    const el = document.createElementNS(SVG_NS, "path");
    el.setAttribute("d", def.d);
    return Math.max(1, el.getTotalLength());
  });
  const sumLen = lengths.reduce((acc, v) => acc + v, 0);

  const rawPoints: Point2D[] = [];
  const loops: LoopRange[] = [];
  let allocated = 0;

  definitions.forEach((def, idx) => {
    const remainingContours = definitions.length - idx - 1;
    const targetCount =
      idx === definitions.length - 1
        ? Math.max(4, totalSlots - allocated)
        : Math.max(
            4,
            Math.min(
              totalSlots - allocated - remainingContours * 4,
              Math.round((lengths[idx] / sumLen) * totalSlots)
            )
          );
    const sampled = sampleSubPath(def.d, targetCount, def.closed);
    const start = rawPoints.length;
    rawPoints.push(...sampled);
    const end = rawPoints.length - 1;
    if (end >= start) {
      loops.push({ start, end, closed: def.closed });
    }
    allocated += sampled.length;
  });

  if (rawPoints.length === 0) {
    return { slots: [], loops: [], tips: [] };
  }

  let minX = Infinity;
  let maxX = -Infinity;
  let minY = Infinity;
  let maxY = -Infinity;
  for (const p of rawPoints) {
    if (p.x < minX) minX = p.x;
    if (p.x > maxX) maxX = p.x;
    if (p.y < minY) minY = p.y;
    if (p.y > maxY) maxY = p.y;
  }

  const bw = Math.max(1, maxX - minX);
  const bh = Math.max(1, maxY - minY);
  const scale = boxSize / Math.max(bw, bh);
  const midX = (minX + maxX) * 0.5;
  const midY = (minY + maxY) * 0.5;

  const slots = rawPoints.map((p) => ({
    x: center.x + (p.x - midX) * scale,
    y: center.y + (p.y - midY) * scale,
  }));

  const tips = extractTips(slots);

  return { slots, loops, tips };
}

export function assignSlotsGreedy(
  members: Point2D[],
  slots: Point2D[]
): number[] {
  const mCount = members.length;
  const sCount = slots.length;
  const result = new Array<number>(mCount).fill(-1);
  if (mCount === 0 || sCount === 0) return result;

  const usedSlots = new Uint8Array(sCount);
  const assignedMembers = new Uint8Array(mCount);
  const pairs: Array<{ m: number; s: number; distSq: number }> = [];

  for (let m = 0; m < mCount; m++) {
    for (let s = 0; s < sCount; s++) {
      const dx = members[m].x - slots[s].x;
      const dy = members[m].y - slots[s].y;
      pairs.push({ m, s, distSq: dx * dx + dy * dy });
    }
  }

  pairs.sort((a, b) => a.distSq - b.distSq);

  let assignedCount = 0;
  const maxAssign = Math.min(mCount, sCount);
  for (let i = 0; i < pairs.length && assignedCount < maxAssign; i++) {
    const { m, s } = pairs[i];
    if (!assignedMembers[m] && !usedSlots[s]) {
      assignedMembers[m] = 1;
      usedSlots[s] = 1;
      result[m] = s;
      assignedCount++;
    }
  }

  return result;
}
