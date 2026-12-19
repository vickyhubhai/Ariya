# ARIYA v2.0.0 RELEASE ASSETS REPORT

**Date:** 2026-12-19  
**Release:** `https://github.com/vickyhubhai/Ariya/releases/tag/v2.0.0`  
**Release ID:** 489103032  
**Current Assets:** 0 (empty release)

---

## Required Release Assets (v2.0.0)

| # | Artifact | Platform | Architecture | Format | Status |
|---|----------|----------|-------------|--------|--------|
| 1 | Ariya-v2.0.0-Android-GMS-arm64-v8a-release.apk | Android | arm64-v8a | APK | Not built (CI) |
| 2 | Ariya-v2.0.0-Android-GMS-armeabi-v7a-release.apk | Android | armeabi-v7a | APK | Not built (CI) |
| 3 | Ariya-v2.0.0-Android-GMS-x86_64-release.apk | Android | x86_64 | APK | Not built (CI) |
| 4 | Ariya-v2.0.0-Android-GMS-universal-release.apk | Android | universal | APK | Not built (CI) |
| 5 | Ariya-v2.0.0-Android-GMS-TV-universal-release.apk | Android TV | universal | APK | Not built (CI) |
| 6 | Ariya-v2.0.0-Android-FOSS-arm64-v8a-release.apk | Android | arm64-v8a | APK | Not built (CI) |
| 7 | Ariya-v2.0.0-Android-FOSS-armeabi-v7a-release.apk | Android | armeabi-v7a | APK | Not built (CI) |
| 8 | Ariya-v2.0.0-Android-FOSS-x86_64-release.apk | Android | x86_64 | APK | Not built (CI) |
| 9 | Ariya-v2.0.0-Android-FOSS-universal-release.apk | Android | universal | APK | Not built (CI) |
| 10 | Ariya-v2.0.0-Android-FOSS-TV-universal-release.apk | Android TV | universal | APK | Not built (CI) |
| 11 | Ariya-v2.0.0-Windows-x64-Setup.exe | Windows | x64 | EXE | Build in progress |
| 12 | Ariya-v2.0.0-Windows-x64-Portable.zip | Windows | x64 | ZIP | Build in progress |
| 13 | Ariya-v2.0.0-Windows-x64.msi | Windows | x64 | MSI | Build in progress |
| 14 | Ariya-v2.0.0-Linux-x64.deb | Linux | x64 | DEB | Not built (CI) |
| 15 | Ariya-v2.0.0-Linux-x64.rpm | Linux | x64 | RPM | Not built (CI) |
| 16 | Ariya-v2.0.0-Linux-x64.AppImage | Linux | x64 | AppImage | Not built (CI) |
| 17 | Ariya-v2.0.0-Linux-x64.tar.gz | Linux | x64 | TAR.GZ | Not built (CI) |
| 18 | Ariya-v2.0.0-macOS-x64.dmg | macOS | x64 | DMG | Not built (CI) |
| 19 | SHA256SUMS.txt | All | All | Checksum | Not generated |

---

## Assets NOT to be Published (Blocked)

| Artifact | Reason |
|----------|--------|
| Windows ARM64 .exe | No ARM64 Windows cross-compilation toolchain; no Compose Desktop/JavaFX Windows ARM64 classifiers |
| macOS ARM64 .dmg | No GitHub-hosted `macos-arm64` runner label; no Apple Silicon runner available |
| iOS .ipa | No Apple certificates or provisioning profiles; unsigned IPA only on macos-15 runner |

---

## Upload Method

**Local upload:** NOT possible - `gh` CLI not installed on this machine.

**CI upload:** Trigger `.github/workflows/release.yml` via `workflow_dispatch` with `tag: v2.0.0` on GitHub Actions.

**Workflow behavior:**
1. Checks if release `v2.0.0` exists (it does)
2. Builds all Android release APKs (requires `ARIYA_KEYSTORE_BASE64` secret)
3. Builds Wear OS release
4. Builds desktop packages on Ubuntu/Windows/macOS runners
5. Generates combined SHA256SUMS.txt
6. Uploads all assets to existing v2.0.0 release using `gh release upload --clobber`
7. Skips assets that already exist with the same name
8. Verifies checksums after upload

---

## Release Notes Update

The existing v2.0.0 release notes should be updated to include:
- Platform availability table (built vs blocked)
- Download links for each artifact
- SHA256 verification instructions
- Known limitations (Windows ARM64, macOS ARM64, iOS)
