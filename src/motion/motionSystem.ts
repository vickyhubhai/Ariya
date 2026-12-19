/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 * Unified Motion System — shared easing curves, springs, durations, and variants.
 * Premium animation system for frosted glassmorphism UI with cinematic motion graphics.
 */

import type { Transition, Variants } from "motion/react";

/* ── Core Easings ────────────────────────────────────────────────────────── */

export const ARIYA_EASE = [0.22, 1, 0.36, 1] as const;
export const ARIYA_EASE_OUT = [0.25, 1, 0.5, 1] as const;
export const ARIYA_EASE_IN = [0.4, 0, 1, 1] as const;
export const ARIYA_EASE_BACK_OUT = [0.34, 1.56, 0.64, 1] as const;

/* ── Durations ───────────────────────────────────────────────────────────── */

export const ARIYA_DURATION = {
  instant: 0.08,
  fast: 0.18,
  normal: 0.36,
  smooth: 0.5,
  cinematic: 0.72,
  slow: 1.0,
} as const;

/* ── Springs ─────────────────────────────────────────────────────────────── */

export const ARIYA_SPRING_SNAPPY: Transition = {
  type: "spring",
  stiffness: 420,
  damping: 32,
  mass: 0.8,
};

export const ARIYA_SPRING_SOFT: Transition = {
  type: "spring",
  stiffness: 260,
  damping: 26,
  mass: 0.9,
};

export const ARIYA_SPRING_GENTLE: Transition = {
  type: "spring",
  stiffness: 180,
  damping: 22,
  mass: 1.0,
};

export const ARIYA_SPRING_PLAYFUL: Transition = {
  type: "spring",
  stiffness: 500,
  damping: 30,
  mass: 0.7,
};

/* ── Shared Transition Presets ───────────────────────────────────────────── */

export const ARIYA_TRANSITION = {
  fast: { duration: ARIYA_DURATION.fast, ease: ARIYA_EASE },
  normal: { duration: ARIYA_DURATION.normal, ease: ARIYA_EASE },
  smooth: { duration: ARIYA_DURATION.smooth, ease: ARIYA_EASE_OUT },
  cinematic: { duration: ARIYA_DURATION.cinematic, ease: ARIYA_EASE_BACK_OUT },
  spring: ARIYA_SPRING_SNAPPY,
  springSoft: ARIYA_SPRING_SOFT,
  springGentle: ARIYA_SPRING_GENTLE,
  springPlayful: ARIYA_SPRING_PLAYFUL,
  glass: { duration: 0.5, ease: [0.25, 0.46, 0.45, 0.94] },
} as const;

/* ── Entrance / Exit Variants (Reusable) ─────────────────────────────────── */

export const fadeInVariants: Variants = {
  hidden: { opacity: 0 },
  visible: {
    opacity: 1,
    transition: ARIYA_TRANSITION.normal,
  },
  exit: {
    opacity: 0,
    transition: ARIYA_TRANSITION.fast,
  },
};

export const fadeInUpVariants: Variants = {
  hidden: { opacity: 0, y: 24 },
  visible: {
    opacity: 1,
    y: 0,
    transition: ARIYA_TRANSITION.smooth,
  },
  exit: {
    opacity: 0,
    y: 12,
    transition: ARIYA_TRANSITION.fast,
  },
};

export const fadeInDownVariants: Variants = {
  hidden: { opacity: 0, y: -24 },
  visible: {
    opacity: 1,
    y: 0,
    transition: ARIYA_TRANSITION.smooth,
  },
  exit: {
    opacity: 0,
    y: -12,
    transition: ARIYA_TRANSITION.fast,
  },
};

export const scaleInVariants: Variants = {
  hidden: { opacity: 0, scale: 0.92 },
  visible: {
    opacity: 1,
    scale: 1,
    transition: ARIYA_TRANSITION.springGentle,
  },
  exit: {
    opacity: 0,
    scale: 0.94,
    transition: ARIYA_TRANSITION.fast,
  },
};

export const slideInRightVariants: Variants = {
  hidden: { opacity: 0, x: 32 },
  visible: {
    opacity: 1,
    x: 0,
    transition: ARIYA_TRANSITION.normal,
  },
  exit: {
    opacity: 0,
    x: 20,
    transition: ARIYA_TRANSITION.fast,
  },
};

export const slideInLeftVariants: Variants = {
  hidden: { opacity: 0, x: -32 },
  visible: {
    opacity: 1,
    x: 0,
    transition: ARIYA_TRANSITION.normal,
  },
  exit: {
    opacity: 0,
    x: -20,
    transition: ARIYA_TRANSITION.fast,
  },
};

/* ── Modal / Dialog Variants ─────────────────────────────────────────────── */

export const modalBackdropVariants: Variants = {
  hidden: { opacity: 0 },
  visible: {
    opacity: 1,
    transition: { duration: ARIYA_DURATION.fast, ease: ARIYA_EASE },
  },
  exit: {
    opacity: 0,
    transition: { duration: 0.16, ease: ARIYA_EASE },
  },
};

export const modalPanelVariants: Variants = {
  hidden: { opacity: 0, scale: 0.95, y: 16 },
  visible: {
    opacity: 1,
    scale: 1,
    y: 0,
    transition: { duration: 0.3, ease: ARIYA_EASE_BACK_OUT },
  },
  exit: {
    opacity: 0,
    scale: 0.96,
    y: 12,
    transition: { duration: 0.16, ease: ARIYA_EASE },
  },
};

