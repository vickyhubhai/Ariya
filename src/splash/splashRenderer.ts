/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { SplashConfig } from "./splashConfig";
import { type SplashEngine, type SplashParticle } from "./splashPhysics";
import { getSplashBoxSize, getSplashCenter } from "./splashShapes";

interface RgbColor {
  r: number;
  g: number;
  b: number;
}

function parseCssColorToRgb(cssColor: string): RgbColor {
  if (typeof document === "undefined") return { r: 215, g: 25, b: 33 };
  const probe = document.createElement("canvas");
  probe.width = 1;
  probe.height = 1;
  const ctx = probe.getContext("2d");
  if (!ctx) return { r: 215, g: 25, b: 33 };
  ctx.clearRect(0, 0, 1, 1);
  ctx.fillStyle = cssColor;
  ctx.fillRect(0, 0, 1, 1);
  const [r, g, b] = ctx.getImageData(0, 0, 1, 1).data;
  return { r, g, b };
}

function rgbaString(rgb: RgbColor, alpha: number): string {
  const a = Math.max(0, Math.min(1, alpha));
  return `rgba(${rgb.r}, ${rgb.g}, ${rgb.b}, ${a.toFixed(3)})`;
}

function diagonalGleamBoost(
  x: number,
  y: number,
  cx: number,
  cy: number,
  boxSize: number,
  gleamProgress: number
): number {
  if (gleamProgress < 0 || boxSize <= 0) return 0;
  const diagNorm = Math.max(
    0,
    Math.min(1, (-(x - cx) + (y - cy)) / (boxSize * 1.15) + 0.5)
  );
  const front = -0.2 + gleamProgress * 1.4;
  const dist = Math.abs(diagNorm - front);
  const base = Math.max(0, 1 - dist / 0.24);
  return base * base;
}

export class SplashRenderer {
  private cachedAccentCss = "";
  private accentRgb: RgbColor = { r: 215, g: 25, b: 33 };
  private coreRgb: RgbColor = { r: 244, g: 244, b: 245 };
  private accentSprite: HTMLCanvasElement | null = null;
  private coreSprite: HTMLCanvasElement | null = null;
  private linkBins: string[] = [];
  private slotLookup: Array<SplashParticle | null> = new Array(128).fill(null);

  private syncThemeTokens(): void {
    if (typeof window === "undefined") return;
    const style = getComputedStyle(document.documentElement);
    const accentCss = style.getPropertyValue("--accent").trim();
    const coreCss = style.getPropertyValue("--text-primary").trim();

    if (accentCss && accentCss !== this.cachedAccentCss) {
      this.cachedAccentCss = accentCss;
      this.accentRgb = parseCssColorToRgb(accentCss);
      this.coreRgb = coreCss
        ? parseCssColorToRgb(coreCss)
        : { r: 244, g: 244, b: 245 };
      this.accentSprite = this.createGlowSprite(this.accentRgb);
      this.coreSprite = this.createGlowSprite(this.coreRgb);

      const bins: string[] = [];
      const count = SplashConfig.Look.LINK_BINS;
      for (let i = 0; i < count; i++) {
        bins.push(rgbaString(this.accentRgb, (i + 0.5) / count));
      }
      this.linkBins = bins;
    }
  }

