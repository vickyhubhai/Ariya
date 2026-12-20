/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Intelligent download platform selector for Ariya.
 * Detects user platform and lists every matching asset from the latest
 * GitHub release (all architectures/formats, e.g. macOS arm64 + x64,
 * Windows Setup/MSI/Portable, Linux x64/arm64). "Other Platforms" lists
 * all release downloads grouped by platform, including Wear OS and iOS.
 */

import { motion } from "motion/react";
import { useEffect, useMemo, useState } from "react";
import {
  Download,
  Globe,
  Github,
  Smartphone,
  Apple,
  Monitor,
  Terminal,
  Watch,
} from "lucide-react";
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
  formatFileSize,
  getAssetForPlatform,
  getPlatformAssetLabel,
  groupAssetsByPlatform,
  type GitHubReleaseAsset,
  type ReleasePlatformId,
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
    id: "wearos",
    label: "Wear OS",
    icon: <Watch className="h-5 w-5" />,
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

const GROUP_LABELS: Record<ReleasePlatformId, string> = {
  windows: "Windows",
  macos: "macOS",
  linux: "Linux",
  android: "Android",
  wearos: "Wear OS",
  ios: "iOS",
  other: "Other",
};

function AssetRow({ asset }: { asset: GitHubReleaseAsset }) {
  return (
    <a
      href={asset.browser_download_url}
      target="_blank"
      rel="noopener noreferrer"
      title={asset.name}
      className="accent-transition active:scale-[0.98] flex items-center gap-3 rounded-[var(--radius-md)] border border-[var(--border-hairline)] bg-[var(--bg-surface)] px-3 py-2 text-left transition-colors hover:border-[var(--accent-border)] hover:bg-[var(--bg-surface-hover)]"
    >
      <Download className="h-4 w-4 shrink-0 text-[var(--text-muted)]" />
      <span className="min-w-0 flex-1">
        <span className="block truncate font-sans text-xs font-medium text-[var(--text-primary)]">
          {getPlatformAssetLabel(asset.name)}
        </span>
        <span className="block truncate font-mono text-[10px] text-[var(--text-muted)]">
          {asset.name}
        </span>
      </span>
      <span className="shrink-0 font-mono text-[10px] text-[var(--text-muted)]">
        {formatFileSize(asset.size)}
      </span>
    </a>
  );
}

export function DownloadPlatformSelector() {
  const { release, loading, error } = useGitHubRelease();
  const [detected, setDetected] = useState<AriyaPlatform | null>(null);
  const [selected, setSelected] = useState<AriyaPlatform | "other" | null>(
    null
  );

  useEffect(() => {
    const info = detectUserPlatform();
    setDetected(info.platform);
    setSelected(info.platform);
  }, []);

  const selectedAssets = useMemo<GitHubReleaseAsset[]>(() => {
    if (!release || !selected || selected === "other") return [];
    return filterAssetsByPlatform(release.assets, selected);
  }, [release, selected]);

  const primaryAsset = useMemo<GitHubReleaseAsset | null>(() => {
    if (!release || !selected || selected === "other" || selected === "android") {
      return null;
    }
    return getAssetForPlatform(release.assets, selected);
  }, [release, selected]);

  const groupedAssets = useMemo(() => {
    if (!release || selected !== "other") return [];
    return groupAssetsByPlatform(release.assets);
  }, [release, selected]);

  const isAndroid = selected === "android";
  const isOther = selected === "other";
  const platformName = selected
    ? selected === "other"
      ? "Other"
      : getPlatformLabel(selected as AriyaPlatform)
    : getPlatformLabel(detected ?? "unknown");

  const getDownloadUrl = (): string => {
    if (isAndroid) return getPlayStoreUrl();
    if (isOther) return getReleasesUrl();
    if (primaryAsset) return primaryAsset.browser_download_url;
    return getReleasesUrl();
  };

  const getDownloadLabel = (): string => {
    if (isAndroid) return t("cta_download_apk");
    if (isOther) return "View all releases on GitHub";
    if (primaryAsset) {
      return `Download ${getPlatformAssetLabel(primaryAsset.name)}`;
    }
    return "View on GitHub";
  };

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
            Choose your platform below. Every version from the latest GitHub
            release is listed here — macOS arm64/x64, Windows Setup/MSI/
            Portable, Linux x64/arm64, Android, Wear OS, iOS and more.
            Android is also available on Google Play.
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
                        onClick={() => setSelected(opt.id)}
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
                        ? "All downloads"
                        : isAndroid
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

                  {!isOther && selectedAssets.length > 0 && (
                    <div className="space-y-2">
                      <p className="font-mono text-[10px] tracking-wider text-[var(--text-muted)] uppercase">
                        {isAndroid
                          ? "Direct downloads from GitHub"
                          : `All ${platformName} downloads`}
                        {release?.version ? ` · ${release.version}` : ""}
                      </p>
                      <div className="max-h-80 space-y-1.5 overflow-y-auto pr-1">
                        {selectedAssets.map((asset) => (
                          <AssetRow key={asset.name} asset={asset} />
                        ))}
                      </div>
                    </div>
                  )}

                  {isOther && groupedAssets.length > 0 && (
                    <div className="max-h-[32rem] space-y-4 overflow-y-auto pr-1">
                      {groupedAssets.map((group) => (
                        <div key={group.platform} className="space-y-1.5">
                          <p className="font-mono text-[10px] tracking-wider text-[var(--text-muted)] uppercase">
                            {GROUP_LABELS[group.platform]}
                            {release?.version ? ` · ${release.version}` : ""}
                          </p>
                          {group.assets.map((asset) => (
                            <AssetRow key={asset.name} asset={asset} />
                          ))}
                        </div>
                      ))}
                    </div>
                  )}

                  {!loading &&
                    !error &&
                    selectedAssets.length === 0 &&
                    groupedAssets.length === 0 && (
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
                    Android: Google Play + direct APKs · Others: GitHub Releases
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
