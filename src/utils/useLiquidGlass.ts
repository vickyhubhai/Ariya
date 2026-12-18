/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Chromium-only liquid-glass lens effect (Snell's law squircle SDF displacement + specular rim)
 * inspired by OpenTune web. Non-Chromium browsers cleanly keep CSS backdrop blur fallback.
 */

import { useEffect, useState, type RefObject } from "react";

const SVG_NS = "http://www.w3.org/2000/svg";
const FILTER_ID = "ariya-liquid-glass";

function isChromiumBrowser(): boolean {
  if (typeof navigator === "undefined") return false;
  const uaData = (
    navigator as Navigator & {
      userAgentData?: { brands?: Array<{ brand: string }> };
    }
  ).userAgentData;
  return Boolean(uaData?.brands?.some((b) => b.brand === "Chromium"));
}

function buildSquircleBendLut(samples: number): Float32Array {
  const bend = new Float32Array(samples + 1);
  const raw = new Float32Array(samples + 1);
  const height = (u: number) => Math.pow(1 - Math.pow(1 - u, 4), 0.25);
  let peak = 0;

  for (let i = 0; i <= samples; i++) {
    const u = i / samples;
    const slope = Math.min(
      4,
      (height(Math.min(1, u + 1 / samples)) - height(u)) * samples
    );
    const th = Math.atan(slope);
    raw[i] = Math.tan(th - Math.asin(Math.sin(th) / 1.5));
    if (raw[i] > peak) peak = raw[i];
  }

  for (let i = 0; i <= samples; i++) {
    bend[i] = peak ? raw[i] / peak : 0;
  }
  return bend;
}

function roundedBoxSdf(
  px: number,
  py: number,
  hw: number,
  hh: number,
  r: number
): number {
  const qx = Math.abs(px) - (hw - r);
  const qy = Math.abs(py) - (hh - r);
  const ax = Math.max(qx, 0);
  const ay = Math.max(qy, 0);
  return Math.sqrt(ax * ax + ay * ay) + Math.min(Math.max(qx, qy), 0) - r;
}

export function useLiquidGlass(targetRef: RefObject<HTMLElement | null>): boolean {
  const [active, setActive] = useState(false);

  useEffect(() => {
    const el = targetRef.current;
    if (!el || !isChromiumBrowser()) return;

    const svg = document.createElementNS(SVG_NS, "svg");
    svg.setAttribute("width", "0");
    svg.setAttribute("height", "0");
    svg.setAttribute("aria-hidden", "true");
    svg.style.position = "absolute";
    svg.style.pointerEvents = "none";

    const mk = (tag: string, attrs: Record<string, string>) => {
      const node = document.createElementNS(SVG_NS, tag);
      for (const [k, v] of Object.entries(attrs)) {
        node.setAttribute(k, v);
      }
      return node;
    };

    const filter = mk("filter", {
      id: FILTER_ID,
      x: "0",
      y: "0",
      width: "100%",
      height: "100%",
      "color-interpolation-filters": "sRGB",
    });

    const feDispMap = mk("feImage", {
      preserveAspectRatio: "none",
      result: "dispmap",
    });
    const feSpecMap = mk("feImage", {
      preserveAspectRatio: "none",
      result: "specmap",
    });

    filter.appendChild(feDispMap);
    filter.appendChild(feSpecMap);
    filter.appendChild(
      mk("feGaussianBlur", {
        in: "SourceGraphic",
        stdDeviation: "0.4",
        result: "soft",
      })
    );

    const addPass = (scale: string, matrix: string, out: string) => {
      filter.appendChild(
        mk("feDisplacementMap", {
          in: "soft",
          in2: "dispmap",
          scale,
          xChannelSelector: "R",
          yChannelSelector: "G",
          result: `${out}0`,
        })
      );
      filter.appendChild(
        mk("feColorMatrix", {
          in: `${out}0`,
          type: "matrix",
          values: `${matrix} 0 0 0 0 1`,
          result: out,
        })
      );
    };

    addPass("44", "1 0 0 0 0  0 0 0 0 0  0 0 0 0 0 ", "dR");
    addPass("40", "0 0 0 0 0  0 1 0 0 0  0 0 0 0 0 ", "dG");
    addPass("36", "0 0 0 0 0  0 0 0 0 0  0 0 1 0 0 ", "dB");

    filter.appendChild(
      mk("feBlend", { in: "dR", in2: "dG", mode: "screen", result: "rg" })
    );
    filter.appendChild(
      mk("feBlend", { in: "rg", in2: "dB", mode: "screen", result: "bent" })
    );
    filter.appendChild(
      mk("feColorMatrix", {
        in: "bent",
        type: "saturate",
        values: "1.35",
        result: "sat",
      })
    );
    filter.appendChild(
      mk("feBlend", { in: "sat", in2: "specmap", mode: "screen" })
    );

    svg.appendChild(filter);
    document.body.appendChild(svg);

    const SAMPLES = 256;
    const bend = buildSquircleBendLut(SAMPLES);
    let mapW = 0;
    let mapH = 0;
    let timer: number | null = null;

    const buildMaps = (w: number, h: number) => {
      const dispCanvas = document.createElement("canvas");
      const specCanvas = document.createElement("canvas");
      dispCanvas.width = w;
      dispCanvas.height = h;
      specCanvas.width = w;
      specCanvas.height = h;

      const dCtx = dispCanvas.getContext("2d");
      const sCtx = specCanvas.getContext("2d");
      if (!dCtx || !sCtx) return;

      const dImg = dCtx.createImageData(w, h);
      const sImg = sCtx.createImageData(w, h);
      const dData = dImg.data;
      const sData = sImg.data;

      const hw = w / 2;
      const hh = h / 2;
      const radius = Math.min(20, hh);
      const bezel = Math.min(18, hh);
      const lx = -0.33;
      const ly = -0.944;

      for (let y = 0; y < h; y++) {
        for (let x = 0; x < w; x++) {
          const idx = (y * w + x) * 4;
          const px = x + 0.5 - hw;
          const py = y + 0.5 - hh;
          const d = -roundedBoxSdf(px, py, hw, hh, radius);
          let rC = 128;
          let gC = 128;
          let spec = 0;

          if (d > 0 && d < bezel) {
            const gx =
              roundedBoxSdf(px + 1, py, hw, hh, radius) -
              roundedBoxSdf(px - 1, py, hw, hh, radius);
            const gy =
              roundedBoxSdf(px, py + 1, hw, hh, radius) -
              roundedBoxSdf(px, py - 1, hw, hh, radius);
            const gl = Math.hypot(gx, gy) || 1;
            const nx = gx / gl;
            const ny = gy / gl;
            const mag = bend[Math.round((d / bezel) * SAMPLES)];
            rC = Math.round(128 - nx * mag * 127);
            gC = Math.round(128 - ny * mag * 127);
            const facing = nx * lx + ny * ly;
            if (facing > 0) spec = Math.pow(facing, 1.5) * mag;
          }

          dData[idx] = rC;
          dData[idx + 1] = gC;
          dData[idx + 2] = 128;
          dData[idx + 3] = 255;

          const sv = Math.round(spec * 0.28 * 255);
          sData[idx] = sv;
          sData[idx + 1] = sv;
          sData[idx + 2] = sv;
          sData[idx + 3] = 255;
        }
      }

      dCtx.putImageData(dImg, 0, 0);
      sCtx.putImageData(sImg, 0, 0);

      feDispMap.setAttribute("href", dispCanvas.toDataURL());
      feDispMap.setAttribute("width", String(w));
      feDispMap.setAttribute("height", String(h));
      feSpecMap.setAttribute("href", specCanvas.toDataURL());
      feSpecMap.setAttribute("width", String(w));
      feSpecMap.setAttribute("height", String(h));
    };

    const fit = () => {
      const w = Math.round(el.clientWidth);
      const h = Math.round(el.clientHeight);
      if (!w || !h || (w === mapW && h === mapH)) return;
      mapW = w;
      mapH = h;
      buildMaps(w, h);
      setActive(true);
    };

    fit();
    const ro =
      typeof ResizeObserver !== "undefined"
        ? new ResizeObserver(() => {
            if (timer !== null) window.clearTimeout(timer);
            timer = window.setTimeout(fit, 120);
          })
        : null;
    ro?.observe(el);

    return () => {
      if (timer !== null) window.clearTimeout(timer);
      ro?.disconnect();
      svg.remove();
      setActive(false);
    };
  }, [targetRef]);

  return active;
}
