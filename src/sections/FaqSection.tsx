/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { ChevronDown } from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { t, type LocaleKey } from "../locales/i18n";
import { staggerItem } from "../motion/motionSystem";

const ARIYA_CHIBI_IDEA_SRC = "assets/mascot/chibi-idea.webp";

interface FaqItem {
  id: string;
  questionKey: LocaleKey;
  answerKey: LocaleKey;
}

const FAQ_ITEMS: readonly FaqItem[] = [
  { id: "login-safety", questionKey: "faq_q1", answerKey: "faq_a1" },
  { id: "apk-variants", questionKey: "faq_q2", answerKey: "faq_a2" },
  { id: "spotify-lossless", questionKey: "faq_q3", answerKey: "faq_a3" },
  { id: "visuals-perf", questionKey: "faq_q4", answerKey: "faq_a4" },
  { id: "canary-weblate", questionKey: "faq_q5", answerKey: "faq_a5" },
  { id: "platform-bugs", questionKey: "faq_q6", answerKey: "faq_a6" },
];

interface FaqSectionProps {
  onToggleItem: () => void;
}

function getVerticalSegClass(idx: number, total: number): string {
  if (total <= 1) return "yds-seg-outer";
  if (idx === 0) return "yds-seg-top";
  if (idx === total - 1) return "yds-seg-bottom";
  return "yds-seg-mid";
}

/**
 * Compact YDS 2.2 segmented accordion FAQ (22px outer / 5px inner / 1.5px gap,
 * zero divider lines, smooth grid-row collapse, bidirectional ScrollReveal).
 */
export function FaqSection({ onToggleItem }: FaqSectionProps) {
  const [openId, setOpenId] = useState<string | null>(FAQ_ITEMS[0].id);

  return (
    <section id="faq" className="relative z-10 py-16 sm:py-20">
      <div className="mx-auto max-w-7xl px-5 sm:px-8">
        <div className="grid grid-cols-1 items-start gap-10 lg:grid-cols-12 lg:gap-12">
          {/* Header + Lightbulb Chibi Sticker */}
          <ScrollReveal className="flex flex-col items-center gap-6 text-center lg:col-span-4 lg:items-start lg:text-left">
            <img
              src={ARIYA_CHIBI_IDEA_SRC}
              alt={t("ariya_chibi_idea_alt")}
              width={374}
              height={400}
              loading="lazy"
              decoding="async"
              className="ariya-orb-float mx-auto h-36 w-auto select-none object-contain drop-shadow-[0_14px_26px_rgba(0,0,0,0.65)] lg:mx-0 lg:h-40"
            />

            <div className="space-y-3">
              <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
                {t("faq_kicker")}
              </p>
              <h2
                className="font-display text-3xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-4xl"
                style={{ textWrap: "balance" }}
              >
                {t("faq_title")}
              </h2>
              <p className="max-w-md font-sans text-base leading-relaxed text-[var(--text-secondary)]">
                {t("faq_subtitle")}
              </p>
            </div>
          </ScrollReveal>

          {/* YDS 2.2 Segmented Accordion */}
          <ScrollReveal delayMs={90} className="yds-segment-stack lg:col-span-8">
            {FAQ_ITEMS.map((item, idx) => {
              const isOpen = openId === item.id;
              const segClass = getVerticalSegClass(idx, FAQ_ITEMS.length);

              return (
                <motion.div
                  key={item.id}
                  variants={staggerItem}
                  initial="hidden"
                  animate="visible"
                  className={`accent-transition overflow-hidden border ${segClass} ${
                    isOpen
                      ? "glass-frosted border-[var(--accent-border)] shadow-[var(--elev-1)]"
                      : "glass-clear hover:border-[var(--border-strong)]"
                  }`}
                >
                  <button
                    id={`faq-btn-${item.id}`}
                    type="button"
                    aria-expanded={isOpen}
                    aria-controls={`faq-panel-${item.id}`}
                    onClick={() => {
                      onToggleItem();
                      setOpenId((prev) => (prev === item.id ? null : item.id));
                    }}
                    className="active:scale-[0.96] flex w-full cursor-pointer items-center justify-between gap-4 px-5 py-4 text-left transition-transform sm:px-6 sm:py-5"
                  >
                    <span className="font-sans text-base font-bold tracking-tight text-[var(--text-primary)] sm:text-lg">
                      {t(item.questionKey)}
                    </span>
                    <ChevronDown
                      aria-hidden="true"
                      className={`h-5 w-5 shrink-0 transition-transform duration-200 ${
                        isOpen
                          ? "rotate-180 text-[var(--accent)]"
                          : "text-[var(--text-muted)]"
                      }`}
                    />
                  </button>

                  <div
                    id={`faq-panel-${item.id}`}
                    role="region"
                    aria-labelledby={`faq-btn-${item.id}`}
                    aria-hidden={!isOpen}
                    className={`grid transition-[grid-template-rows,opacity] duration-300 ease-[cubic-bezier(0.22,1,0.36,1)] ${
                      isOpen
                        ? "grid-rows-[1fr] opacity-100"
                        : "grid-rows-[0fr] opacity-0"
                    }`}
                  >
                    <div className="overflow-hidden">
                      <p className="px-5 pt-0 pb-5 font-sans text-sm leading-relaxed text-[var(--text-secondary)] sm:px-6 sm:pb-6 sm:text-base">
                        {t(item.answerKey)}
                      </p>
                    </div>
                  </div>
                </motion.div>
              );
            })}
          </ScrollReveal>
        </div>
      </div>
    </section>
  );
}
