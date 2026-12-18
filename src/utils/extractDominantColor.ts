/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

let hiddenSampleCanvas: HTMLCanvasElement | null = null;

function getHiddenSampleCanvas(): HTMLCanvasElement | null {
  if (typeof document === "undefined") return null;
  if (!hiddenSampleCanvas) {
    hiddenSampleCanvas = document.createElement("canvas");
    hiddenSampleCanvas.width = 32;
    hiddenSampleCanvas.height = 32;
  }
  return hiddenSampleCanvas;
}

/**
 * Extracts a vibrant, dark-surface-legible dominant accent color from an
 * artwork canvas or image using a hidden 32x32 sampling <canvas>.
 */
export function extractDominantColor(
  source: HTMLCanvasElement | HTMLImageElement
): string | null {
  const sampleCanvas = getHiddenSampleCanvas();
  if (!sampleCanvas) return null;
  const ctx = sampleCanvas.getContext("2d", { willReadFrequently: true });
  if (!ctx) return null;

  const size = 32;
  ctx.clearRect(0, 0, size, size);
  let data: Uint8ClampedArray;
  try {
    ctx.drawImage(source, 0, 0, size, size);
    data = ctx.getImageData(0, 0, size, size).data;
  } catch {
    return null;
  }

  let weightedR = 0;
  let weightedG = 0;
  let weightedB = 0;
  let totalWeight = 0;

  for (let i = 0; i < data.length; i += 4) {
    const r = data[i];
    const g = data[i + 1];
    const b = data[i + 2];
    const a = data[i + 3];
    if (a < 180) continue;

    const max = Math.max(r, g, b);
    const min = Math.min(r, g, b);
    const delta = max - min;
    const saturation = max === 0 ? 0 : delta / max;
    const luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;

    // Ignore near-black background pixels and washed-out monochrome pixels
    if (luminance < 0.09 || saturation < 0.22) continue;

    const weight = saturation * saturation * (0.4 + luminance);
    weightedR += r * weight;
    weightedG += g * weight;
    weightedB += b * weight;
    totalWeight += weight;
  }

  if (totalWeight <= 0.001) return null;

  let r = Math.round(weightedR / totalWeight);
  let g = Math.round(weightedG / totalWeight);
  let b = Math.round(weightedB / totalWeight);

  // Ensure HCT-like dark theme contrast readability
  const luma = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
  if (luma < 0.36) {
    const lift = 0.36 / Math.max(0.12, luma);
    r = Math.min(255, Math.round(r * lift));
    g = Math.min(255, Math.round(g * lift));
    b = Math.min(255, Math.round(b * lift));
  }

  return `rgb(${r}, ${g}, ${b})`;
}

export function applyDynamicAccent(color: string | null): void {
  if (typeof document === "undefined") return;
  if (!color) {
    document.documentElement.style.removeProperty("--accent");
    return;
  }
  document.documentElement.style.setProperty("--accent", color);
}