export const popoverVariants: Variants = {
  hidden: { opacity: 0, scale: 0.96, y: -6 },
  visible: {
    opacity: 1,
    scale: 1,
    y: 0,
    transition: { duration: 0.2, ease: ARIYA_EASE },
  },
  exit: {
    opacity: 0,
    scale: 0.96,
    y: -4,
    transition: { duration: 0.14, ease: ARIYA_EASE },
  },
};

/* ── Bottom Sheet Variants ───────────────────────────────────────────────── */

export const bottomSheetVariants: Variants = {
  hidden: { opacity: 0, y: 40, scale: 0.98 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: 0.4, ease: ARIYA_EASE_BACK_OUT },
  },
  exit: {
    opacity: 0,
    y: 40,
    scale: 0.98,
    transition: { duration: 0.25, ease: ARIYA_EASE },
  },
};

/* ── Stagger Containers & Items ──────────────────────────────────────────── */

export const staggerContainer: Variants = {
  hidden: {},
  visible: {
    transition: {
      staggerChildren: 0.08,
      delayChildren: 0.06,
    },
  },
};

export const staggerContainerTight: Variants = {
  hidden: {},
  visible: {
    transition: {
      staggerChildren: 0.04,
      delayChildren: 0.02,
    },
  },
};

export const staggerItem: Variants = {
  hidden: { opacity: 0, y: 20, scale: 0.98 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: 0.55, ease: ARIYA_EASE_BACK_OUT },
  },
  exit: {
    opacity: 0,
    y: 10,
    scale: 0.98,
    transition: { duration: 0.2, ease: ARIYA_EASE },
  },
};

export const staggerItemCard: Variants = {
  hidden: { opacity: 0, y: 24, scale: 0.96 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: 0.6, ease: ARIYA_EASE_BACK_OUT },
  },
  exit: {
    opacity: 0,
    y: 12,
    scale: 0.96,
    transition: { duration: 0.2, ease: ARIYA_EASE },
  },
};

/* ── Hover / Press / Focus Micro-interaction Presets ─────────────────────── */

export const hoverLift = {
  y: -4,
  transition: ARIYA_TRANSITION.springGentle,
};

export const hoverPress = {
  active: { scale: 0.96 },
  transition: { duration: 0.1 },
};

export const hoverGlow = {
  animate: {
    boxShadow: [
      "0 0 0 0 rgba(168, 85, 247, 0)",
      "0 0 20px 4px rgba(168, 85, 247, 0.35)",
      "0 0 0 0 rgba(168, 85, 247, 0)",
    ],
    transition: { duration: 0.4, repeat: Infinity },
  },
};

/* ── Page / Section Transition Variants ──────────────────────────────────── */

export const pageTransition: Variants = {
  hidden: { opacity: 0, y: 20 },
  visible: {
    opacity: 1,
    y: 0,
    transition: { duration: 0.5, ease: ARIYA_EASE_BACK_OUT },
  },
  exit: {
    opacity: 0,
    y: -10,
    transition: { duration: 0.3, ease: ARIYA_EASE },
  },
};

export const sectionRevealVariants: Variants = {
  hidden: { opacity: 0, y: 30 },
  visible: {
    opacity: 1,
    y: 0,
    transition: { duration: 0.7, ease: [0.23, 1, 0.32, 1] },
  },
};

/* ── Skeleton Loading ────────────────────────────────────────────────────── */

export const skeletonPulse: Variants = {
  hidden: { opacity: 0.4 },
  visible: {
    opacity: 1,
    transition: { duration: 1.2, repeat: Infinity, ease: "easeInOut" },
  },
};

/* ── Progress / Loading Indicators ───────────────────────────────────────── */

export const spinVariants: Variants = {
  visible: {
    rotate: 360,
    transition: { duration: 1.6, repeat: Infinity, ease: "linear" },
  },
};

export const pulseRingVariants: Variants = {
  visible: {
    scale: [1, 1.4, 1],
    opacity: [1, 0.4, 1],
    transition: { duration: 2, repeat: Infinity, ease: "easeInOut" },
  },
};

/* ── Floating / Ambient Motion ───────────────────────────────────────────── */

export const floatVariants: Variants = {
  visible: {
    y: [0, -12, 0],
    transition: {
      duration: 6,
      repeat: Infinity,
      ease: "easeInOut",
    },
  },
};

export const floatSlowVariants: Variants = {
  visible: {
    y: [0, -8, 0],
    transition: {
      duration: 8,
      repeat: Infinity,
      ease: "easeInOut",
    },
  },
};

export const pulseGlowVariants: Variants = {
  visible: {
    opacity: [0.3, 0.7, 0.3],
    scale: [1, 1.05, 1],
    transition: {
      duration: 4,
      repeat: Infinity,
      ease: "easeInOut",
    },
  },
};

export const ambientOrbVariants: Variants = {
  visible: {
    x: [0, 16, 0, -16, 0],
    y: [0, -12, 0, 12, 0],
    transition: {
      duration: 10,
      repeat: Infinity,
      ease: "linear",
    },
  },
};

/* ── Navigation Active Indicator ─────────────────────────────────────────── */

export const navPillVariants: Variants = {
  hidden: { width: 0, opacity: 0 },
  visible: {
    width: "100%",
    opacity: 1,
    transition: ARIYA_SPRING_SNAPPY,
  },
};

/* ── Reduced Motion Helper ───────────────────────────────────────────────── */

export const isReducedMotion = (): boolean => {
  if (typeof window === "undefined") return false;
  return window.matchMedia("(prefers-reduced-motion: reduce)").matches;
};

export const MOTION_CONFIG = {
  reducedMotion: "user" as const,
  layout: true,
  dragConstraints: true,
} as const;
