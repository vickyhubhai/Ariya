/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

export type SplashPhase = "dust" | "gather" | "ignite" | "burst" | "idle";

export type SplashShape = "wave" | "lightning" | "constellation";

export const SPLASH_SHAPES: readonly SplashShape[] = [
  "wave",
  "lightning",
  "constellation",
] as const;

export const SplashConfig = {
  MAX_MEMBERS: 96,
  SLOTS_LIGHTNING: 40,
  SLOTS_WAVE: 48,
  SLOTS_CONSTELLATION: 28,

  getSlotCount(shape: SplashShape): number {
    switch (shape) {
      case "lightning":
        return this.SLOTS_LIGHTNING;
      case "constellation":
        return this.SLOTS_CONSTELLATION;
      case "wave":
      default:
        return this.SLOTS_WAVE;
    }
  },

  // Tuned to ~1.3s total one-shot web intro (Gather 600ms + Ignite 340ms + Burst 360ms)
  Timings: {
    DUST_DURATION_MS: 0,
    GATHER_SHAPE_MS: 600,
    IGNITE_FULL_MS: 340,
    BURST_FULL_MS: 360,
  },

  Spawn: {
    RING_INNER: 140,
    RING_WIDTH: 180,
    SPEED_BASE: 0.25,
    SPEED_VAR: 0.35,
    SWIRL_BASE: 1.4,
    SWIRL_VAR: 1.2,
  },

  Settle: {
    CONVERGE_DIST: 2.2,
  },

  Wave: {
    STROKE_WIDTH_PX: 2.0,
    FADE_END_RATIO: 0.55,
    FADE_POWER: 2.0,
    DURATION_MS: 620,
  },

  Physics: {
    SPRING_K_NORMAL: 0.42,
    SPRING_K_TRANSIT: 0.48,
    DAMPING_FORMING: 0.8,
    DAMPING_BURST: 0.965,
    DAMPING_FREE: 0.972,

    SPEED_CLAMP_FORMING: 22,
    SPEED_CLAMP_BURST: 48,
    SPEED_CLAMP_FREE: 9,

    FORM_GATHER: 0.16,
    SWIRL_FACTOR: 0.14,
    SWIRL_MIN_DIST: 8,
    BURST_DEPTH_DAMP_FACTOR: 0.018,

    wD: 0.055,
    gD: 0.05,
    vD: 0.0022,
    bD: 0.02,
    MAX_STEP: 1.5,
  },

  Burst: {
    EXPLODE_POWER: 17,
    MEMBER_BOOST: 1.6,
    FLOATER_BOOST: 0.85,
    SCALE_GROWTH: 0.3,
    LINK_FADE_MULT: 2.8,
    POST_BURST_FRAMES: 130,
    SHOCKWAVE_RADIUS_FACTOR: 1.2,
    SHOCKWAVE_ALPHA_BURST: 1.0,
  },

  Effects: {
    PULSE_WAVE_SPEED: 0.38,
    STAR_STAGGER_MS: 48,
    MAX_HALO_PX: 28,
    LINK_DISTANCE_PX: 150,
    TARGET_SIZE_PX: 272,
  },

  Look: {
    LINK_BINS: 16,
    Links: {
      LINE_WIDTH_PX: 1.7,
      APPEAR_MIN_FORM: 0.45,
      APPEAR_RANGE: 0.55,
      RAW_ALPHA_FACTOR: 0.72,
      WAVE_DIST_FACTOR: 0.12,
      WAVE_BOOST_BIN: 0.4,
      WAVE_BOOST_WIDTH: 1.6,
    },
    Glow: {
      HEIGHT_FACTOR: 0.65,
      STOP_MID: 0.35,
      SPRITE_ALPHAS: [1, 0.72, 0.3, 0.09, 0.025, 0] as readonly number[],
      SPRITE_STOPS: [0, 0.1, 0.24, 0.5, 0.78, 1] as readonly number[],
      STRENGTH_ALPHA_BASE: 0.18,
      STRENGTH_ALPHA_MID: 0.07,
    },
    Halo: {
      STAR_BASE_HEIGHT_FACTOR: 0.026,
      STAR_HALO_FACTOR: 1.8,
      STAR_BODY_HALO_FACTOR: 1.6,
      STAR_FLARE_ALPHA: 0.38,
      STAR_SPRITE_ALPHA: 0.45,
      OUTER_SPRITE_ALPHA: 0.55,
      MEMBER_ALPHA_BASE: 0.95,
      FLOATER_ALPHA_BASE: 0.4,
      GLOW_MIX_BASE: 0.45,
      GLOW_MIX_FACTOR: 0.55,
      CORE_WAVE_BOOST_THRESHOLD: 0.12,
    },
    Flash: {
      DURATION_MS: 120,
      MAX_ALPHA: 0.25,
      RADIUS_PX: 220,
    },
    Cutoffs: {
      FORM_GLOW: 0.005,
      FORM_LINKS: 0.01,
      RAW_ALPHA_LINKS: 0.01,
      PARTICLE_ALPHA: 0.005,
      STAR_ALPHA: 0.005,
      FLASH_ALPHA: 0.005,
    },
  },
} as const;
