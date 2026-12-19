/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { SplashConfig, type SplashPhase, type SplashShape } from "./splashConfig";
import {
  assignSlotsGreedy,
  buildShapeSlots,
  getSplashCenter,
  type Point2D,
  type ShapeSlots,
} from "./splashShapes";

export interface SplashParticle {
  x: number;
  y: number;
  vx: number;
  vy: number;
  targetX: number;
  targetY: number;
  radius: number;
  baseRadius: number;
  depth: number;
  seed: number;
  pulse: number;
  phase: number;
  breath: number;
  lum: number;
  ring: number;
  isMember: boolean;
  isRare: boolean;
  slotIndex: number;
  isLocked: boolean;
}

export interface SplashShockwave {
  x: number;
  y: number;
  maxRadius: number;
  radius: number;
  alpha: number;
  elapsedMs: number;
  durationMs: number;
}

function fractSin(seed: number): number {
  return Math.abs(Math.sin(seed * 311.7 + 74.7) * 43758) % 1;
}

function baseRadiusFor(depth: number, seed: number, isRare: boolean): number {
  const m = fractSin(seed);
  return (0.75 + depth * 2.9 + m * 1.5) * (isRare ? 1.5 : 1) * 1.15;
}

function pulseFor(seed: number): number {
  return 0.35 + fractSin(seed) * 0.9;
}

function breathFor(pulse: number): number {
  return 0.15 + pulse * 0.5;
}

function lumFor(seed: number, isRare: boolean): number {
  return (0.55 + fractSin(seed) * 0.55) * (isRare ? 1.55 : 1);
}

function clamp(v: number, min: number, max: number): number {
  return Math.max(min, Math.min(max, v));
}

export function noiseField(x: number, y: number, seed: number): number {
  const phase = seed * Math.PI * 2;
  return (
    Math.sin(x * 1.37 + y * 0.71 + phase) * 0.5 +
    Math.sin(x * 2.13 - y * 1.17 + phase * 1.83) * 0.3 +
    Math.sin(x * 0.61 + y * 1.93 + phase * 0.47) * 0.2
  );
}

export class SplashEngine {
  particles: SplashParticle[] = [];
  shockwave: SplashShockwave | null = null;

  currentPhase: SplashPhase = "gather";
  shape: SplashShape = "wave";
  width = 0;
  height = 0;

  formStrength = 0;
  globalOpacity = 1;
  postBurstFrames = 0;
  pulseWave = 0;
  gleamProgress = -1;
  particleScale = 1;
  particleAlpha = 1;
  phaseElapsedMs = 0;
  currentTimeMs = 0;

  currentShapeData: ShapeSlots = { slots: [], loops: [], tips: [] };
  slots: Point2D[] = [];

  init(width: number, height: number, shape: SplashShape = "wave"): void {
    this.width = width;
    this.height = height;
    this.shape = shape;
    this.shockwave = null;
    this.postBurstFrames = 0;
    this.pulseWave = 0;
    this.gleamProgress = -1;
    this.particles = [];

    this.currentShapeData = buildShapeSlots(shape, width, height);
    const center = getSplashCenter(width, height);
    const activeMembers = clamp(
      SplashConfig.getSlotCount(shape),
      12,
      SplashConfig.MAX_MEMBERS
    );

    for (let i = 0; i < activeMembers; i++) {
      const r =
        SplashConfig.Spawn.RING_INNER +
        Math.random() * SplashConfig.Spawn.RING_WIDTH;
      const angle = Math.random() * Math.PI * 2;
      const cosA = Math.cos(angle);
      const sinA = Math.sin(angle);

      const startX = center.x + cosA * r;
      const startY = center.y + sinA * r;

      const speed =
        SplashConfig.Spawn.SPEED_BASE +
        Math.random() * SplashConfig.Spawn.SPEED_VAR;
      const tangentSign = Math.random() > 0.5 ? 1 : -1;
      const swirlSpeed =
        (SplashConfig.Spawn.SWIRL_BASE +
          Math.random() * SplashConfig.Spawn.SWIRL_VAR) *
        tangentSign;

      const depth = Math.random();
      const seed = Math.random();
      const isRare = Math.random() < SplashConfig.Physics.wD;
      const baseRadius = baseRadiusFor(depth, seed, isRare);
      const pulse = pulseFor(seed);

      this.particles.push({
        x: startX,
        y: startY,
        vx: cosA * speed - sinA * swirlSpeed,
        vy: sinA * speed + cosA * swirlSpeed,
        targetX: center.x,
        targetY: center.y,
        radius: baseRadius,
        baseRadius,
        depth,
        seed,
        pulse,
        phase: Math.random() * Math.PI * 2,
        breath: breathFor(pulse),
        lum: lumFor(seed, isRare),
        ring: i % 2,
        isMember: true,
        isRare,
        slotIndex: -1,
        isLocked: false,
      });
    }

    this.bindSlots();
    this.setPhase("gather");
  }