  private createGlowSprite(rgb: RgbColor): HTMLCanvasElement {
    const size = 128;
    const canvas = document.createElement("canvas");
    canvas.width = size;
    canvas.height = size;
    const ctx = canvas.getContext("2d");
    if (!ctx) return canvas;

    const c = size * 0.5;
    const grad = ctx.createRadialGradient(c, c, 0, c, c, c);
    const stops = SplashConfig.Look.Glow.SPRITE_STOPS;
    const alphas = SplashConfig.Look.Glow.SPRITE_ALPHAS;
    for (let i = 0; i < stops.length; i++) {
      grad.addColorStop(stops[i], rgbaString(rgb, alphas[i]));
    }
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, size, size);
    return canvas;
  }

  render(ctx: CanvasRenderingContext2D, engine: SplashEngine): void {
    this.syncThemeTokens();

    ctx.clearRect(0, 0, engine.width, engine.height);

    this.drawFormationGlow(ctx, engine);
    this.drawFormationLinks(ctx, engine);
    this.drawParticles(ctx, engine);
    if (engine.currentPhase === "ignite") {
      this.drawIgnite(ctx, engine);
    }
    this.drawShockwave(ctx, engine);
    this.drawScreenFlash(ctx, engine);
  }

  private drawFormationGlow(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    if (
      engine.formStrength <= SplashConfig.Look.Cutoffs.FORM_GLOW ||
      engine.height <= 0
    ) {
      return;
    }
    const c = getSplashCenter(engine.width, engine.height);
    const r = Math.min(engine.width, engine.height) * SplashConfig.Look.Glow.HEIGHT_FACTOR;
    if (r <= 0) return;

    const grad = ctx.createRadialGradient(c.x, c.y, 0, c.x, c.y, r);
    grad.addColorStop(
      0,
      rgbaString(
        this.accentRgb,
        engine.formStrength * SplashConfig.Look.Glow.STRENGTH_ALPHA_BASE
      )
    );
    grad.addColorStop(
      SplashConfig.Look.Glow.STOP_MID,
      rgbaString(
        this.accentRgb,
        engine.formStrength * SplashConfig.Look.Glow.STRENGTH_ALPHA_MID
      )
    );
    grad.addColorStop(1, rgbaString(this.accentRgb, 0));

    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.arc(c.x, c.y, r, 0, Math.PI * 2);
    ctx.fill();
  }

  private drawFormationLinks(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    if (
      engine.formStrength <= SplashConfig.Look.Cutoffs.FORM_LINKS ||
      (engine.currentPhase !== "gather" &&
        engine.currentPhase !== "ignite" &&
        engine.currentPhase !== "burst")
    ) {
      return;
    }

    const boxSize = getSplashBoxSize(engine.shape, engine.width, engine.height);
    const maxDist = Math.max(boxSize * 0.65, SplashConfig.Effects.LINK_DISTANCE_PX);
    const maxDistSq = maxDist * maxDist;
    const invMaxDist = 1 / maxDist;
    const c = getSplashCenter(engine.width, engine.height);

    this.slotLookup.fill(null);
    for (const p of engine.particles) {
      if (p.isMember && p.slotIndex >= 0 && p.slotIndex < this.slotLookup.length) {
        this.slotLookup[p.slotIndex] = p;
      }
    }

    const loops = engine.currentShapeData.loops;
    const slotCount = Math.max(1, engine.currentShapeData.slots.length);
    const appearFactor = Math.max(
      0,
      Math.min(
        1,
        (engine.formStrength - SplashConfig.Look.Links.APPEAR_MIN_FORM) /
          SplashConfig.Look.Links.APPEAR_RANGE
      )
    );

    ctx.lineCap = "round";

    for (const loop of loops) {
      const count = loop.end - loop.start + 1;
      const limit = loop.closed ? count : count - 1;
      for (let i = 0; i < limit; i++) {
        const idx1 = loop.start + i;
        const idx2 = loop.start + ((i + 1) % count);
        const p1 = this.slotLookup[idx1];
        const p2 = this.slotLookup[idx2];
        if (!p1 || !p2) continue;

        const d1Sq =
          (p1.x - p1.targetX) * (p1.x - p1.targetX) +
          (p1.y - p1.targetY) * (p1.y - p1.targetY);
        const d2Sq =
          (p2.x - p2.targetX) * (p2.x - p2.targetX) +
          (p2.y - p2.targetY) * (p2.y - p2.targetY);

        const conv1 =
          d1Sq < maxDistSq ? Math.max(0, 1 - Math.sqrt(d1Sq) * invMaxDist) : 0;
        const conv2 =
          d2Sq < maxDistSq ? Math.max(0, 1 - Math.sqrt(d2Sq) * invMaxDist) : 0;

        const rawAlpha =
          appearFactor *
          Math.min(conv1, conv2) *
          SplashConfig.Look.Links.RAW_ALPHA_FACTOR;

        if (rawAlpha > SplashConfig.Look.Cutoffs.RAW_ALPHA_LINKS) {
          const segNorm = (idx1 + 0.5) / slotCount;
          let waveDist = Math.abs(segNorm - engine.pulseWave);
          if (waveDist > 0.5) waveDist = 1 - waveDist;
          const pulseBase = Math.max(
            0,
            1 - waveDist / SplashConfig.Look.Links.WAVE_DIST_FACTOR
          );
          const pulseBoost = pulseBase * pulseBase;
          const gleamBoost = diagonalGleamBoost(
            (p1.x + p2.x) * 0.5,
            (p1.y + p2.y) * 0.5,
            c.x,
            c.y,
            boxSize,
            engine.gleamProgress
          );
          const waveBoost = Math.max(pulseBoost, gleamBoost * 1.4);

          const alphaSum = Math.max(
            0,
            Math.min(1, rawAlpha + waveBoost * SplashConfig.Look.Links.WAVE_BOOST_BIN)
          );
          const bin = Math.min(
            SplashConfig.Look.LINK_BINS - 1,
            Math.floor(alphaSum * SplashConfig.Look.LINK_BINS)
          );

          ctx.strokeStyle = this.linkBins[bin] ?? rgbaString(this.accentRgb, alphaSum);
          ctx.lineWidth =
            SplashConfig.Look.Links.LINE_WIDTH_PX *
            (1 + waveBoost * SplashConfig.Look.Links.WAVE_BOOST_WIDTH);
          ctx.beginPath();
          ctx.moveTo(p1.x, p1.y);
          ctx.lineTo(p2.x, p2.y);
          ctx.stroke();
        }
      }
    }
  }

  private drawParticles(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    const slotCount = Math.max(1, engine.currentShapeData.slots.length);
    const boxSize = getSplashBoxSize(engine.shape, engine.width, engine.height);
    const c = getSplashCenter(engine.width, engine.height);
    const sprite = this.accentSprite;
    const glow = Math.max(0, Math.min(1, engine.formStrength));

    for (const p of engine.particles) {
      const memberAlpha =
        SplashConfig.Look.Halo.MEMBER_ALPHA_BASE *
        (SplashConfig.Look.Halo.GLOW_MIX_BASE +
          SplashConfig.Look.Halo.GLOW_MIX_FACTOR * glow);
      const floaterAlpha =
        SplashConfig.Look.Halo.FLOATER_ALPHA_BASE *
        p.depth *
        p.lum *
        (1 - SplashConfig.Look.Halo.GLOW_MIX_FACTOR * glow);
      const baseAlpha = p.isMember ? memberAlpha : floaterAlpha;
      const alpha = Math.max(0, Math.min(1, baseAlpha * engine.particleAlpha));

      if (alpha <= SplashConfig.Look.Cutoffs.PARTICLE_ALPHA || p.radius <= 0) {
        continue;
      }

      let waveBoost = 0;
      if (p.isMember && p.slotIndex >= 0 && glow > 0.5) {
        const slotNorm = p.slotIndex / slotCount;
        let waveDist = Math.abs(slotNorm - engine.pulseWave);
        if (waveDist > 0.5) waveDist = 1 - waveDist;
        const pulseBase = Math.max(0, 1 - waveDist / 0.14);
        const pulseBoost = pulseBase * pulseBase;
        const gleamBoost = diagonalGleamBoost(
          p.x,
          p.y,
          c.x,
          c.y,
          boxSize,
          engine.gleamProgress
        );
        waveBoost = Math.max(pulseBoost, gleamBoost * 1.1);
      }

      const currentRadius = p.radius * (1 + waveBoost * 0.75);

      if (sprite) {
        const outerSize = Math.min(
          SplashConfig.Effects.MAX_HALO_PX,
          currentRadius * (9 + p.depth * 4.5)
        );
        ctx.save();
        ctx.globalAlpha = Math.min(
          1,
          alpha * SplashConfig.Look.Halo.OUTER_SPRITE_ALPHA
        );
        ctx.drawImage(
          sprite,
          p.x - outerSize * 0.5,
          p.y - outerSize * 0.5,
          outerSize,
          outerSize
        );

        const midSize = Math.min(
          SplashConfig.Effects.MAX_HALO_PX,
          currentRadius * 4.5
        );
        ctx.globalAlpha = alpha;
        ctx.drawImage(
          sprite,
          p.x - midSize * 0.5,
          p.y - midSize * 0.5,
          midSize,
          midSize
        );
        ctx.restore();
      }

      const isBrightCore =
        p.isRare || waveBoost > SplashConfig.Look.Halo.CORE_WAVE_BOOST_THRESHOLD;
      ctx.fillStyle = rgbaString(
        isBrightCore ? this.coreRgb : this.accentRgb,
        alpha
      );
      ctx.beginPath();
      ctx.arc(p.x, p.y, currentRadius * 0.7, 0, Math.PI * 2);
      ctx.fill();
    }
  }

  private drawFourPointStar(
    ctx: CanvasRenderingContext2D,
    cx: number,
    cy: number,
    radius: number,
    alpha: number
  ): void {
    if (alpha <= SplashConfig.Look.Cutoffs.STAR_ALPHA || radius <= 0) return;

    if (this.coreSprite) {
      const haloSize = radius * SplashConfig.Look.Halo.STAR_BODY_HALO_FACTOR * 2;
      ctx.save();
      ctx.globalAlpha = Math.min(
        1,
        alpha * SplashConfig.Look.Halo.STAR_SPRITE_ALPHA
      );
      ctx.drawImage(
        this.coreSprite,
        cx - haloSize * 0.5,
        cy - haloSize * 0.5,
        haloSize,
        haloSize
      );
      ctx.restore();
    }

    const inner = radius * 0.08;
    ctx.fillStyle = rgbaString(this.coreRgb, alpha);
    ctx.beginPath();
    ctx.moveTo(cx, cy - radius);
    ctx.quadraticCurveTo(cx + inner, cy - inner, cx + radius, cy);
    ctx.quadraticCurveTo(cx + inner, cy + inner, cx, cy + radius);
    ctx.quadraticCurveTo(cx - inner, cy + inner, cx - radius, cy);
    ctx.quadraticCurveTo(cx - inner, cy - inner, cx, cy - radius);
    ctx.closePath();
    ctx.fill();
  }

  private drawIgnite(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    const elapsed = engine.phaseElapsedMs;
    const limit = SplashConfig.Timings.IGNITE_FULL_MS;
    const stagger = SplashConfig.Effects.STAR_STAGGER_MS;
    const windowMs = limit * 0.85;
    const starBase =
      Math.min(engine.width, engine.height) *
      SplashConfig.Look.Halo.STAR_BASE_HEIGHT_FACTOR;
    const haloRadius = starBase * SplashConfig.Look.Halo.STAR_HALO_FACTOR;

    const tips = engine.currentShapeData.tips;
    for (let i = 0; i < tips.length; i++) {
      const p = Math.max(0, Math.min(1, (elapsed - i * stagger) / windowMs));
      if (p <= 0 || p >= 1) continue;
      const flare = Math.sin(p * Math.PI);
      const tip = tips[i];

      if (this.accentSprite && haloRadius > 0) {
        const rawAlpha = Math.min(
          1,
          flare * SplashConfig.Look.Halo.STAR_FLARE_ALPHA
        );
        if (rawAlpha > SplashConfig.Look.Cutoffs.STAR_ALPHA) {
          const haloSize = haloRadius * 2;
          ctx.save();
          ctx.globalAlpha = rawAlpha;
          ctx.drawImage(
            this.accentSprite,
            tip.x - haloSize * 0.5,
            tip.y - haloSize * 0.5,
            haloSize,
            haloSize
          );
          ctx.restore();
        }
      }

      this.drawFourPointStar(ctx, tip.x, tip.y, starBase * flare, flare);
    }
  }

  private drawShockwave(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    const sw = engine.shockwave;
    if (!sw || sw.radius <= 0 || sw.maxRadius <= 0) return;

    const t = Math.max(0, Math.min(1, sw.elapsedMs / sw.durationMs));
    const fade = Math.pow(1 - t, SplashConfig.Wave.FADE_POWER);
    const alpha = Math.max(0, Math.min(1, sw.alpha * fade));
    if (alpha <= SplashConfig.Look.Cutoffs.PARTICLE_ALPHA) return;

    ctx.strokeStyle = rgbaString(this.accentRgb, alpha);
    ctx.lineWidth = 0.8 + (1 - t) * 2.4;
    ctx.beginPath();
    ctx.arc(sw.x, sw.y, sw.radius, 0, Math.PI * 2);
    ctx.stroke();
  }

  private drawScreenFlash(
    ctx: CanvasRenderingContext2D,
    engine: SplashEngine
  ): void {
    if (
      engine.currentPhase !== "burst" ||
      engine.phaseElapsedMs > SplashConfig.Look.Flash.DURATION_MS
    ) {
      return;
    }
    const progress = Math.max(
      0,
      Math.min(1, engine.phaseElapsedMs / SplashConfig.Look.Flash.DURATION_MS)
    );
    const alpha =
      SplashConfig.Look.Flash.MAX_ALPHA * Math.pow(1 - progress, 3);
    if (alpha <= SplashConfig.Look.Cutoffs.FLASH_ALPHA) return;

    const c = getSplashCenter(engine.width, engine.height);
    const r = SplashConfig.Look.Flash.RADIUS_PX;
    const grad = ctx.createRadialGradient(c.x, c.y, 0, c.x, c.y, r);
    grad.addColorStop(0, rgbaString(this.coreRgb, alpha));
    grad.addColorStop(1, rgbaString(this.coreRgb, 0));

    ctx.fillStyle = grad;
    ctx.beginPath();
    ctx.arc(c.x, c.y, r, 0, Math.PI * 2);
    ctx.fill();
  }
}
