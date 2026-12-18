/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import en from "./en.json";

export type LocaleKey = keyof typeof en;

export function t(key: LocaleKey): string {
  return en[key];
}