  resize(width: number, height: number): void {
    if (width <= 0 || height <= 0) return;
    this.width = width;
    this.height = height;
    this.currentShapeData = buildShapeSlots(this.shape, width, height);
    this.bindSlots();
  }

  private bindSlots(): void {
    const currentSlots = this.currentShapeData.slots;
    this.slots = currentSlots;
    if (currentSlots.length === 0) return;

    const targetCount = Math.min(currentSlots.length, this.particles.length);
    const memberPositions: Point2D[] = [];
    for (let i = 0; i < this.particles.length; i++) {
      this.particles[i].isMember = i < targetCount;
      if (i < targetCount) {
        memberPositions.push({ x: this.particles[i].x, y: this.particles[i].y });
      } else {
        this.particles[i].slotIndex = -1;
      }
    }

    const assignment = assignSlotsGreedy(memberPositions, currentSlots);
    const center = getSplashCenter(this.width, this.height);

    for (let i = 0; i < targetCount; i++) {
      const slotIdx = assignment[i] ?? -1;
      const target =
        slotIdx >= 0 && slotIdx < currentSlots.length
          ? currentSlots[slotIdx]
          : center;
      const p = this.particles[i];
      p.targetX = target.x;
      p.targetY = target.y;
      p.slotIndex = slotIdx;
    }
  }

  setPhase(next: SplashPhase): void {
    if (this.currentPhase === "burst" && next === "burst") return;
    this.currentPhase = next;
    this.phaseElapsedMs = 0;
    this.particleScale = 1;
    this.particleAlpha = next === "idle" ? 0 : 1;
    this.gleamProgress = next === "ignite" ? 0 : -1;

    switch (next) {
      case "dust":
        this.formStrength = 0;
        this.globalOpacity = 0;
        break;
      case "gather":
        this.formStrength = SplashConfig.Physics.FORM_GATHER;
        break;
      case "ignite":
        this.formStrength = 1;
        break;
      case "burst": {
        const c = getSplashCenter(this.width, this.height);
        this.triggerShockwave(c.x, c.y, SplashConfig.Burst.SHOCKWAVE_ALPHA_BURST);
        this.triggerExplosion(c, SplashConfig.Burst.EXPLODE_POWER);
        break;
      }
      case "idle":
        this.formStrength = 0;
        break;
    }
  }

  private triggerExplosion(center: Point2D, power: number): void {
    this.postBurstFrames = SplashConfig.Burst.POST_BURST_FRAMES;
    for (const p of this.particles) {
      const dx = p.x - center.x;
      const dy = p.y - center.y;
      const dist = Math.hypot(dx, dy) + 0.1;
      const nx = dx / dist;
      const ny = dy / dist;
      const mult = p.isMember
        ? SplashConfig.Burst.MEMBER_BOOST
        : SplashConfig.Burst.FLOATER_BOOST;
      const depthScale = 0.8 + p.depth * 0.45;
      const m = power * mult * depthScale * (0.7 + Math.random() * 0.7);
      const swirl = (Math.random() - 0.5) * m * 0.12;
      p.vx = nx * m - ny * swirl;
      p.vy = ny * m + nx * swirl;
    }
  }

