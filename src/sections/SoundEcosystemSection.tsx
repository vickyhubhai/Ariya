/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Sound architecture, Feature Chips, Ecosystem Trio (Listen Together, Live Radio, Podcasts),
 * and Audio Add-ons guide entry ported from OpenTune's website.
 */

import {
  AudioLines,
  Mic2,
  Plug,
  Radio,
  Sparkles,
  Users,
} from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { AddonsGuideModal } from "../components/ui/AddonsGuideModal";
import { DotSurface } from "../components/ui/DotSurface";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { SectionHeader } from "../components/ui/SectionHeader";
import { staggerContainer, staggerItemCard } from "../motion/motionSystem";

interface SoundEcosystemSectionProps {
  onInteract: (pitch?: number) => void;
}

const SOUND_SPECS: ReadonlyArray<{ title: string; detail: string }> = [
  {
    title: "Best stream first",
    detail: "Ranked by bitrate & codec, upgraded mid-song without a gap.",
  },
  {
    title: "Lossless Audio Add-ons",
    detail: "Connect HTTPS FLAC sources with measured stream verification.",
  },
  {
    title: "15-band EQ & AutoEq",
    detail: "Custom DSP tuning plus corrections for 8,000+ headphones.",
  },
  {
    title: "Bit-perfect USB DAC",
    detail: "Native sample-rate passthrough on Android 14 and newer.",
  },
  {
    title: "Loudness normalization",
    detail: "Quiet and loud tracks levelled cleanly to one steady volume.",
  },
  {
    title: "Crossfade & Automix",
    detail: "Dual-Deck transitions shaped by how one track ends and the next begins.",
  },
];

const FEATURE_CHIPS: ReadonlyArray<string> = [
  "Offline downloads",
  "Android Auto",
  "Cast to speakers",
  "Smart playlists",
  "Spotify import",
  "Last.fm & ListenBrainz",
  "Discord Rich Presence",
  "Sleep timer",
  "Song recognition",
  "Daily mixes",
  "Replay stories",
  "Local files & Subsonic",
];

const ECOSYSTEM_CARDS: ReadonlyArray<{
  title: string;
  desc: string;
  tag: string;
  icon: typeof Users;
}> = [
  {
    title: "Listen Together",
    desc: "Share an encrypted room code so friends hear the exact same second of the track in sync.",
    tag: "Encrypted Sync",
    icon: Users,
  },
  {
    title: "Live Radio",
    desc: "Explore 50,000+ global stations sorted by distance, showing stream format and live bitrate.",
    tag: "50,000+ Stations",
    icon: Radio,
  },
  {
    title: "Podcasts & Local",
    desc: "Follow shows with per-episode resume memory right alongside your local FLAC & Opus library.",
    tag: "Auto Resume",
    icon: Mic2,
  },
];

export function SoundEcosystemSection({
  onInteract,
}: SoundEcosystemSectionProps) {
  const [addonsOpen, setAddonsOpen] = useState(false);

  return (
    <section id="sound" className="relative z-10 py-16 sm:py-20">
      <div className="mx-auto max-w-7xl space-y-14 px-5 sm:px-8">
        {/* Sound Architecture & Feature Chips */}
        <ScrollReveal>
          <div className="grid grid-cols-1 gap-10 lg:grid-cols-12">
            <div className="space-y-4 lg:col-span-5">
              <SectionHeader
                kicker="AUDIO ENGINE"
                title="Sound, taken seriously."
                subtitle="Clean defaults for everyone, and audiophile controls ready when you look for them."
              />
              <div className="pt-2">
                <button
                  type="button"
                  onClick={() => {
                    onInteract(1.08);
                    setAddonsOpen(true);
                  }}
                  className="glass-blur-only active:translate-y-[1px] inline-flex cursor-pointer items-center gap-2 rounded-full border border-[var(--accent-border)] bg-[var(--accent-soft)] px-4 py-2 font-mono text-xs font-semibold text-[var(--accent-luminous)] transition-colors hover:border-[var(--accent)] hover:text-[var(--text-primary)]"
                >
                  <Plug className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>Explore Lossless Add-ons Spec</span>
                </button>
              </div>
            </div>

            <dl className="grid grid-cols-1 gap-x-8 gap-y-5 sm:grid-cols-2 lg:col-span-7">
              {SOUND_SPECS.map((spec) => (
                <div
                  key={spec.title}
                  className="border-t border-[var(--border-hairline)] pt-4"
                >
                  <dt className="flex items-center gap-2 font-sans text-sm font-bold text-[var(--text-primary)]">
                    <AudioLines
                      className="h-3.5 w-3.5 shrink-0 text-[var(--accent)]"
                      aria-hidden="true"
                    />
                    <span>{spec.title}</span>
                  </dt>
                  <dd className="mt-1.5 font-sans text-xs leading-relaxed text-[var(--text-secondary)]">
                    {spec.detail}
                  </dd>
                </div>
              ))}
            </dl>
          </div>

          <ul
            aria-label="Additional Ariya capabilities"
            className="mt-8 flex flex-wrap gap-2"
          >
            {FEATURE_CHIPS.map((chip) => (
              <li
                key={chip}
                className="glass-clear inline-flex items-center gap-1.5 rounded-full border border-[var(--border-hairline)] px-3.5 py-1.5 font-mono text-[11px] text-[var(--text-secondary)]"
              >
                <Sparkles
                  className="h-3 w-3 text-[var(--accent)]"
                  aria-hidden="true"
                />
                <span>{chip}</span>
              </li>
            ))}
          </ul>
        </ScrollReveal>

        {/* Ecosystem Trio */}
        <ScrollReveal>
          <motion.div
            variants={staggerContainer}
            initial="hidden"
            animate="visible"
            className="grid grid-cols-1 gap-5 md:grid-cols-3"
          >
            {ECOSYSTEM_CARDS.map((card) => {
              const Icon = card.icon;
              return (
                <motion.div
                  key={card.title}
                  variants={staggerItemCard}
                  whileHover={{ y: -6 }}
                  whileTap={{ scale: 0.97 }}
                >
                  <DotSurface elevated className="glass-hover p-6 glass-panel accent-transition">
                    <div className="flex items-center justify-between gap-2">
                      <span className="flex h-10 w-10 items-center justify-center rounded-full border border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--accent-luminous)]">
                        <Icon className="h-4 w-4" aria-hidden="true" />
                      </span>
                      <span className="rounded-full border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/70 px-2.5 py-0.5 font-mono text-[10px] tracking-wider text-[var(--text-muted)] uppercase">
                        {card.tag}
                      </span>
                    </div>
                    <h3 className="mt-4 font-sans text-lg font-bold tracking-tight text-[var(--text-primary)]">
                      {card.title}
                    </h3>
                    <p className="mt-1.5 font-sans text-sm leading-relaxed text-[var(--text-secondary)]">
                      {card.desc}
                    </p>
                  </DotSurface>
                </motion.div>
              );
            })}
          </motion.div>
        </ScrollReveal>
      </div>

      <AddonsGuideModal
        open={addonsOpen}
        onClose={() => setAddonsOpen(false)}
      />
    </section>
  );
}
