/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 */

import { Download, Github, Instagram, Smartphone, Star, Tag } from "lucide-react";
import { motion } from "motion/react";
import { AriyaLogoMark } from "../components/ui/AriyaLogoMark";
import { DiscordIcon } from "../components/ui/DiscordIcon";
import { DotButton } from "../components/ui/DotButton";
import { DotSurface } from "../components/ui/DotSurface";
import { MagneticButton } from "../components/ui/MagneticButton";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { t } from "../locales/i18n";
import { useGithubStats } from "../utils/useGithubStats";
import { staggerItemCard } from "../motion/motionSystem";
import {
  ABOUT_URL,
  DISCORD_URL,
  INSTAGRAM_URL,
  PLAY_STORE_URL,
  PRIVACY_URL,
  RELEASES_URL,
  REPO_URL,
  TERMS_URL,
} from "./TopBar";

const LICENSE_URL = "https://github.com/vickyhubhai/Ariya/blob/main/LICENSE";
const OBTAINIUM_URL =
  "https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/vickyhubhai/Ariya";
const WEBLATE_URL = "https://hosted.weblate.org/engage/ariya/";
const ARIYA_CHIBI_WAVE_SRC = "assets/mascot/chibi-wave.webp";

interface ReleaseFooterSectionProps {
  onActionClick: () => void;
}

