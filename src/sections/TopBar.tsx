/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useEffect, useRef, useState } from "react";
import { Download, Globe } from "lucide-react";
import { motion, useScroll } from "motion/react";
import { DotButton } from "../components/ui/DotButton";
import { AriyaLogoMark } from "../components/ui/AriyaLogoMark";
import { t, type LocaleKey } from "../locales/i18n";
import { ARIYA_SPRING_SNAPPY } from "../motion/motionSystem";
import { useLiquidGlass } from "../utils/useLiquidGlass";
import { navPillVariants } from "../motion/motionSystem";

export const RELEASES_URL = "https://github.com/vickyhubhai/Ariya/releases/latest";
export const REPO_URL = "https://github.com/vickyhubhai/Ariya";
export const PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.ariya.music";
export const WEB_PLAYER_URL = "https://web.ariyamusic.app/";
export const DISCORD_URL = "https://discord.gg/RxctvdG8zR";
export const INSTAGRAM_URL = "https://www.instagram.com/iamvicky.root/";
export const ABOUT_URL = "/about";
export const PRIVACY_URL = "/privacy";
export const TERMS_URL = "/terms";

interface TopBarProps {
  onNavClick: () => void;
}

const NAV_ITEMS: ReadonlyArray<{
  href: string;
  labelKey: LocaleKey;
  desktopOnly?: boolean;
}> = [
  { href: "#demo", labelKey: "nav_demo", desktopOnly: true },
  { href: "#looks", labelKey: "nav_looks" },
  { href: "#sound", labelKey: "nav_sound" },
  { href: "#showcase", labelKey: "nav_screens" },
  { href: "#faq", labelKey: "nav_faq" },
  { href: "#open-source", labelKey: "nav_open_source" },
];

function smoothScrollToHash(href: string): void {
  if (href === "#top") {
    window.scrollTo({ top: 0, behavior: "smooth" });
    return;
  }
  const id = href.replace(/^#/, "");
  const target = document.getElementById(id);
  if (target) {
    target.scrollIntoView({ behavior: "smooth", block: "start" });
  }
}

export function TopBar({ onNavClick }: TopBarProps) {
  const headerRef = useRef<HTMLElement | null>(null);
  const liquidGlassActive = useLiquidGlass(headerRef);
  const [activeHref, setActiveHref] = useState<string>("");
  const [scrolled, setScrolled] = useState(false);
  const { scrollYProgress } = useScroll();

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 24);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  useEffect(() => {
    if (typeof IntersectionObserver === "undefined") return;
    const elements = NAV_ITEMS.map((item) =>
      document.getElementById(item.href.slice(1))
    ).filter((el): el is HTMLElement => Boolean(el));

    if (elements.length === 0) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort((a, b) => b.intersectionRatio - a.intersectionRatio);
        if (visible[0]?.target.id) {
          setActiveHref(`#${visible[0].target.id}`);
        }
      },
      { rootMargin: "-20% 0px -55% 0px", threshold: [0.1, 0.35] }
    );

    elements.forEach((el) => observer.observe(el));
    return () => observer.disconnect();
  }, []);

  return (
    <header className="sticky top-3 z-30 px-3 sm:px-5">
      <div
        ref={(el) => {
          headerRef.current = el;
        }}
        style={
          scrolled
            ? {
                boxShadow:
                  "var(--glass-specular-top), var(--elev-3)",
              }
            : undefined
        }
        className={`glass-float accent-transition relative mx-auto max-w-7xl rounded-[var(--radius-segment-outer)] border transition-[background-color,border-color,box-shadow] duration-300 ${
          liquidGlassActive ? "ariya-liquid-glass-active" : "yds-chrome-blur"
        }`}
      >
        {/* Specular top-edge light catch on the floating glass pill */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-x-8 top-0 h-px bg-gradient-to-r from-transparent via-white/30 to-transparent"
        />
        <motion.div
          aria-hidden="true"
          suppressHydrationWarning
          style={{ scaleX: scrollYProgress }}
          className="absolute inset-x-6 bottom-0 h-[2px] origin-left rounded-full bg-[var(--accent)] opacity-70"
        />
      <div className="flex h-16 items-center justify-between gap-6 px-4 sm:px-6">
        <a
          href="#top"
          onClick={(e) => {
            e.preventDefault();
            onNavClick();
            setActiveHref("");
            smoothScrollToHash("#top");
          }}
          className="group active:scale-[0.96] flex shrink-0 items-center gap-2.5 text-[var(--text-primary)] transition-transform focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[var(--accent)]"
        >
          <AriyaLogoMark className="h-7 w-7 transition-transform duration-300 group-hover:scale-105" />
          <span className="font-display text-lg font-bold tracking-tight whitespace-nowrap">
            {t("brand_name")}
          </span>
        </a>

        <nav
          aria-label="Primary"
          className="glass-clear hidden items-center gap-1 rounded-[var(--radius-full)] border px-2 py-1 md:flex accent-transition"
        >
          {NAV_ITEMS.map((item) => {
            const isActive = activeHref === item.href;
            return (
              <a
                key={item.href}
                href={item.href}
                onClick={(e) => {
                  e.preventDefault();
                  onNavClick();
                  setActiveHref(item.href);
                  smoothScrollToHash(item.href);
                }}
                className={`relative active:scale-[0.96] rounded-[var(--radius-full)] px-3.5 py-1.5 text-sm font-medium whitespace-nowrap transition-[color,background-color,border-color] duration-300 ${
                  isActive
                    ? "bg-[var(--accent-soft)] text-[var(--text-primary)] border border-[var(--accent-border)] shadow-[0_0_16px_-6px_var(--accent-glow)]"
                    : "text-[var(--text-secondary)] hover:text-[var(--text-primary)] hover:bg-[var(--bg-surface-hover)] hover:border-[var(--border-strong)]"
                } ${item.desktopOnly ? "hidden lg:inline-block" : ""}`}
              >
                {isActive && (
                  <motion.span
                    layoutId="top-nav-active-pill"
                    variants={navPillVariants}
                    initial="hidden"
                    animate="visible"
                    transition={ARIYA_SPRING_SNAPPY}
                    aria-hidden="true"
                    className="absolute inset-0 -z-10 rounded-[var(--radius-full)] border border-[var(--accent-border)] bg-[var(--accent-soft)] shadow-[0_0_20px_-8px_var(--accent-glow)]"
                  />
                )}
                {t(item.labelKey)}
              </a>
            );
          })}
        </nav>

        <div className="flex shrink-0 items-center gap-2">
          <DotButton
            variant="secondary"
            size="sm"
            href={WEB_PLAYER_URL}
            target="_blank"
            rel="noopener noreferrer"
            onClick={onNavClick}
            className="hidden sm:inline-flex whitespace-nowrap"
          >
            <Globe className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t("cta_web_player")}</span>
          </DotButton>
          <DotButton
            variant="primary"
            size="sm"
            href={PLAY_STORE_URL}
            target="_blank"
            rel="noopener noreferrer"
            onClick={onNavClick}
          >
            <Download className="h-3.5 w-3.5" aria-hidden="true" />
            <span>{t("cta_download_apk")}</span>
          </DotButton>
        </div>
      </div>
      </div>
    </header>
  );
}
