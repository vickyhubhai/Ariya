/*
 * Ariya (2026) | Original work by MuwMix / GPL-3.0 License
 *
 * Platform detection utilities for Ariya download system.
 * Detects Android, iOS, Windows, macOS, Linux, and form factor.
 */

export type AriyaPlatform =
  | "android"
  | "wearos"
  | "ios"
  | "windows"
  | "macos"
  | "linux"
  | "unknown";

export type AriyaFormFactor = "mobile" | "tablet" | "desktop" | "unknown";

export interface PlatformInfo {
  platform: AriyaPlatform;
  formFactor: AriyaFormFactor;
  isMobile: boolean;
  isTablet: boolean;
  isDesktop: boolean;
  userAgent: string;
}

const WEAROS_REGEX = /Wear OS|WearOS/i;
const ANDROID_REGEX = /Android/;
const IOS_REGEX = /iPhone|iPad|iPod/;
const WINDOWS_REGEX = /Windows/;
const MACOS_REGEX = /Macintosh|Mac Intel|Mac PPC/;
const LINUX_REGEX = /Linux/;
const TABLET_REGEX = /iPad|Tablet|Nexus [0-9]|Kindle|Silk/;
const MOBILE_REGEX = /Mobile|Android|iPhone|iPod|BlackBerry|IEMobile|Opera Mini/;

function detectPlatform(userAgent: string): AriyaPlatform {
  // Wear OS user agents also contain "Android", so check Wear first.
  if (WEAROS_REGEX.test(userAgent)) return "wearos";
  if (ANDROID_REGEX.test(userAgent) && !WINDOWS_REGEX.test(userAgent)) {
    return "android";
  }
  if (IOS_REGEX.test(userAgent)) return "ios";
  if (WINDOWS_REGEX.test(userAgent)) return "windows";
  if (MACOS_REGEX.test(userAgent)) return "macos";
  if (LINUX_REGEX.test(userAgent) && !ANDROID_REGEX.test(userAgent)) {
    return "linux";
  }
  return "unknown";
}

function detectFormFactor(
  userAgent: string,
  platform: AriyaPlatform
): AriyaFormFactor {
  if (TABLET_REGEX.test(userAgent)) return "tablet";
  if (MOBILE_REGEX.test(userAgent)) return "mobile";
  if (
    platform === "windows" ||
    platform === "macos" ||
    platform === "linux"
  ) {
    return "desktop";
  }
  return "unknown";
}

export function detectUserPlatform(): PlatformInfo {
  if (typeof navigator === "undefined") {
    return {
      platform: "unknown",
      formFactor: "unknown",
      isMobile: false,
      isTablet: false,
      isDesktop: false,
      userAgent: "",
    };
  }

  const ua = navigator.userAgent;
  const platform = detectPlatform(ua);
  const formFactor = detectFormFactor(ua, platform);

  return {
    platform,
    formFactor,
    isMobile: formFactor === "mobile",
    isTablet: formFactor === "tablet",
    isDesktop: formFactor === "desktop",
    userAgent: ua,
  };
}

export function getPlatformLabel(platform: AriyaPlatform): string {
  switch (platform) {
    case "android":
      return "Android";
    case "wearos":
      return "Wear OS";
    case "ios":
      return "iOS";
    case "windows":
      return "Windows";
    case "macos":
      return "macOS";
    case "linux":
      return "Linux";
    default:
      return "Other";
  }
}

export function getPlatformDownloadLabel(platform: AriyaPlatform): string {
  switch (platform) {
    case "android":
      return "Get Ariya on Google Play";
    case "wearos":
      return "Download for Wear OS";
    case "ios":
      return "Get Ariya on iOS";
    case "windows":
      return "Download for Windows";
    case "macos":
      return "Download for macOS";
    case "linux":
      return "Download for Linux";
    default:
      return "View on GitHub";
  }
}

export function getPlayStoreUrl(): string {
  return "https://play.google.com/store/apps/details?id=com.ariya.music";
}

export function getRepoUrl(): string {
  return "https://github.com/vickyhubhai/Ariya";
}

export function getReleasesUrl(): string {
  return "https://github.com/vickyhubhai/Ariya/releases";
}

export function getLatestReleaseApiUrl(): string {
  return "https://api.github.com/repos/vickyhubhai/Ariya/releases/latest";
}

export function getReleasesApiUrl(): string {
  return "https://api.github.com/repos/vickyhubhai/Ariya/releases?per_page=100";
}
