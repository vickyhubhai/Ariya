/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { ChevronLeft, ChevronRight, X } from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { t, type LocaleKey } from "../locales/i18n";
import { staggerItemCard } from "../motion/motionSystem";

interface ShowcaseScreen {
  id: string;
  src: string;
  titleKey: LocaleKey;
  descKey: LocaleKey;
}

const SHOWCASE_SCREENS: readonly ShowcaseScreen[] = [
  {
    id: "home-hero",
    src: "assets/screenshots/46062.webp",
    titleKey: "showcase_01_title",
    descKey: "showcase_01_desc",
  },
  {
    id: "home-feed",
    src: "assets/screenshots/screen-2.webp",
    titleKey: "showcase_02_title",
    descKey: "showcase_02_desc",
  },
  {
    id: "player-glow",
    src: "assets/screenshots/46064.webp",
    titleKey: "showcase_03_title",
    descKey: "showcase_03_desc",
  },
  {
    id: "player-immersive",
    src: "assets/screenshots/46066.webp",
    titleKey: "showcase_04_title",
    descKey: "showcase_04_desc",
  },
  {
    id: "better-lyrics",
    src: "assets/screenshots/46068.webp",
    titleKey: "showcase_05_title",
    descKey: "showcase_05_desc",
  },
  {
    id: "live-queue",
    src: "assets/screenshots/46070.webp",
    titleKey: "showcase_06_title",
    descKey: "showcase_06_desc",
  },
];

const STAGGER_MS = 90;

interface AppShowcaseSectionProps {
  onInteract: (pitch?: number) => void;
}

/**
 * Real 6-screen Ariya Android showcase with bidirectional IntersectionObserver wave reveal:
 * - Desktop (md+): Row 1 glides up 1 -> 2 -> 3 (+90ms), Row 2 glides up 4 -> 5 -> 6 on scroll,
 *   and resets cleanly on exit so scrolling back replays the rise.
 * - Mobile (< md): Each screen glides up smoothly as it enters the viewport.
 * - Fullscreen Lightbox is portaled to document.body at z-[70] so FloatingMiniPlayer never overlaps it.
 */
