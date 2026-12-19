/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Interactive Player Looks Carousel ported from OpenTune site (looks.js + #looksRail).
 * Allows dragging, stepping with Prev/Next, and clicking any layout to preview it live
 * inside Ariya's interactive Web Player.
 */

import { ChevronLeft, ChevronRight, Sparkles } from "lucide-react";
import { motion } from "motion/react";
import { useCallback, useEffect, useRef, useState } from "react";
import type { PlayerLook } from "../components/ui/PlayerCustomizationTypes";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { SectionHeader } from "../components/ui/SectionHeader";
import { staggerContainer, staggerItemCard } from "../motion/motionSystem";

export interface LookPresetCard {
  id: string;
  title: string;
  subtitle: string;
  look?: PlayerLook;
  immersive?: boolean;
  lyricsFocus?: boolean;
  badge: string;
}

const LOOK_CARDS: readonly LookPresetCard[] = [
  {
    id: "classic",
    title: "Classic",
    subtitle: "Framed square cover, title, lyrics & tactile seekbar",
    look: "classic",
    badge: "Default",
  },
  {
    id: "vinyl",
    title: "Vinyl Disc",
    subtitle: "Spinning record grooves with center cover label",
    look: "vinyl",
    badge: "Animated",
  },
  {
    id: "cassette",
    title: "Cassette Deck",
    subtitle: "Twin rotating tape reels over dimmed album art",
    look: "cassette",
    badge: "Retro",
  },
  {
    id: "halo",
    title: "Ambient Halo",
    subtitle: "Circular artwork ringed with a breathing accent glow",
    look: "halo",
    badge: "Reactive",
  },
  {
    id: "polaroid",
    title: "Polaroid",
    subtitle: "Tilted instant photo card with crisp title strip",
    look: "polaroid",
    badge: "Framed",
  },
  {
    id: "minimal",
    title: "Minimal",
    subtitle: "Borderless cover, controls, and clean negative space",
    look: "minimal",
    badge: "Clean",
  },
  {
    id: "immersive",
    title: "Immersive Bleed",
    subtitle: "Full-bleed artwork melting seamlessly into controls",
    immersive: true,
    badge: "Full-Bleed",
  },
  {
    id: "lyrics",
    title: "Lyrics First",
    subtitle: "Word-by-word synced lyrics front and center",
    look: "classic",
    lyricsFocus: true,
    badge: "Karaoke",
  },
];

interface PlayerLooksSectionProps {
  activeLook: PlayerLook;
  isImmersive: boolean;
  onApplyLook: (card: LookPresetCard) => void;
}

export function PlayerLooksSection({
  activeLook,
  isImmersive,
  onApplyLook,
}: PlayerLooksSectionProps) {
  const railRef = useRef<HTMLDivElement | null>(null);
  const [canPrev, setCanPrev] = useState(false);
  const [canNext, setCanNext] = useState(true);
  const [dragging, setDragging] = useState(false);
  const dragStateRef = useRef({
    down: false,
    moved: false,
    startX: 0,
    startScroll: 0,
  });

  const syncButtons = useCallback(() => {
    const rail = railRef.current;
    if (!rail) return;
    const maxScroll = Math.max(0, rail.scrollWidth - rail.clientWidth);
    setCanPrev(rail.scrollLeft > 2);
    setCanNext(rail.scrollLeft < maxScroll - 2);
  }, []);

  useEffect(() => {
    const rail = railRef.current;
    if (!rail) return;
    rail.scrollLeft = 0;
    syncButtons();
    window.addEventListener("resize", syncButtons);
    return () => window.removeEventListener("resize", syncButtons);
  }, [syncButtons]);

  const step = (dir: -1 | 1) => {
    const rail = railRef.current;
    if (!rail) return;
    const first = rail.children[0] as HTMLElement | undefined;
    const second = rail.children[1] as HTMLElement | undefined;
    const pitch =
      first && second ? second.offsetLeft - first.offsetLeft : 280;
    const maxScroll = Math.max(0, rail.scrollWidth - rail.clientWidth);
    const target = Math.max(
      0,
      Math.min(maxScroll, Math.round((rail.scrollLeft + dir * 2 * pitch) / pitch) * pitch)
    );
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    rail.scrollTo({ left: target, behavior: reduce ? "auto" : "smooth" });
  };

  return (
    <section id="looks" className="relative z-10 py-14 sm:py-18">
      <div className="mx-auto max-w-7xl px-5 sm:px-8">
        <ScrollReveal>
          <div className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
            <SectionHeader
              kicker="PLAYER LAYOUTS"
              title="A player that adapts to your mood."
              subtitle="Switch between 8 Now Playing looks — click any card to preview it live in the player above."
            />

            <div className="flex shrink-0 items-center gap-2">
              <button
                type="button"
                aria-label="Scroll layouts back"
                disabled={!canPrev}
                onClick={() => step(-1)}
                className="btn-glass glass-clear flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-[var(--border-hairline)] text-[var(--text-primary)] transition-colors hover:border-[var(--border-strong)] disabled:cursor-not-allowed disabled:opacity-35"
              >
                <ChevronLeft className="h-4 w-4" aria-hidden="true" />
              </button>
              <button
                type="button"
                aria-label="Scroll layouts forward"
                disabled={!canNext}
                onClick={() => step(1)}
                className="btn-glass glass-clear flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-[var(--border-hairline)] text-[var(--text-primary)] transition-colors hover:border-[var(--border-strong)] disabled:cursor-not-allowed disabled:opacity-35"
              >
                <ChevronRight className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          </div>
        </ScrollReveal>

          <motion.div
            variants={staggerContainer}
            initial="hidden"
            animate="visible"
            ref={railRef}
            onScroll={syncButtons}
          onPointerDown={(e) => {
            if (e.pointerType !== "mouse" || e.button !== 0) return;
            const rail = railRef.current;
            if (!rail) return;
            dragStateRef.current = {
              down: true,
              moved: false,
              startX: e.clientX,
              startScroll: rail.scrollLeft,
            };
          }}
          onPointerMove={(e) => {
            const st = dragStateRef.current;
            const rail = railRef.current;
            if (!st.down || !rail) return;
            const dx = e.clientX - st.startX;
            if (!st.moved && Math.abs(dx) > 5) {
              st.moved = true;
              setDragging(true);
            }
            if (st.moved) {
              rail.scrollLeft = st.startScroll - dx;
            }
          }}
          onPointerUp={() => {
            dragStateRef.current.down = false;
            window.setTimeout(() => setDragging(false), 40);
          }}
          onPointerCancel={() => {
            dragStateRef.current.down = false;
            setDragging(false);
          }}
          className={`yds-no-scrollbar mt-8 flex gap-4 overflow-x-auto pb-2 select-none ${
            dragging ? "cursor-grabbing" : "cursor-grab"
          }`}
        >
          {LOOK_CARDS.map((card) => {
            const selected = card.immersive
              ? isImmersive
              : !isImmersive && !card.lyricsFocus && card.look === activeLook;
            return (
              <motion.button
                key={card.id}
                type="button"
                whileHover={{ y: -6 }}
                whileTap={{ scale: 0.97 }}
                variants={staggerItemCard}
                onClick={() => {
                  if (dragStateRef.current.moved) return;
                  onApplyLook(card);
                }}
                className={`group flex w-[230px] shrink-0 cursor-pointer flex-col justify-between rounded-[var(--radius-segment-outer)] border p-4 text-left transition-all duration-250 ${
                  selected
                    ? "border-[var(--accent)] bg-[var(--accent-soft)] shadow-[0_10px_28px_-10px_var(--accent-glow)]"
                    : "glass-card glass-hover border-[var(--border-hairline)] hover:border-[var(--border-strong)]"
                }`}
              >
                {/* Mini interactive visual preview */}
                <div className="mb-4 flex h-32 w-full items-center justify-center overflow-hidden rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/90 p-3">
                  {card.id === "vinyl" && (
                    <div className="ariya-vinyl-spin relative flex h-20 w-20 items-center justify-center rounded-full border border-white/15 bg-[#121216]">
                      <div className="h-9 w-9 rounded-full bg-gradient-to-br from-[var(--accent)] to-indigo-500" />
                      <div className="absolute h-2.5 w-2.5 rounded-full bg-[var(--bg-canvas)]" />
                    </div>
                  )}
                  {card.id === "cassette" && (
                    <div className="flex h-16 w-28 flex-col justify-between rounded-lg border border-white/20 bg-[#181820] p-2">
                      <div className="flex justify-around">
                        <span className="ariya-reel-spin h-5 w-5 rounded-full border-2 border-dashed border-[var(--accent-luminous)]" />
                        <span className="ariya-reel-spin h-5 w-5 rounded-full border-2 border-dashed border-[var(--accent-luminous)]" />
                      </div>
                      <div className="mx-auto h-2 w-16 rounded-full bg-white/15" />
                    </div>
                  )}
                  {card.id === "halo" && (
                    <div className="relative flex items-center justify-center">
                      <span className="ariya-halo-pulse absolute h-20 w-20 rounded-full bg-[var(--accent-glow)] blur-md" />
                      <span className="relative h-14 w-14 rounded-full border-2 border-[var(--accent)] bg-gradient-to-tr from-[var(--accent)]/60 to-fuchsia-400/50" />
                    </div>
                  )}
                  {card.id === "polaroid" && (
                    <div className="-rotate-3 rounded bg-[#f4f1ea] p-1.5 pb-3 shadow-md transition-transform group-hover:rotate-0">
                      <div className="h-14 w-14 rounded-xs bg-gradient-to-br from-[var(--accent)] to-purple-900" />
                    </div>
                  )}
                  {card.id === "classic" && (
                    <div className="flex flex-col items-center gap-2">
                      <div className="h-14 w-14 rounded-lg border border-white/20 bg-gradient-to-br from-[var(--accent)] to-violet-800" />
                      <div className="h-1.5 w-16 rounded-full bg-white/25" />
                    </div>
                  )}
                  {card.id === "minimal" && (
                    <div className="flex flex-col items-center gap-2.5">
                      <div className="h-12 w-12 rounded-md bg-white/15" />
                      <div className="h-1 w-12 rounded-full bg-white/20" />
                    </div>
                  )}
                  {card.id === "immersive" && (
                    <div className="relative h-full w-full overflow-hidden rounded-md bg-gradient-to-b from-[var(--accent)]/55 via-[var(--accent)]/20 to-transparent">
                      <div className="absolute inset-x-3 bottom-2.5 h-2 rounded-full bg-white/35" />
                    </div>
                  )}
                  {card.id === "lyrics" && (
                    <div className="flex w-full flex-col gap-1.5 px-2 text-left font-sans text-[11px] font-bold">
                      <span className="text-white/35">Every street is</span>
                      <span className="text-[var(--accent-luminous)]">
                        a glowing melody
                      </span>
                      <span className="text-white/35">Sing it back now</span>
                    </div>
                  )}
                </div>

                <div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-sans text-sm font-bold text-[var(--text-primary)]">
                      {card.title}
                    </span>
                    <span className="inline-flex items-center gap-1 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/75 px-2 py-0.5 font-mono text-[10px] tracking-wider text-[var(--accent-luminous)] uppercase">
                      {selected && (
                        <Sparkles className="h-2.5 w-2.5" aria-hidden="true" />
                      )}
                      {selected ? "Active" : card.badge}
                    </span>
                  </div>
                  <p className="mt-1.5 font-sans text-xs leading-relaxed text-[var(--text-secondary)]">
                    {card.subtitle}
                  </p>
                </div>
              </motion.button>
            );
          })}
        </motion.div>
      </div>
    </section>
  );
}
