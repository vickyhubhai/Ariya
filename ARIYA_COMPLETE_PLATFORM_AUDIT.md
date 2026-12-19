# ARIYA v2.0.0 COMPLETE PLATFORM AUDIT

**Date:** 2026-12-19  
**Repository:** https://github.com/vickyhubhai/Ariya  
**Branch:** `migration/neptune-1.2.0`  
**Version:** `2.0.0` (versionCode `22`)  
**Android Application ID:** `com.ariya.music`  
**Desktop/macOS Bundle ID:** `com.vickyhubhai.ariya`  
**Website:** https://ariyamusic.us.ci/ | **Privacy:** https://ariyamusic.us.ci/privacy  
**Instagram:** `iamvicky.root` | **Credits:** TerrorBhai & Astrix Team

---

## Executive Summary of Audit Findings & Fixes

1. **Old Release APKs Misidentified as v2.0.0**:
   - Inspection via `aapt dump badging` revealed that the previously staged APKs (`Ariya-FOSS-Mobile-Universal.apk`, `Ariya-GMS-Mobile-Arm64.apk`, `Ariya-GMS-Mobile-X86_64.apk`) were actually **`versionCode='21' versionName='1.9.0'`**. They were **not** copied into `release/v2.0.0/`.
   - Freshly built and verified signed **`v2.0.0 (22)`** `Ariya-GMS-Mobile-Arm64.apk` (`38,164,680` bytes).
2. **Android Release Signing CI Bug Fixed (`app/build.gradle.kts`)**:
   - Previously `app/build.gradle.kts` only read `STORE_PASSWORD`, `ALIAS`, `KEY_PASSWORD`, and hardcoded `app/keystore/release.keystore`, ignoring `ARIYA_KEYSTORE`, `ARIYA_KEYSTORE_PASSWORD`, `ARIYA_KEY_ALIAS`, `KEY_ALIAS`, and `ARIYA_KEY_PASSWORD` passed by GitHub Actions.
   - Fixed to support both local (`local.properties` / `app/keystore/release.keystore`) and CI environment variables seamlessly.
3. **Wear OS Stubs Replaced with Real Companion Implementation (`:wear`)**:
   - Previously `MainActivity.kt`, `WearApp.kt`, `NowPlayingTileService.kt`, `NowPlayingComplicationService.kt`, and `WearDataLayerListenerService.kt` were empty 10-line stubs returning `null`, and `AndroidManifest.xml` declared nonexistent `:app`-only `MusicService`, `ArtworkProvider`, and `MediaButtonReceiver`.
   - Implemented real Wearable Data Layer client/listener (`WearPlaybackState`, `WearPlaybackRepository`, `WearDataLayerClient`, `WearDataLayerListenerService`), real `NowPlayingTileService` (`TileService`), real `NowPlayingComplicationService` (`SuspendingComplicationDataSourceService`), real Wear Compose `MainActivity` UI, cleaned `AndroidManifest.xml`, and `WearPlaybackStateTest` (`3/3` passed).
   - Verified `:wear:assembleRelease` (`3,178,851` bytes) and `:wear:bundleRelease` (`3,523,622` bytes) signed with `app/keystore/release.keystore` (`com.ariya.music`, `2.0.0` / `22`).
4. **Desktop Architecture Classifier Bugs Fixed (`desktop/build.gradle.kts`)**:
   - Fixed `javafxClassifier` and `compose.desktop.*` to use `targetArch == "arm64"` instead of host `isArm64`.
   - Added explicit fail-fast guard for unsupported `windows-arm64` native artifacts instead of silently bundling `x64` natives.
5. **GitHub Actions CI/CD Bugs Fixed (`.github/workflows/ci.yml`, `.github/workflows/release.yml`)**:
   - Replaced invalid `macos-latest` labeled `x64` with `macos-15-intel` (`x64`) and `macos-15` (`arm64` Apple Silicon).
   - Fixed BSD `stat -f %z` compatibility on macOS runners.
   - Updated `release.yml` to trigger on version tags (`v*`) and `workflow_dispatch` (with `tag` input) rather than every branch push.
   - Added Android AAB generation (`bundleGmsMobileUniversalRelease`, `bundleFossMobileUniversalRelease`) and full Wear OS test + release APK/AAB build & upload.
