/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Intelligent download platform selector for Ariya.
 * Detects user platform and shows the appropriate download option.
 * Falls back to GitHub Releases when platform-specific assets are unavailable.
 */

import { motion } from "motion/react";
import { useCallback, useEffect, useState } from "react";
import {
  Download,
  Globe,
  Github,
  Smartphone,
  Laptop,
  Apple,
  Monitor,
  Terminal,
  Shell,
  HelpCircle,
} from "lucide-react";
import { DotButton } from "../components/ui/DotButton";
import { DotSurface } from "../components/ui/DotSurface";
import { ScrollReveal } from "../components/ui/ScrollReveal";
import { t } from "../locales/i18n";
import {
  detectUserPlatform,
  type AriyaPlatform,
  getPlatformLabel,
  getPlatformDownloadLabel,
  getPlayStoreUrl,
  getRepoUrl,
  getReleasesUrl,
} from "../utils/platformDetection";
import {
  filterAssetsByPlatform,
  type GitHubReleaseAsset,
  getPlatformAssetLabel,
} from "../utils/githubRelease";
import { useGitHubRelease } from "../utils/useGitHubRelease";

interface DownloadPlatform {
  id: AriyaPlatform | "other";
  label: string;
  icon: React.ReactNode;
}

const PLATFORM_OPTIONS: DownloadPlatform[] = [
  {
    id: "android",
    label: "Android",
    icon: <Smartphone className="h-5 w-5" />,
  },
  {
    id: "windows",
    label: "Windows",
    icon: <Monitor className="h-5 w-5" />,
  },
  {
    id: "macos",
    label: "macOS",
    icon: <Apple className="h-5 w-5" />,
  },
  {
    id: "linux",
    label: "Linux",
    icon: <Terminal className="h-5 w-5" />,
  },
  {
    id: "ios",
    label: "iOS",
    icon: <Smartphone className="h-5 w-5" />,
  },
  {
    id: "other",
    label: "Other Platforms",
    icon: <Globe className="h-5 w-5" />,
  },
];

