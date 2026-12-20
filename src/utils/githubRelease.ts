/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * GitHub Releases API integration for Ariya download system.
 * Fetches release metadata with caching, rate-limit handling, and error recovery.
 */

import {
  getLatestReleaseApiUrl,
  getReleasesApiUrl,
} from "./platformDetection";
export interface GitHubReleaseAsset {
  name: string;
  size: number;
  download_count: number;
  browser_download_url: string;
  content_type: string;
  state: string;
}

export interface GitHubRelease {
  tag_name: string;
  name: string | null;
  body: string | null;
  published_at: string | null;
  html_url: string;
  assets: GitHubReleaseAsset[];
  prerelease: boolean;
  draft: boolean;
}

export interface ReleaseInfo {
  version: string;
  name: string | null;
  notes: string | null;
  publishedAt: string | null;
  isPrerelease: boolean;
  assets: GitHubReleaseAsset[];
  htmlUrl: string;
  isStable: boolean;
}

const CACHE_KEY = "ariya_github_release_v1";
const CACHE_TTL_MS = 30 * 60 * 1000; // 30 minutes

interface ReleaseCache {
  data: ReleaseInfo;
  ts: number;
}

export type ReleasePlatformId =
  | "windows"
  | "macos"
  | "linux"
  | "android"
  | "wearos"
  | "ios"
  | "other";

/** Checksum sidecar files (SHA256SUMS-*.txt, *.ipa.sha256) are not downloads. */
export function isChecksumAsset(assetName: string): boolean {
  const name = assetName.toLowerCase();
  return (
    name.startsWith("sha256sums") || name.endsWith(".sha256") || name.endsWith(".txt")
  );
}

/**
 * Classify a release asset by the platform/arch token in its file name.
 * Platform tokens are checked before generic extensions, and Wear OS before
 * Android (Wear assets are .apk/.aab too), so e.g. a macOS "darwin" build is
 * never mistaken for Windows via a bare "win" substring.
 */
export function classifyReleaseAsset(assetName: string): ReleasePlatformId {
  const name = assetName.toLowerCase();
  if (name.includes("wear")) return "wearos";
  if (name.includes("ios") || name.endsWith(".ipa")) return "ios";
  if (name.includes("windows") || name.includes("win32") || name.includes("win64")) {
    return "windows";
  }
  if (
    name.includes("macos") ||
    name.includes("mac-os") ||
    name.includes("osx") ||
    name.includes("darwin")
  ) {
    return "macos";
  }
  if (name.includes("linux")) return "linux";
  if (
    name.includes("android") ||
    name.includes("mobile") ||
    name.includes("-tv-") ||
    name.endsWith(".apk") ||
    name.endsWith(".aab")
  ) {
    return "android";
  }
  if (name.endsWith(".dmg") || name.endsWith(".pkg")) return "macos";
  if (
    name.endsWith(".appimage") ||
    name.endsWith(".deb") ||
    name.endsWith(".rpm") ||
    name.endsWith(".tar.gz") ||
    name.endsWith(".tar.xz")
  ) {
    return "linux";
  }
  if (name.endsWith(".exe") || name.endsWith(".msi") || name.endsWith(".msix")) {
    return "windows";
  }
  return "other";
}

export function isDownloadableAsset(asset: GitHubReleaseAsset): boolean {
  return !isChecksumAsset(asset.name);
}

const DOWNLOAD_PLATFORM_ORDER: ReleasePlatformId[] = [
  "windows",
  "macos",
  "linux",
  "android",
  "wearos",
  "ios",
  "other",
];

/** Every downloadable asset, grouped in a stable platform order. */
export function groupAssetsByPlatform(
  assets: GitHubReleaseAsset[]
): { platform: ReleasePlatformId; assets: GitHubReleaseAsset[] }[] {
  return DOWNLOAD_PLATFORM_ORDER.map((platform) => ({
    platform,
    assets: filterAssetsByPlatform(assets, platform),
  })).filter((group) => group.assets.length > 0);
}

function getCache(): ReleaseInfo | null {
  if (typeof localStorage === "undefined") return null;
  try {
    const raw = localStorage.getItem(CACHE_KEY);
    if (!raw) return null;
    const parsed: ReleaseCache = JSON.parse(raw);
    if (Date.now() - parsed.ts < CACHE_TTL_MS) {
      return parsed.data;
    }
  } catch {}
  return null;
}

function setCache(data: ReleaseInfo): void {
  if (typeof localStorage === "undefined") return;
  try {
    localStorage.setItem(
      CACHE_KEY,
      JSON.stringify({ data, ts: Date.now() })
    );
  } catch {}
}

function normalizePlatformKey(platform: string): string {
  const key = platform.toLowerCase();
  if (key === "wear" || key === "wear-os" || key === "wearos") return "wearos";
  if (key === "mac" || key === "osx") return "macos";
  return key;
}

export function filterAssetsByPlatform(
  assets: GitHubReleaseAsset[],
  platform: string
): GitHubReleaseAsset[] {
  const key = normalizePlatformKey(platform);
  // "other"/"all" = every downloadable asset (the old UI showed none there).
  const matched =
    key === "other" || key === "all"
      ? assets.filter(isDownloadableAsset)
      : assets.filter(
          (a) => !isChecksumAsset(a.name) && classifyReleaseAsset(a.name) === key
        );
  return matched.sort((a, b) => a.name.localeCompare(b.name));
}

