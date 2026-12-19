# ARIYA v2.0.0 MIGRATION CHANGELOG

**Date:** 2026-12-19  
**Branch:** `migration/neptune-1.2.0`  
**Commits:**
- `f8e13fd9` - feat: complete NepTune 1.2.0 parity migration and release automation
- `82197fb7` - docs: finalize migration report with push/tag status
- `1c376fbb` - feat: complete cross-platform migration and release engineering
- `05298e77` - fix: release workflow for existing v2.0.0 release; wear signing config

---

## Commit: f8e13fd9 - NepTune 1.2.0 Parity Migration

### Changes
- Added GitHub Actions CI workflow (`.github/workflows/ci.yml`)
- Added GitHub Actions release workflow (`.github/workflows/release.yml`)
- Staged Linux RPM and AppImage desktop packages in `release-staging`
- Added `ARIYA_ARCH` / `bitchord.arch` target-architecture override property
- Bumped Ariya to `2.0.0` / versionCode `22`
- Added `ARIYA_NEPTUNE_1.2.0_MIGRATION_REPORT.md` audit report

### Files Modified
- `.github/workflows/ci.yml` (new)
- `.github/workflows/release.yml` (new)
- `app/build.gradle.kts` (version 1.9.0 → 2.0.0, code 21 → 22)
- `desktop/build.gradle.kts` (RPM/AppImage staging, arch override)
- `ARIYA_NEPTUNE_1.2.0_MIGRATION_REPORT.md` (new)

---

## Commit: 82197fb7 - Finalize Migration Report

### Changes
- Updated `ARIYA_NEPTUNE_1.2.0_MIGRATION_REPORT.md` with push/tag status
- Confirmed branch `migration/neptune-1.2.0` and tag `v2.0.0` pushed to official Ariya repo
- Release workflow triggered by tag push

---

## Commit: 1c376fbb - Complete Cross-Platform Migration

### New Files
- `wear/build.gradle.kts` - Wear OS module build configuration
- `wear/proguard-rules.pro` - Wear OS ProGuard rules
- `wear/src/main/AndroidManifest.xml` - Wear OS manifest
- `wear/src/main/kotlin/moe/rukamori/archivetune/wear/WearApp.kt` - Wear Application class
- `wear/src/main/kotlin/moe/rukamori/archivetune/wear/MainActivity.kt` - Wear main Activity
- `ARIYA_COMPLETE_CROSS_PLATFORM_MIGRATION_REPORT.md` - Complete audit report

### Files Modified
- `settings.gradle.kts` - Added `include(":wear")`
- `gradle/libs.versions.toml` - Added Wear OS dependencies (Compose Wear, tiles, complications, ongoing, play-services-wearable)
- `desktop/build.gradle.kts` - `nativeClassifier` respects `targetArch`; added `stageWindowsMsi`; `stageRelease` includes MSI for Windows
- `ARIYA_NEPTUNE_1.2.0_MIGRATION_REPORT.md` - Updated with all changes

---

## Commit: 05298e77 - Release Workflow Fix (current)

### Changes
- Rewrote `.github/workflows/release.yml` to handle existing v2.0.0 release
- Fixed `wear/build.gradle.kts` signing config: `release_config` → `release`

### Release Workflow Fixes
1. **Existing release handling:** Checks `gh release view` before creating; uploads to existing release instead of failing
2. **`workflow_dispatch` support:** Manual trigger with `tag` input for building against existing tags
3. **Asset deduplication:** Skips upload if asset with same name already exists in release
4. **Checksum verification:** Downloads and verifies SHA256SUMS.txt after upload
5. **Removed `skip=true`:** Previously skipped everything when tag existed; now proceeds to upload assets

### Wear Module Fix
- `signingConfigs.getByName("release_config")` → `signingConfigs.getByName("release")` matching Ariya's app module

---

## Preserved Ariya Identity (NOT Changed)

| Item | Value |
|------|-------|
| Application name | Ariya |
| Android application ID | `com.ariya.music` |
| macOS bundle ID | `com.vickyhubhai.ariya` |
| Website | https://ariyamusic.us.ci/ |
| Privacy | https://ariyamusic.us.ci/privacy |
| GitHub | https://github.com/vickyhubhai/Ariya |
| News | https://github.com/vickyhubhai/Ariya_news |
| Instagram | iamvicky.root |
| Credits | TerrorBhai & Astrix Team |
| Version | 2.0.0 / code 22 |

---

## Features Preserved (NOT Modified)

- All 12 lyrics providers (BetterLyrics, KuGou, LrcRed, NetEase, Paxsenix, SimpMusic, YouTubeCaptions, LrcLib, Unison, YouLyPlus, Genius, Bini, Megalobix)
- Lyrics fallback chain and provider priority
- Music playback, queue management, playlist management
- Background playback, media session, notification controls
- Audio quality, effects, equalizer
- Downloads, FLAC streaming
- Qobuz, Monochrome, JioSaavn integrations
- Music Together, Discord RPC
- Authentication, offline caching
- Desktop functionality, Android TV support
- Existing settings and appearance customizations

---

## Upstream NepTune/OpenTune Comparison

| Feature | NepTune 1.2.0 | Ariya v2.0.0 | Action |
|---------|--------------|--------------|--------|
| Lyrics providers | 7 | 12 | Preserved (Ariya ahead) |
| Wear OS module | Yes | Yes (new) | Migrated |
| Desktop DEB/RPM/AppImage | Yes | Yes | Configured |
| Desktop MSI/Portable | Yes | Yes | MSI added |
| GitHub CI/workflows | Yes | Yes | Added |
| Release automation | Yes | Yes | Fixed for existing release |
| iOS source | Swift Package | Source exists | Documented as blocked |
| Windows ARM64 | Yes | Blocked | Documented |
| macOS ARM64 | Yes | Blocked | No ARM64 runner |