  private triggerShockwave(cx: number, cy: number, alpha: number): void {
    const maxRadius =
      Math.hypot(this.width, this.height) *
      SplashConfig.Burst.SHOCKWAVE_RADIUS_FACTOR;
    this.shockwave = {
      x: cx,
      y: cy,
      maxRadius,
      radius: 0,
      alpha,
      elapsedMs: 0,
      durationMs: SplashConfig.Wave.DURATION_MS,
    };
  }

  update(dt: number, nowMs: number): void {
    this.currentTimeMs = nowMs;
    const step = clamp(dt * 60, 0.5, SplashConfig.Physics.MAX_STEP);
    this.phaseElapsedMs += dt * 1000;

    if (this.postBurstFrames > 0) this.postBurstFrames--;

    if (this.currentPhase === "gather") {
      const gatherLimit = SplashConfig.Timings.GATHER_SHAPE_MS;
      const t = clamp(this.phaseElapsedMs / gatherLimit, 0, 1);
      const easeOut = 1 - (1 - t) * (1 - t) * (1 - t);
      this.formStrength = Math.max(this.formStrength, easeOut);

      let memberCount = 0;
      let totalDist = 0;
      for (const p of this.particles) {
        if (p.isMember && p.slotIndex >= 0) {
          memberCount++;
          totalDist += Math.hypot(p.x - p.targetX, p.y - p.targetY);
        }
      }
      const avgDist = memberCount > 0 ? totalDist / memberCount : 0;
      const converged =
        memberCount > 0 && avgDist < SplashConfig.Settle.CONVERGE_DIST;
      if (converged || this.phaseElapsedMs >= gatherLimit) {
        this.setPhase("ignite");
      }
    } else if (this.currentPhase === "ignite") {
      this.formStrength = 1;
      const igniteLimit = SplashConfig.Timings.IGNITE_FULL_MS;
      const igniteProgress = clamp(this.phaseElapsedMs / igniteLimit, 0, 1);
      this.gleamProgress = clamp(igniteProgress / 0.75, 0, 1);

      // Lightning breathes with a slow, subtle energy pulse during ignite
      // (smooth sine, no flicker), layered under the renderer's gleam sweep.
      if (this.shape === "lightning") {
        this.particleAlpha = 0.94 + 0.06 * Math.sin(nowMs * 0.012);
      }

      const pinchT = clamp((igniteProgress - 0.6) / 0.4, 0, 1);
      const pinch = 1 - pinchT * pinchT * 0.18;
      const c = getSplashCenter(this.width, this.height);

      for (const p of this.particles) {
        if (p.isMember && p.slotIndex >= 0 && p.slotIndex < this.slots.length) {
          const baseSlot = this.slots[p.slotIndex];
          p.targetX = c.x + (baseSlot.x - c.x) * pinch;
          p.targetY = c.y + (baseSlot.y - c.y) * pinch;
        }
      }

      if (this.phaseElapsedMs >= igniteLimit) {
        this.setPhase("burst");
      }
    } else if (this.currentPhase === "burst") {
      const burstLimit = SplashConfig.Timings.BURST_FULL_MS;
      const progress = clamp(this.phaseElapsedMs / burstLimit, 0, 1);
      const easeOut = 1 - (1 - progress) * (1 - progress) * (1 - progress);
      const fade = (1 - progress) * (1 - progress);
      this.particleScale = 1 + easeOut * SplashConfig.Burst.SCALE_GROWTH;
      this.particleAlpha = clamp(fade, 0, 1);
      this.formStrength = clamp(
        1 - progress * SplashConfig.Burst.LINK_FADE_MULT,
        0,
        1
      );

      if (this.phaseElapsedMs >= burstLimit) {
        this.formStrength = 0;
        this.setPhase("idle");
      }
    }

    if (this.shockwave) {
      this.shockwave.elapsedMs += dt * 1000;
      const t = clamp(
        this.shockwave.elapsedMs / this.shockwave.durationMs,
        0,
        1
      );
      if (t >= 1) {
        this.shockwave = null;
      } else {
        const eased = 1 - (1 - t) * (1 - t);
        this.shockwave.radius =
          this.shockwave.maxRadius * SplashConfig.Wave.FADE_END_RATIO * eased;
      }
    }

    if (this.formStrength > 0.5) {
      this.pulseWave =
        (this.pulseWave + dt * SplashConfig.Effects.PULSE_WAVE_SPEED) % 1;
    }

    this.updateParticles(step, nowMs);
  }