/** Preferred primary download for a platform (the rest are still listed). */
export function getAssetForPlatform(
  assets: GitHubReleaseAsset[],
  platform: string
): GitHubReleaseAsset | null {
  const matched = filterAssetsByPlatform(assets, platform);
  if (matched.length === 0) return null;
  const preference = (name: string): number => {
    const n = name.toLowerCase();
    if (n.includes("setup") && n.endsWith(".exe")) return 0;
    if (n.endsWith(".msi")) return 1;
    if (n.endsWith(".dmg")) return 0;
    if (n.endsWith(".apk") && !n.includes("tv")) return 0;
    if (n.endsWith(".appimage")) return 0;
    if (n.endsWith(".deb")) return 1;
    if (n.endsWith(".ipa")) return 0;
    return 2;
  };
  return [...matched].sort(
    (a, b) =>
      preference(a.name) - preference(b.name) ||
      b.download_count - a.download_count ||
      a.name.localeCompare(b.name)
  )[0];
}

async function fetchWithRetry(
  url: string,
  retries: number = 3,
  delayMs: number = 1000
): Promise<Response> {
  let lastError: Error | null = null;
  for (let i = 0; i < retries; i++) {
    try {
      const res = await fetch(url, {
        headers: {
          Accept: "application/vnd.github+json",
          "User-Agent": "Ariya-Web-Download",
        },
      });
      if (res.status === 403) {
        const remaining = res.headers.get("x-ratelimit-remaining");
        const reset = res.headers.get("x-ratelimit-reset");
        if (remaining === "0" && reset) {
          const waitSec = Math.max(0, parseInt(reset, 10) - Date.now() / 1000);
          await new Promise((r) =>
            setTimeout(r, Math.min(waitSec * 1000 + 1000, 30000))
          );
          continue;
        }
      }
      return res;
    } catch (err) {
      lastError = err instanceof Error ? err : new Error(String(err));
      await new Promise((r) => setTimeout(r, delayMs * (i + 1)));
    }
  }
  throw lastError || new Error("Failed to fetch GitHub release");
}

export async function fetchLatestRelease(
  forceRefresh: boolean = false
): Promise<ReleaseInfo | null> {
  if (!forceRefresh) {
    const cached = getCache();
    if (cached) return cached;
  }

  try {
    const res = await fetchWithRetry(getLatestReleaseApiUrl());
    if (!res.ok) {
      if (res.status === 404) return null;
      throw new Error(`GitHub API responded ${res.status}`);
    }
    const data = (await res.json()) as GitHubRelease;

    const releaseInfo: ReleaseInfo = {
      version: data.tag_name,
      name: data.name,
      notes: data.body,
      publishedAt: data.published_at,
      isPrerelease: data.prerelease || data.draft,
      assets: data.assets || [],
      htmlUrl: data.html_url,
      isStable: !data.prerelease && !data.draft,
    };

    setCache(releaseInfo);
    return releaseInfo;
  } catch (err) {
    console.warn("[Ariya] Failed to fetch GitHub release:", err);
    return null;
  }
}

export async function fetchAllReleases(
  forceRefresh: boolean = false
): Promise<GitHubRelease[]> {
  try {
    const res = await fetchWithRetry(getReleasesApiUrl());
    if (!res.ok) return [];
    return (await res.json()) as GitHubRelease[];
  } catch (err) {
    console.warn("[Ariya] Failed to fetch GitHub releases:", err);
    return [];
  }
}

export function formatFileSize(bytes: number): string {
  if (bytes === 0) return "0 B";
  const k = 1024;
  const sizes = ["B", "KB", "MB", "GB"];
  const i = Math.floor(Math.log(bytes) / Math.log(k));
  return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + " " + sizes[i];
}

export function getAssetArchLabel(assetName: string): string {
  const name = assetName.toLowerCase();
  if (name.includes("arm64")) return "arm64";
  if (name.includes("x86_64") || name.includes("x86-64")) return "x86_64";
  if (name.includes("x64")) return "x64";
  if (name.includes("armeabi")) return "armeabi";
  if (name.includes("universal")) return "Universal";
  return "";
}

export function getPlatformAssetLabel(assetName: string): string {
  const name = assetName.toLowerCase();
  const arch = getAssetArchLabel(name);
  const withArch = (label: string) => (arch ? `${label} · ${arch}` : label);

  if (name.includes("wear")) {
    if (name.endsWith(".apk")) return withArch("Wear OS APK");
    if (name.endsWith(".aab")) return withArch("Wear OS AAB");
    return "Wear OS";
  }
  if (name.includes("-tv-") || name.includes("tv-")) {
    return withArch(name.endsWith(".apk") ? "Android TV APK" : "Android TV");
  }
  if (name.includes("ios") || name.endsWith(".ipa")) {
    return name.includes("unsigned") ? "iOS IPA · unsigned" : "iOS IPA";
  }
  if (name.includes("appimage")) return withArch("Linux AppImage");
  if (name.endsWith(".deb")) return withArch("Linux DEB");
  if (name.endsWith(".rpm")) return withArch("Linux RPM");
  if (name.endsWith(".tar.gz") || name.endsWith(".tar.xz")) {
    return withArch("Linux Tar Archive");
  }
  if (name.endsWith(".dmg")) return withArch("macOS DMG");
  if (name.endsWith(".pkg")) return withArch("macOS Installer");
  if (name.includes("setup") && name.endsWith(".exe")) {
    return withArch("Windows Setup");
  }
  if (name.endsWith(".exe")) return withArch("Windows Installer");
  if (name.endsWith(".msi")) return withArch("Windows MSI");
  if (name.endsWith(".msix")) return withArch("Windows MSIX");
  if (name.endsWith(".zip") && name.includes("portable")) {
    return withArch("Windows Portable ZIP");
  }
  if (name.endsWith(".apk")) return withArch("Android APK");
  if (name.endsWith(".aab")) return withArch("Android AAB");
  if (name.endsWith(".zip")) return withArch("ZIP Archive");
  return withArch("Download");
}
