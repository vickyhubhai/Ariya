/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 * Unified Motion System — shared easing curves, springs, durations, and variants.
 */

import type { Transition, Variants } from "motion/react";

export const ARIYA_EASE = [0.22, 1, 0.36, 1] as const;

export const ARIYA_DURATION = {
  fast: 0.18,
  normal: 0.36,
  cinematic: 0.62,
} as const;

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
  hidden: { opacity: 0, scale: 0.95, y: 12 },
  visible: {
    opacity: 1,
    scale: 1,
    y: 0,
    transition: { duration: 0.26, ease: ARIYA_EASE },
  },
  exit: {
    opacity: 0,
    scale: 0.96,
    y: 8,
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

export const staggerContainer: Variants = {
  hidden: {},
  visible: {
    transition: {
      staggerChildren: 0.06,
      delayChildren: 0.04,
    },
  },
};

export const staggerItem: Variants = {
  hidden: { opacity: 0, y: 18, scale: 0.98 },
  visible: {
    opacity: 1,
    y: 0,
    scale: 1,
    transition: { duration: 0.5, ease: ARIYA_EASE },
  },
};