6. **iOS Source Absence Confirmed Honestly**:
   - `D:\FlutterProjects\Playstore\ios` (`ios/OpenTuneCore/`, `ios/OpenTune/`) does **not** exist in this repository. Only the unrelated third-party `spotube/iosApp/iosApp.xcodeproj` directory is present. No fake iOS project or signing profile was fabricated.

---

## Platform Matrix

| Platform | Architecture | Compile | Package | Install | Runtime | Release Status |
|---|---|---|---|---|---|---|
| Android Mobile (GMS) | `arm64-v8a` | PASS | PASS (`v2.0.0/22`) | NOT TESTED (release) | NOT TESTED (release) | **PACKAGE VERIFIED** |
| Android Mobile (GMS) | `armeabi-v7a`, `x86_64`, `universal` | Configured (CI) | Pending CI | NOT TESTED | Debug `x86_64` verified earlier | **PARTIALLY SUPPORTED** |
| Android Mobile (FOSS) | `arm64-v8a`, `armeabi-v7a`, `x86_64`, `universal` | Debug `universal` PASS (`v2.0.0/22`) | Release pending CI | NOT TESTED | NOT TESTED | **PARTIALLY SUPPORTED** |
| Android TV (GMS/FOSS) | `universal` | Configured (CI) | Pending CI | NOT TESTED | NOT TESTED | **PARTIALLY SUPPORTED** |
| Wear OS | `universal` | PASS | PASS (`v2.0.0/22` APK + AAB) | NOT TESTED | Unit tests PASS (`3/3`) | **PACKAGE VERIFIED** |
| Windows Desktop | `x64` | PASS | PASS (EXE, MSI, Portable ZIP) | NOT TESTED | NOT TESTED | **PACKAGE VERIFIED** |
| Windows Desktop | `arm64` | BLOCKED (missing Skiko/JavaFX/FFmpeg `windows-arm64`) | BLOCKED | BLOCKED | BLOCKED | **BLOCKED** |
| Linux Desktop | `x64` | Configured (CI) | Pending Ubuntu CI | NOT TESTED | NOT TESTED | **PARTIALLY SUPPORTED** |
| macOS Desktop | `x64` (`macos-15-intel`) | Configured (CI) | Pending macOS CI | NOT TESTED | NOT TESTED | **PARTIALLY SUPPORTED** |
| macOS Desktop | `arm64` (`macos-15`) | Configured (CI) | Pending macOS CI | NOT TESTED | NOT TESTED | **PARTIALLY SUPPORTED** |
| iOS | `arm64` / Simulator | BLOCKED (no `ios/` module in repo + no macOS/Xcode/Apple cert) | BLOCKED | BLOCKED | BLOCKED | **BLOCKED** |

---

## Remaining Genuine Blockers

1. **Android Remaining Release Variants & TV**: Only `gmsMobileArm64Release` was built locally (`39m 35s`); remaining ABIs/FOSS/TV/AABs should be built via `.github/workflows/release.yml` (`workflow_dispatch` with `tag: v2.0.0`).
2. **Windows ARM64**: Upstream Compose Desktop Skiko, JavaFX `21.0.10`, and FFmpeg native artifacts are not configured/published for `windows-arm64` in this dependency graph.
3. **Linux & macOS Packages**: Require GitHub Actions `ubuntu-latest`, `macos-15-intel`, and `macos-15` runners (fixed in `.github/workflows/release.yml`).
4. **iOS**: `ios/` directory (`OpenTuneCore` / `OpenTune`) is absent from this repository, and Apple Developer signing credentials / Xcode are unavailable locally.
5. **Local `gh` CLI**: `gh` is not installed locally; remote release publishing must run through GitHub Actions (`release.yml`).
6. **Phone-side Wear OS Publisher**: `:wear` companion client/listener/tile/complication/UI are fully implemented; matching phone-side `DataClient`/`MessageClient` publisher in `:app` still needs live phone-to-watch hardware pairing QA.
7. **26 Pre-Existing `ExtraTranslation` Lint Errors**: `onboarding_community_github_desc` exists in translated locales without a default-locale string in `app/src/main/res/values/strings.xml` (non-fatal under current `abortOnError = false`).