export function AppShowcaseSection({ onInteract }: AppShowcaseSectionProps) {
  const [lightboxIdx, setLightboxIdx] = useState<number | null>(null);
  const [revealed, setRevealed] = useState<boolean[]>(() =>
    SHOWCASE_SCREENS.map(() => false)
  );
  // Start at the server-rendered value (true) so hydration matches;
  // the effect below syncs the real viewport width right after mount.
  const [isGridLayout, setIsGridLayout] = useState(true);
  const cardRefs = useRef<Array<HTMLDivElement | null>>([]);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const mq = window.matchMedia("(min-width: 768px)");
    const sync = () => setIsGridLayout(mq.matches);
    sync();
    mq.addEventListener("change", sync);
    return () => mq.removeEventListener("change", sync);
  }, []);

  useEffect(() => {
    const reducedMotion =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    if (reducedMotion || typeof IntersectionObserver === "undefined") {
      setRevealed(SHOWCASE_SCREENS.map(() => true));
      return;
    }

    const observer = new IntersectionObserver(
      (entries) => {
        setRevealed((prev) => {
          let changed = false;
          const next = [...prev];
          for (const entry of entries) {
            const idxAttr = entry.target.getAttribute("data-showcase-idx");
            if (idxAttr === null) continue;
            const idx = Number(idxAttr);
            if (Number.isNaN(idx)) continue;
            const visible = entry.isIntersecting;
            if (next[idx] !== visible) {
              next[idx] = visible;
              changed = true;
            }
          }
          return changed ? next : prev;
        });
      },
      { threshold: 0.1, rootMargin: "0px 0px -20px 0px" }
    );

    cardRefs.current.forEach((el) => {
      if (el) observer.observe(el);
    });

    return () => observer.disconnect();
  }, []);

  useEffect(() => {
    if (lightboxIdx === null) return;

    const prevBody = document.body.style.overflow;
    const prevHtml = document.documentElement.style.overflow;
    document.body.style.overflow = "hidden";
    document.documentElement.style.overflow = "hidden";

    const handleKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        setLightboxIdx(null);
      } else if (e.key === "ArrowRight") {
        setLightboxIdx((prev) =>
          prev === null ? null : (prev + 1) % SHOWCASE_SCREENS.length
        );
      } else if (e.key === "ArrowLeft") {
        setLightboxIdx((prev) =>
          prev === null
            ? null
            : (prev - 1 + SHOWCASE_SCREENS.length) % SHOWCASE_SCREENS.length
        );
      }
    };

    window.addEventListener("keydown", handleKey);
    return () => {
      document.body.style.overflow = prevBody;
      document.documentElement.style.overflow = prevHtml;
      window.removeEventListener("keydown", handleKey);
    };
  }, [lightboxIdx]);

  const activeScreen =
    lightboxIdx !== null ? SHOWCASE_SCREENS[lightboxIdx] : null;

  const lightboxPortal =
    activeScreen && lightboxIdx !== null && typeof document !== "undefined"
      ? createPortal(
          <div
            role="dialog"
            aria-modal="true"
            aria-label={t(activeScreen.titleKey)}
            onClick={() => setLightboxIdx(null)}
            className="glass-blurred fixed inset-0 z-[70] flex flex-col items-center justify-center bg-[var(--bg-lightbox)] p-4 pb-[calc(1rem+env(safe-area-inset-bottom,0px))] sm:p-8"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.95, y: 16 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              transition={{ type: "spring", stiffness: 260, damping: 26, mass: 0.9 }}
              onClick={(e) => e.stopPropagation()}
              className="relative flex max-h-[92vh] w-full max-w-md flex-col items-center gap-4"
            >
              <div className="flex w-full items-center justify-between gap-3">
                <div className="min-w-0">
                  <p className="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
                    {String(lightboxIdx + 1).padStart(2, "0")} /{" "}
                    {String(SHOWCASE_SCREENS.length).padStart(2, "0")}
                  </p>
                  <p className="font-sans truncate text-base font-bold text-[var(--text-primary)]">
                    {t(activeScreen.titleKey)}
                  </p>
                </div>

                <button
                  type="button"
                  aria-label={t("showcase_close")}
                  onClick={() => {
                    onInteract(0.92);
                    setLightboxIdx(null);
                  }}
                  className="accent-transition active:translate-y-[1px] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-strong)] bg-[var(--bg-surface-elevated)] text-[var(--text-primary)]"
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>

              <motion.div
                key={lightboxIdx}
                initial={{ opacity: 0, scale: 0.97, x: 20 }}
                animate={{ opacity: 1, scale: 1, x: 0 }}
                transition={{ duration: 0.35, ease: [0.22, 1, 0.36, 1] }}
                className="relative flex max-h-[70vh] items-center justify-center overflow-hidden rounded-[var(--radius-segment-outer)] border border-[var(--border-strong)] bg-[var(--bg-canvas)] shadow-[var(--shadow-deck)]"
              >
                <img
                  src={activeScreen.src}
                  alt={t(activeScreen.titleKey)}
                  className="block max-h-[70vh] w-auto object-contain select-none"
                />
              </motion.div>

              <div className="flex w-full items-center justify-between gap-4">
                <button
                  type="button"
                  aria-label={t("showcase_prev")}
                  onClick={() => {
                    onInteract(1);
                    setLightboxIdx(
                      (lightboxIdx - 1 + SHOWCASE_SCREENS.length) %
                        SHOWCASE_SCREENS.length
                    );
                  }}
                  className="accent-transition active:translate-y-[1px] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-strong)] bg-[var(--bg-surface-elevated)] text-[var(--text-primary)]"
                >
                  <ChevronLeft className="h-4 w-4" aria-hidden="true" />
                </button>

                <p className="text-center font-sans text-xs text-[var(--text-secondary)]">
                  {t(activeScreen.descKey)}
                </p>

                <button
                  type="button"
                  aria-label={t("showcase_next")}
                  onClick={() => {
                    onInteract(1.05);
                    setLightboxIdx((lightboxIdx + 1) % SHOWCASE_SCREENS.length);
                  }}
                  className="accent-transition active:translate-y-[1px] flex h-10 w-10 shrink-0 cursor-pointer items-center justify-center rounded-[var(--radius-full)] border border-[var(--border-strong)] bg-[var(--bg-surface-elevated)] text-[var(--text-primary)]"
                >
                  <ChevronRight className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>
            </motion.div>
          </div>,
          document.body
        )
      : null;

  return (
    <section id="showcase" className="relative z-10 py-16 sm:py-20">
      <div className="mx-auto max-w-7xl px-5 sm:px-8">
        <ScrollReveal className="mb-10 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="space-y-3">
            <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
              {t("showcase_kicker")}
            </p>
            <h2
              className="font-display text-3xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-4xl"
              style={{ textWrap: "balance" }}
            >
              {t("showcase_title")}
            </h2>
            <p className="max-w-2xl font-sans text-base leading-relaxed text-[var(--text-secondary)]">
              {t("showcase_subtitle")}
            </p>
          </div>

          <p className="font-mono text-[11px] tracking-wider text-[var(--text-muted)] uppercase md:hidden">
            {t("showcase_swipe_hint")}
          </p>
        </ScrollReveal>

        {/* Mobile: horizontal snap-scroll strip; Tablet/Desktop: 3x2 matte gallery with true 650ms wave reveal */}
        <div className="yds-no-scrollbar -mx-5 flex snap-x snap-mandatory gap-4 overflow-x-auto px-5 pb-2 md:mx-0 md:grid md:grid-cols-3 md:gap-6 md:overflow-visible md:px-0 md:pb-0">
          {SHOWCASE_SCREENS.map((screen, idx) => {
            const isShown = revealed[idx];
            const delayMs = isShown
              ? isGridLayout
                ? (idx % 3) * STAGGER_MS
                : 0
              : 0;

            return (
              <motion.div
                key={screen.id}
                ref={(el) => {
                  cardRefs.current[idx] = el;
                }}
                data-showcase-idx={idx}
                style={{ transitionDelay: `${delayMs}ms` }}
                whileHover={{ y: -6 }}
                whileTap={{ scale: 0.97 }}
                variants={staggerItemCard}
                initial="hidden"
                animate={isShown ? "visible" : "hidden"}
                className={`w-[72vw] max-w-[268px] shrink-0 snap-center will-change-transform transition-[transform,opacity] duration-[650ms] ease-[cubic-bezier(0.22,1,0.36,1)] md:w-auto md:max-w-none ${
                  isShown
                    ? "translate-y-0 scale-100 opacity-100"
                    : "translate-y-14 scale-[0.97] opacity-0"
                }`}
              >
                <button
                  type="button"
                  onClick={() => {
                    onInteract(1.06);
                    setLightboxIdx(idx);
                  }}
                  className="group accent-transition active:translate-y-[1px] flex h-full w-full cursor-pointer flex-col overflow-hidden rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] p-3 text-left glass-card accent-transition hover:border-[var(--border-strong)]"
                >
                  <div className="relative w-full overflow-hidden rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]">
                    <img
                      src={screen.src}
                      alt={t(screen.titleKey)}
                      width={332}
                      height={720}
                      loading="lazy"
                      decoding="async"
                      className="block aspect-[9/19.5] w-full object-cover object-top transition-transform duration-300 group-hover:scale-[1.02] select-none"
                    />
                  </div>

                  <div className="mt-3.5 space-y-1 px-1 pb-1">
                    <p className="font-sans text-sm font-bold tracking-tight text-[var(--text-primary)]">
                      {t(screen.titleKey)}
                    </p>
                    <p className="font-sans text-xs leading-relaxed text-[var(--text-secondary)]">
                      {t(screen.descKey)}
                    </p>
                  </div>
                </button>
              </motion.div>
            );
          })}
        </div>
      </div>

      {lightboxPortal}
    </section>
  );
}
