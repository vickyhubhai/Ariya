# ARIYA v2.0.0 PLATFORM COMPATIBILITY REPORT

**Date:** 2026-12-19  
**Version:** 2.0.0 (Build 22)  
**Application ID:** `com.ariya.music`  
**macOS Bundle ID:** `com.vickyhubhai.ariya`

---

## Platform Compatibility Summary

| Platform | Artifact | Status | Buildable | Runtime-Tested | Blocker |
|----------|----------|--------|-----------|----------------|---------|
| Android Mobile (GMS) | arm64-v8a APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (GMS) | armeabi-v7a APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (GMS) | x86_64 APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (GMS) | Universal APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (FOSS) | arm64-v8a APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (FOSS) | armeabi-v7a APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (FOSS) | x86_64 APK | Source complete | Yes (CI) | No | Signing keystore |
| Android Mobile (FOSS) | Universal APK | Source complete | Yes (CI) | No | Signing keystore |
| Android TV (GMS) | Universal APK | Source complete | Yes (CI) | No | Signing keystore |
| Android TV (FOSS) | Universal APK | Source complete | Yes (CI) | No | Signing keystore |
| Wear OS | APK | Source complete (new module) | Yes (CI) | No | NDK not local |
| Windows x64 | Setup.exe | Packaging configured | Yes (CI) | No | None |
| Windows x64 | Portable.zip | Packaging configured | Yes (CI) | No | None |
| Windows x64 | MSI | Packaging configured | Yes (CI) | No | None |
| Windows ARM64 | .exe | Not supported | No | No | No ARM64 toolchain |
| Linux x64 | .deb | Packaging configured | Yes (CI) | No | None |
| Linux x64 | .rpm | Packaging configured | Yes (CI) | No | None |
| Linux x64 | .AppImage | Packaging configured | Yes (CI) | No | appimagetool in CI |
| Linux x64 | .tar.gz | Packaging configured | Yes (CI) | No | None |
| macOS x64 | .dmg | Packaging configured | Yes (CI) | No | None |
| macOS ARM64 | .dmg | Not supported | No | No | No ARM64 macOS runner |
| iOS | .ipa | Source exists | Partial (macos-15) | No | No Apple certificates |

---

## Details by Platform

### Android Mobile (GMS + FOSS)
- **Application ID:** `com.ariya.music` (preserved)
- **Version:** 2.0.0 / code 22
- **ABIs:** arm64-v8a, armeabi-v7a, x86_64, universal
- **Distributions:** GMS, FOSS
- **Local build:** Debug compile PASSED (`:app:compileFossMobileUniversalDebugKotlin`)
- **Release build:** Requires signing keystore (not available locally)
- **CI:** `assembleGmsMobile*Release` and `assembleFossMobile*Release` tasks configured

### Android TV (GMS + FOSS)
- **Application ID:** `com.ariya.music`
- **ABI:** universal
- **Distributions:** GMS, FOSS
- **TV launcher/Leanback:** Configured in existing TV flavor
- **Local build:** Not tested locally
- **CI:** `assembleGmsTvUniversalRelease` and `assembleFossTvUniversalRelease` tasks configured

### Wear OS (NEW MODULE)
- **Module:** `:wear` (newly added to `settings.gradle.kts`)
- **Namespace:** `moe.rukamori.archivetune.wear`
- **Application ID:** `com.ariya.music` (shared with phone for Wear data-layer pairing)
- **Min SDK:** 30
- **Features:** Compose Wear OS UI, tiles, complications, ongoing activity, data-layer sync
- **Local build:** Not tested (no NDK for Wear ABIs)
- **CI:** `:wear:compileReleaseKotlin` task configured

### Windows Desktop (x64)
- **Artifacts:** Setup.exe, Portable.zip, MSI
- **Packaging:** `TargetFormat.Exe`, `TargetFormat.Msi`, `TargetFormat.Deb`, `TargetFormat.Rpm` configured
- **Staging tasks:** `stageWindowsSetup`, `stageWindowsPortable`, `stageWindowsMsi`
- **Local tools:** cmake, ninja, gcc, jpackage available
- **Local build:** In progress (JDK 21 toolchain vs Java 17 local)
- **CI:** Ubuntu/Windows/macOS runners with `-Pariya.target`/`-Pariya.arch` properties

### Windows ARM64 Desktop
- **Status:** NOT SUPPORTED
- **Reason:** No ARM64 Windows cross-compilation toolchain; Compose Desktop/JavaFX 21 Windows ARM64 native classifiers not verified
- **Action:** Document as blocked; do not label x64 builds as ARM64

### Linux Desktop (x64)
- **Artifacts:** DEB, RPM, AppImage, TAR.GZ
- **Packaging:** All target formats configured
- **Staging tasks:** `stageLinuxDeb`, `stageLinuxRpm`, `stageLinuxTarball`, `stageLinuxAppImage`
- **AppImage:** Conditional on `appimagetool` availability; mandatory in CI release workflow
- **CI:** Ubuntu runner with `apt-get install cmake ninja-build mingw-w64`

### Linux ARM64 Desktop
- **Status:** NOT SUPPORTED
- **Reason:** No ARM64 Linux native dependency verification
- **Action:** Document as blocked

### macOS Desktop (x64 + ARM64)
- **x64 DMG:** Configured via `stageMacosDmg`; CI uses `macos-latest` runner
- **ARM64 DMG:** NOT SUPPORTED - no GitHub-hosted `macos-arm64` runner label exists
- **Bundle ID:** `com.vickyhubhai.ariya` (preserved)
- **Code signing:** Not configured locally; requires Apple certificates

### iOS
- **Source:** Swift Package (`ios/OpenTuneCore/Package.swift`) + SwiftUI app (`ios/OpenTune/`)
- **Status:** Source exists but incomplete for Ariya
- **Build:** Unsigned IPA only on `macos-15` runner via xcodebuild
- **Signing:** No Apple certificates or provisioning profiles available
- **App Store-ready:** NOT possible without certificates
- **Action:** Document as source-exists, unsigned-only, blocked

---

## Architecture Verification Rules

1. **Never label x64 as ARM64** - Architecture label must match actual compiled native libraries
2. **ARM64 only with verified toolchain** - JDK, Compose Desktop, JavaFX, and native deps must all support ARM64
3. **Valid GitHub runner labels only** - `macos-arm64` is NOT a valid GitHub-hosted runner label
4. **Release artifacts must match target architecture** - DEB/RPM/AppImage for Linux x64, DMG for macOS, EXE/MSI/ZIP for Windows