export function ReleaseFooterSection({
  onActionClick,
}: ReleaseFooterSectionProps) {
  const {
    stars,
    downloads,
    latestTag,
    latestReleaseName,
    latestPublishedAt,
    latestNotes,
    latestApkSizeLabel,
  } = useGithubStats();

  const formattedReleaseDate = latestPublishedAt
    ? new Date(latestPublishedAt).toLocaleDateString("en-GB", {
        day: "numeric",
        month: "short",
        year: "numeric",
      })
    : null;

  return (
    <div id="open-source" className="relative z-10">
      <section className="py-16 sm:py-20">
        <div className="mx-auto max-w-7xl px-5 sm:px-8">
          <ScrollReveal>
            <DotSurface elevated className="p-7 sm:p-12">
              <div className="grid grid-cols-1 items-center gap-10 lg:grid-cols-12">
                <div className="space-y-4 text-center lg:col-span-6 lg:text-left">
                  <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
                    {t("release_kicker")}
                  </p>
                  <h2
                    className="font-display text-3xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-4xl"
                    style={{ textWrap: "balance" }}
                  >
                    {t("release_title")}
                  </h2>
                  <p className="mx-auto max-w-xl font-sans text-base leading-relaxed text-[var(--text-secondary)] lg:mx-0">
                    {t("release_subtitle")}
                  </p>

                  {/* Live GitHub stats pills */}
                  <div className="flex flex-wrap items-center justify-center gap-2 pt-1 font-mono text-xs lg:justify-start">
                    {latestTag && (
                      <a
                        href={RELEASES_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-1 text-[var(--text-primary)] transition-colors hover:border-[var(--accent)]"
                      >
                        <Tag className="h-3.5 w-3.5 text-[var(--accent)]" />
                        <span>{latestTag}</span>
                      </a>
                    )}
                    {stars !== null && (
                      <a
                        href={`${REPO_URL}/stargazers`}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-1 text-[var(--text-primary)] transition-colors hover:border-[var(--accent)]"
                      >
                        <Star className="h-3.5 w-3.5 text-[var(--accent)]" />
                        <span>{stars.toLocaleString()} Stars</span>
                      </a>
                    )}
                    {downloads !== null && (
                      <a
                        href={RELEASES_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="inline-flex items-center gap-1.5 rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-1 text-[var(--text-primary)] transition-colors hover:border-[var(--accent)]"
                      >
                        <Download className="h-3.5 w-3.5 text-[var(--accent)]" />
                        <span>{downloads.toLocaleString()} Downloads</span>
                      </a>
                    )}
                    {latestApkSizeLabel && (
                      <span className="inline-flex items-center rounded-full border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-1 text-[var(--text-secondary)]">
                        APK {latestApkSizeLabel}
                      </span>
                    )}
                  </div>

                  {latestNotes.length > 0 && (
                    <div className="mx-auto mt-3 max-w-xl rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-canvas)]/65 p-4 text-left lg:mx-0">
                      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
                        <span className="font-mono text-[11px] font-semibold tracking-wider text-[var(--accent-luminous)] uppercase">
                          What&apos;s New
                          {latestReleaseName ? ` · ${latestReleaseName}` : ""}
                        </span>
                        {formattedReleaseDate && (
                          <span className="font-mono text-[10px] text-[var(--text-muted)]">
                            {formattedReleaseDate}
                          </span>
                        )}
                      </div>
                      <ul className="space-y-1 font-sans text-xs leading-relaxed text-[var(--text-secondary)]">
                        {latestNotes.map((note) => (
                          <li key={note} className="flex items-start gap-2">
                            <span className="mt-1.5 h-1 w-1 shrink-0 rounded-full bg-[var(--accent)]" />
                            <span>{note}</span>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}

                  <p className="font-mono text-xs tracking-wide text-[var(--text-muted)]">
                    <a
                      href={REPO_URL}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="transition-colors hover:text-[var(--text-primary)]"
                    >
                      {t("release_meta_repo")}
                    </a>{" "}
                    ·{" "}
                    <a
                      href={WEBLATE_URL}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="transition-colors hover:text-[var(--text-primary)]"
                    >
                      {t("release_meta_i18n")}
                    </a>
                  </p>
                </div>

                {/* Right side on desktop: CTAs + community links + waving chibi */}
                <div className="flex flex-col-reverse items-center gap-8 sm:flex-row sm:justify-center lg:col-span-6 lg:justify-end">
                  <div className="flex flex-col items-center gap-3 sm:items-end">
                    <div className="flex flex-wrap items-center justify-center gap-3 sm:justify-end">
                      <MagneticButton
                        href={PLAY_STORE_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                      >
                        <Download
                          className="h-4 w-4 shrink-0"
                          aria-hidden="true"
                        />
                        <span>{t("cta_download_apk")}</span>
                      </MagneticButton>

                      <DotButton
                        variant="secondary"
                        size="lg"
                        href={REPO_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="whitespace-nowrap"
                      >
                        <Github className="h-4 w-4 shrink-0" aria-hidden="true" />
                        <span>{t("cta_source_code")}</span>
                      </DotButton>
                    </div>

                    <div className="flex flex-wrap items-center justify-center gap-2 sm:justify-end">
                      <DotButton
                        variant="secondary"
                        size="sm"
                        href={DISCORD_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="whitespace-nowrap"
                      >
                        <DiscordIcon className="h-3.5 w-3.5" />
                        <span>Discord</span>
                      </DotButton>

                      <DotButton
                        variant="secondary"
                        size="sm"
                        href={OBTAINIUM_URL}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={onActionClick}
                        className="whitespace-nowrap"
                      >
                        <Smartphone
                          className="h-3.5 w-3.5 shrink-0"
                          aria-hidden="true"
                        />
                        <span>Obtainium</span>
                      </DotButton>
                    </div>
                  </div>

                  <img
                    src={ARIYA_CHIBI_WAVE_SRC}
                    alt={t("ariya_chibi_wave_alt")}
                    width={335}
                    height={400}
                    loading="lazy"
                    decoding="async"
                    className="ariya-orb-float h-32 w-auto shrink-0 select-none object-contain drop-shadow-[0_14px_26px_rgba(0,0,0,0.65)] sm:h-36 lg:h-40"
                  />
                </div>
              </div>
            </DotSurface>
          </ScrollReveal>
        </div>
      </section>

      <footer className="glass-clear yds-footer-safe-pad border-t border-[var(--border-hairline)] pt-8">
        {/* Three independent sections on desktop: brand/credits (left),
            reserved center track for the viewport-centered floating music
            player (36rem, matching its max width), links (right).
            Stacks cleanly on mobile/tablet. */}
        <div className="mx-auto grid max-w-7xl grid-cols-1 items-center justify-items-center gap-5 px-5 sm:px-8 lg:grid-cols-[minmax(0,1fr)_minmax(0,36rem)_minmax(0,1fr)] lg:justify-items-stretch">
          {/* LEFT: brand lockup + credits */}
          <div className="flex flex-col items-center gap-1 text-center lg:items-start lg:text-left">
            <div className="flex items-center gap-2.5">
              <AriyaLogoMark className="h-7 w-7" />
              <span className="font-display text-xl font-bold tracking-tight text-[var(--text-primary)]">
                {t("brand_name")}
              </span>
            </div>
            <span className="font-mono text-base leading-relaxed text-[var(--text-muted)]">
              {t("footer_copyright")}
            </span>
          </div>

          {/* CENTER: reserved column — the fixed FloatingMiniPlayer is
              viewport-centered and visually occupies this track in the
              footer's bottom padding zone, clear of both side sections. */}
          <div aria-hidden="true" className="hidden lg:block" />

          {/* RIGHT: footer navigation links */}
          <div className="flex flex-wrap items-center justify-center gap-x-7 gap-y-3 font-mono text-base text-[var(--text-secondary)] lg:justify-end">
            <a
              href={RELEASES_URL}
              target="_blank"
              rel="noopener noreferrer"
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              {t("footer_links_releases")}
            </a>
            <a
              href={REPO_URL}
              target="_blank"
              rel="noopener noreferrer"
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              {t("footer_links_source")}
            </a>
            <a
              href={DISCORD_URL}
              target="_blank"
              rel="noopener noreferrer"
              onClick={onActionClick}
              className="accent-transition inline-flex items-center gap-1.5 transition-colors hover:text-[var(--text-primary)]"
            >
              <DiscordIcon className="h-[18px] w-[18px]" />
              <span>Discord</span>
            </a>
            <a
              href={INSTAGRAM_URL}
              target="_blank"
              rel="noopener noreferrer"
              onClick={onActionClick}
              className="accent-transition inline-flex items-center gap-1.5 transition-colors hover:text-[var(--text-primary)]"
            >
              <Instagram className="h-[18px] w-[18px] shrink-0" aria-hidden="true" />
              <span>@iamvicky.root</span>
            </a>
            <a
              href={LICENSE_URL}
              target="_blank"
              rel="noopener noreferrer"
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              {t("footer_links_license")}
            </a>
            <a
              href={ABOUT_URL}
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              About
            </a>
            <a
              href={PRIVACY_URL}
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              {t("footer_links_privacy")}
            </a>
            <a
              href={TERMS_URL}
              onClick={onActionClick}
              className="transition-colors hover:text-[var(--text-primary)]"
            >
              {t("footer_links_terms")}
            </a>
          </div>
        </div>
      </footer>
    </div>
  );
}
