/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { useRef } from "react";
import { Download } from "lucide-react";
import { DotButton } from "../components/ui/DotButton";
import { AriyaLogoMark } from "../components/ui/AriyaLogoMark";
import { t, type LocaleKey } from "../locales/i18n";
import { useLiquidGlass } from "../utils/useLiquidGlass";

export const RELEASES_URL = "https://github.com/vickyhubhai/Ariya/releases/latest";
export const REPO_URL = "https://github.com/vickyhubhai/Ariya";
export const PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.ariya.music";
export const WEBSITE_URL = "https://ariyamusic.us.ci/";
export const PRIVACY_URL = "https://ariyamusic.us.ci/privacy";
export const TERMS_URL = "https://ariyamusic.us.ci/privacy";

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

  return (
    <header
      ref={headerRef}
      className={`sticky top-0 z-30 border-b border-[var(--border-hairline)] bg-[var(--bg-chrome)] ${
        liquidGlassActive ? "ariya-liquid-glass-active" : "yds-chrome-blur"
      }`}
    >
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-6 px-5 sm:px-8">
        <a
          href="#top"
          onClick={(e) => {
            e.preventDefault();
            onNavClick();
            smoothScrollToHash("#top");
          }}
          className="group active:scale-[0.96] flex shrink-0 items-center gap-2.5 text-[var(--text-primary)] transition-transform focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-[var(--accent)]"
        >
          <AriyaLogoMark className="h-7 w-7" />
          <span className="font-display text-lg font-bold tracking-tight whitespace-nowrap">
            {t("brand_name")}
          </span>
        </a>

        <nav aria-label="Primary" className="hidden items-center gap-7 md:flex">
          {NAV_ITEMS.map((item) => (
            <a
              key={item.href}
              href={item.href}
              onClick={(e) => {
                e.preventDefault();
                onNavClick();
                smoothScrollToHash(item.href);
              }}
              className={`active:scale-[0.96] text-sm font-medium whitespace-nowrap text-[var(--text-secondary)] transition-all hover:text-[var(--text-primary)] ${
                item.desktopOnly ? "hidden lg:inline-block" : ""
              }`}
            >
              {t(item.labelKey)}
            </a>
          ))}
        </nav>

        <div className="flex shrink-0 items-center">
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
    </header>
  );
}
