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

const PLATFORM_ASSET_KEYWORDS: Record<string, string[]> = {
  windows: ["windows", "win", ".exe", ".msi", ".zip", ".msix"],
  macos: ["macos", "mac", "darwin", ".dmg", ".pkg"],
  linux: ["linux", ".appimage", ".deb", ".rpm", ".tar.gz", ".tar.xz"],
  android: ["android", ".apk", ".aab"],
};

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

function matchPlatformAsset(
  asset: GitHubReleaseAsset,
  platform: string
): boolean {
  const name = asset.name.toLowerCase();
  const keywords = PLATFORM_ASSET_KEYWORDS[platform] || [];
  return keywords.some((k) => name.includes(k));
}

export function filterAssetsByPlatform(
  assets: GitHubReleaseAsset[],
  platform: string
): GitHubReleaseAsset[] {
  return assets.filter((a) => matchPlatformAsset(a, platform));
}

export function getAssetForPlatform(
  assets: GitHubReleaseAsset[],
  platform: string
): GitHubReleaseAsset | null {
  const matched = filterAssetsByPlatform(assets, platform);
  if (matched.length === 0) return null;
  // Prefer non-draft, then sort by download count descending
  return matched.sort((a, b) => b.download_count - a.download_count)[0];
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

export function getPlatformAssetLabel(assetName: string): string {
  const name = assetName.toLowerCase();
  if (name.includes("appimage")) return "AppImage";
  if (name.includes(".deb")) return "DEB";
  if (name.includes(".rpm")) return "RPM";
  if (name.includes(".dmg")) return "macOS Disk Image";
  if (name.includes(".pkg")) return "macOS Installer";
  if (name.includes(".exe")) return "Windows Installer";
  if (name.includes(".msi")) return "Windows MSI";
  if (name.includes(".msix")) return "Windows MSIX";
  if (name.includes(".zip")) return "ZIP Archive";
  if (name.includes(".apk")) return "Android APK";
  if (name.includes(".tar.gz") || name.includes(".tar.xz")) return "Tar Archive";
  if (name.includes("portable")) return "Portable";
  if (name.includes("arm64")) return "ARM64";
  if (name.includes("x64")) return "x64";
  return "Download";
}