export function DownloadPlatformSelector() {
  const { release, loading, error, refetch } = useGitHubRelease();
  const [detected, setDetected] = useState<AriyaPlatform | null>(null);
  const [selected, setSelected] = useState<AriyaPlatform | "other" | null>(null);
  const [selectedAsset, setSelectedAsset] = useState<GitHubReleaseAsset | null>(
    null
  );

  useEffect(() => {
    const info = detectUserPlatform();
    setDetected(info.platform);
    if (!selected) {
      setSelected(info.platform);
    }
  }, []);

  useEffect(() => {
    if (!release || !selected) return;
    if (selected === "android") {
      setSelectedAsset(null);
      return;
    }
    const platformKey = selected as string;
    const asset = filterAssetsByPlatform(release.assets, platformKey)[0];
    setSelectedAsset(asset ?? null);
  }, [release, selected]);

  const handlePlatformSelect = (id: AriyaPlatform | "other") => {
    setSelected(id);
    if (id === "android" || id === "other") {
      setSelectedAsset(null);
      return;
    }
    if (release) {
      const platformKey = id as string;
      const asset = filterAssetsByPlatform(release.assets, platformKey)[0];
      setSelectedAsset(asset ?? null);
    }
  };

  const getDownloadUrl = (): string => {
    if (selected === "android" || selected === "other") {
      return selected === "other" ? getRepoUrl() : getPlayStoreUrl();
    }
    if (selectedAsset) {
      return selectedAsset.browser_download_url;
    }
    return getReleasesUrl();
  };

  const getDownloadLabel = (): string => {
    if (selected === "android") {
      return t("cta_download_apk");
    }
    if (selected === "other") {
      return "View on GitHub";
    }
    if (selectedAsset) {
      return `Download ${getPlatformAssetLabel(selectedAsset.name)}`;
    }
    return "View on GitHub";
  };

  const isAndroid = selected === "android";
  const isOther = selected === "other";
  const hasAsset = Boolean(selectedAsset);
  const platformName = selected
    ? selected === "other"
      ? "Other"
      : getPlatformLabel(selected as AriyaPlatform)
    : getPlatformLabel(detected ?? "unknown");

  const detectedLabel =
    detected && detected !== "unknown"
      ? `Detected: ${getPlatformLabel(detected)}`
      : "Platform detection unavailable";

  return (
    <section id="download" className="relative z-10 py-16 sm:py-20">
      <div className="mx-auto max-w-7xl px-5 sm:px-8">
        <ScrollReveal className="mb-12 flex flex-col items-center gap-4 text-center">
          <p className="accent-transition font-mono text-xs font-medium tracking-[0.2em] text-[var(--accent)] uppercase">
            Download Ariya
          </p>
          <h2
            className="font-display text-3xl leading-[1.08] font-bold tracking-tight text-[var(--text-primary)] sm:text-4xl"
            style={{ textWrap: "balance" }}
          >
            Get Ariya on your device
          </h2>
          <p className="max-w-xl font-sans text-base leading-relaxed text-[var(--text-secondary)]">
            Choose your platform below. Android users get the official app
            directly from Google Play. All other platforms download from
            GitHub Releases.
          </p>
        </ScrollReveal>

        <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
          {/* Platform selection grid */}
          <div className="lg:col-span-1">
            <div className="glass-panel rounded-[var(--radius-segment-outer)] border border-[var(--border-hairline)] p-5">
              <div className="mb-5">
                <p className="font-mono text-[11px] font-medium tracking-[0.16em] text-[var(--text-secondary)] uppercase mb-3">
                  Select Platform
                </p>
                <div className="flex flex-col gap-1.5">
                  {PLATFORM_OPTIONS.map((opt) => {
                    const isActive = selected === opt.id;
                    return (
                      <button
                        key={opt.id}
                        type="button"
                        onClick={() => handlePlatformSelect(opt.id)}
                        className={`accent-transition active:scale-[0.96] flex w-full cursor-pointer items-center justify-between gap-3 border px-3.5 py-2.5 rounded-[var(--radius-md)] text-left transition-colors ${
                          isActive
                            ? "border-[var(--accent-border)] bg-[var(--accent-soft)] text-[var(--text-primary)]"
                            : "border-[var(--border-hairline)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:border-[var(--border-strong)] hover:text-[var(--text-primary)]"
                        }`}
                      >
                        <div className="flex items-center gap-3">
                          {opt.icon}
                          <span className="font-sans text-sm font-medium">
                            {opt.label}
                          </span>
                        </div>
                        {isActive && (
                          <motion.span
                            layoutId="platform-active-dot"
                            transition={{
                              type: "spring",
                              stiffness: 420,
                              damping: 32,
                              mass: 0.8,
                            }}
                            className="h-2.5 w-2.5 shrink-0 rounded-full bg-[var(--accent)] shadow-[0_0_10px_-2px_var(--accent-glow)]"
                          />
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="pt-4 border-t border-[var(--border-hairline)]">
                <p className="font-mono text-[11px] tracking-wider text-[var(--text-muted)]">
                  {detectedLabel}
                </p>
                {loading ? (
                  <>
                    <div
                      aria-hidden="true"
                      className="mt-3 space-y-2"
                    >
                      <div className="skeleton h-3 w-3/4" />
                      <div className="skeleton h-3 w-1/2" />
                    </div>
                    <p className="sr-only">Checking available releases…</p>
                  </>
                ) : error ? (
                  <p className="mt-2 font-mono text-[11px] text-[var(--text-secondary)]">
                    Release info unavailable — using fallback link.
                  </p>
                ) : null}
              </div>
            </div>
          </div>

          {/* Download card */}
          <div className="lg:col-span-1">
            <ScrollReveal delayMs={100}>
              <DotSurface elevated className="p-7 sm:p-10">
                <div className="space-y-5">
                  <div>
                    <p className="font-mono text-[11px] font-medium tracking-[0.16em] text-[var(--text-secondary)] uppercase mb-2">
                      {isAndroid ? "Google Play" : platformName}
                    </p>
                    <h3 className="font-display text-2xl font-bold tracking-tight text-[var(--text-primary)]">
                      {isOther
                        ? "View on GitHub"
                        : selected === "android"
                          ? t("cta_download_apk")
                          : getPlatformDownloadLabel(
                              selected as AriyaPlatform
                            )}
                    </h3>
                  </div>

                  <div className="pt-2">
                    <a
                      href={getDownloadUrl()}
                      target="_blank"
                      rel="noopener noreferrer"
                      className={`accent-transition active:scale-[0.96] flex w-full items-center justify-center gap-3 border px-5 py-4 rounded-[var(--radius-lg)] font-sans text-sm font-bold tracking-tight transition-colors ${
                        isAndroid
                          ? "border-[var(--accent-border)] bg-[var(--accent)] font-semibold text-[var(--text-on-accent)] shadow-[0_0_24px_-6px_var(--accent-glow)] hover:brightness-110"
                          : "border-[var(--border-strong)] bg-[var(--bg-surface-elevated)] text-[var(--text-primary)] hover:border-[var(--accent-border)] hover:bg-[var(--bg-surface-hover)]"
                      }`}
                    >
{isAndroid ? (
                          <Smartphone className="h-5 w-5" />
                        ) : (
                        <Download className="h-5 w-5" />
                      )}
                      <span>{getDownloadLabel()}</span>
                    </a>
                  </div>

                  {!isAndroid && hasAsset && selectedAsset && (
                    <div className="flex items-center gap-2 rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-2 text-center">
                      <Shell className="h-4 w-4 text-[var(--text-muted)]" />
                      <span className="font-mono text-xs text-[var(--text-secondary)]">
                        {selectedAsset.name}
                      </span>
                      <span className="font-mono text-xs text-[var(--text-muted)]">
                        · {getPlatformAssetLabel(selectedAsset.name)}
                      </span>
                    </div>
                  )}

                  {!isAndroid && !hasAsset && !loading && !error && (
                    <div className="rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-surface)]/50 px-3 py-2 text-center">
                      <span className="font-mono text-xs text-[var(--text-muted)]">
                        No {platformName} release available
                      </span>
                    </div>
                  )}

                  <div className="flex flex-col gap-2 pt-4 border-t border-[var(--border-hairline)]">
                    <a
                      href={getReleasesUrl()}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="accent-transition active:scale-[0.96] flex items-center justify-center gap-2 border border-[var(--border-hairline)] bg-transparent px-4 py-2 rounded-[var(--radius-md)] font-mono text-xs text-[var(--text-secondary)] transition-colors hover:text-[var(--text-primary)] hover:border-[var(--accent-border)]"
                    >
                      <Github className="h-4 w-4" aria-hidden="true" />
                      View all releases on GitHub
                    </a>
                    <a
                      href={getRepoUrl()}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="accent-transition active:scale-[0.96] flex items-center justify-center gap-2 border border-[var(--border-hairline)] bg-transparent px-4 py-2 rounded-[var(--radius-md)] font-mono text-xs text-[var(--text-secondary)] transition-colors hover:text-[var(--text-primary)] hover:border-[var(--accent-border)]"
                    >
                      <Globe className="h-4 w-4" aria-hidden="true" />
                      Repository
                    </a>
                  </div>

                  <p className="font-mono text-[10px] tracking-wider text-[var(--text-muted)] text-center">
                    Android: Google Play · Others: GitHub Releases
                  </p>
                </div>
              </DotSurface>
            </ScrollReveal>
          </div>
        </div>
      </div>
    </section>
  );
}