  private updateParticles(step: number, nowMs: number): void {
    const isForming =
      this.currentPhase === "gather" || this.currentPhase === "ignite";
    const isBursting =
      this.currentPhase === "burst" || this.postBurstFrames > 0;
    const timeSec = nowMs / 1000;

    const dampMember = Math.pow(SplashConfig.Physics.DAMPING_FORMING, step);
    const dampFloater = Math.pow(SplashConfig.Physics.DAMPING_FREE, step);
    const springForce = SplashConfig.Physics.SPRING_K_NORMAL * this.formStrength;

    for (const p of this.particles) {
      if (!isBursting && p.isMember && (isForming || this.formStrength > 0)) {
        // Wave formation flows gently along sine currents, scaled by form
        // strength so it settles in smoothly and stays inside the logo area.
        let flowTx = p.targetX;
        let flowTy = p.targetY;
        if (this.shape === "wave" && isForming) {
          const amp = this.formStrength;
          flowTx += Math.sin(nowMs * 0.004 + p.targetX * 0.02) * 2 * amp;
          flowTy += Math.cos(nowMs * 0.0032 + p.targetX * 0.015) * 4 * amp;
        }
        const dx = flowTx - p.x;
        const dy = flowTy - p.y;
        const distSq = dx * dx + dy * dy;

        if (distSq < 0.25) {
          p.x = flowTx;
          p.y = flowTy;
          p.vx = 0;
          p.vy = 0;
          p.isLocked = true;
        } else {
          p.isLocked = false;
          const dist = Math.sqrt(distSq);
          const swirlFactor =
            isForming && dist > SplashConfig.Physics.SWIRL_MIN_DIST
              ? clamp(1 - this.formStrength, 0, 1) *
                SplashConfig.Physics.SWIRL_FACTOR
              : 0;
          const pullX = dx * springForce - dy * swirlFactor;
          const pullY = dy * springForce + dx * swirlFactor;

          p.vx = (p.vx + pullX) * dampMember;
          p.vy = (p.vy + pullY) * dampMember;

          const maxSpeed = SplashConfig.Physics.SPEED_CLAMP_FORMING;
          const speedSq = p.vx * p.vx + p.vy * p.vy;
          if (speedSq > maxSpeed * maxSpeed) {
            const scale = maxSpeed / Math.sqrt(speedSq);
            p.vx *= scale;
            p.vy *= scale;
          }

          p.x += p.vx * step;
          p.y += p.vy * step;
        }
      } else {
        p.isLocked = false;
        const angle =
          noiseField(
            (p.x + p.y * 0.7) * SplashConfig.Physics.vD,
            timeSec * SplashConfig.Physics.gD,
            p.seed
          ) * Math.PI;
        const drift = SplashConfig.Physics.bD * (0.5 + p.depth * 0.5);
        const burstDamp = Math.pow(
          SplashConfig.Physics.DAMPING_BURST -
            (1 - p.depth) * SplashConfig.Physics.BURST_DEPTH_DAMP_FACTOR,
          step
        );
        const damp = isBursting ? burstDamp : dampFloater;

        p.vx = (p.vx + Math.cos(angle) * drift * step) * damp;
        p.vy = (p.vy + Math.sin(angle) * drift * step) * damp;

        const maxSpeed = isBursting
          ? SplashConfig.Physics.SPEED_CLAMP_BURST
          : SplashConfig.Physics.SPEED_CLAMP_FREE;
        const speedSq = p.vx * p.vx + p.vy * p.vy;
        if (speedSq > maxSpeed * maxSpeed) {
          const scale = maxSpeed / Math.sqrt(speedSq);
          p.vx *= scale;
          p.vy *= scale;
        }

        p.x += p.vx * step;
        p.y += p.vy * step;
      }

      p.radius =
        p.baseRadius *
        (1 + Math.sin(timeSec * p.pulse + p.phase) * p.breath) *
        this.particleScale;
    }
  }
}
