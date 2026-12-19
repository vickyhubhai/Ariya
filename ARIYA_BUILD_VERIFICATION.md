# ARIYA BUILD VERIFICATION REPORT

**Version:** 2.0.0 (Build 22)  
**Date:** 2026-12-19  
**Branch:** migration/neptune-1.2.0

## Build Environment

| Component | Version | Status |
|-----------|---------|--------|
| Gradle | 9.6.1 (wrapper) | Verified |
| Android Gradle Plugin | 9.2.1 | Verified |
| Kotlin | 2.4.0 | Verified |
| JDK (Gradle daemon) | 21.0.12 | Verified |
| JDK (system) | 17.0.21 | Installed |
| Android NDK | r28.2.13676358 | Installed |
| CMake | 3.22.1 | Installed |
| Android SDK | compileSdk 37, build-tools 36.0.0 | Installed |
| Release Keystore | app/keystore/release.keystore | Present |

## Android Mobile Build Results

| Variant | Architecture | Status | APK Size | Application ID | Version |
|---------|-------------|--------|----------|----------------|---------|
| FOSS | arm64-v8a | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| FOSS | armeabi-v7a | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| FOSS | x86_64 | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| FOSS | universal | PASS | 42,362,213 | com.ariya.music | 2.0.0 / 22 |
| GMS | arm64-v8a | PASS | 38,076,612 | com.ariya.music | 2.0.0 / 22 |
| GMS | armeabi-v7a | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| GMS | x86_64 | PASS | 38,130,502 | com.ariya.music | 2.0.0 / 22 |
| GMS | universal | PENDING | - | com.ariya.music | 2.0.0 / 22 |

## Android TV Build Results

| Variant | Architecture | Status | APK Size | Application ID | Version |
|---------|-------------|--------|----------|----------------|---------|
| GMS | universal | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| FOSS | universal | PENDING | - | com.ariya.music | 2.0.0 / 22 |

## Wear OS Build Results

| Variant | Status | APK Size | Application ID | Version |
|---------|--------|----------|----------------|---------|
| Debug | PENDING | - | com.ariya.music | 2.0.0 / 22 |
| Release | PENDING | - | com.ariya.music | 2.0.0 / 22 |

## Windows Desktop Build Results

| Artifact | Architecture | Status | Size |
|----------|-------------|--------|------|
| Setup.exe | x64 | PASS (prior session) | 253,403,136 |
| Portable.zip | x64 | PASS (prior session) | 251,543,130 |
| MSI | x64 | PASS (prior session) | 252,715,892 |
| ARM64 | - | BLOCKED | No toolchain |

## Linux Desktop Build Results

| Artifact | Architecture | Status |
|----------|-------------|--------|
| .deb | x64 | BLOCKED (no Linux runner) |
| .rpm | x64 | BLOCKED (no Linux runner) |
| .AppImage | x64 | BLOCKED (no Linux runner) |
| .tar.gz | x64 | BLOCKED (no Linux runner) |

## macOS Desktop Build Results

| Artifact | Architecture | Status |
|----------|-------------|--------|
| .dmg | x64 | BLOCKED (no macOS runner) |
| .dmg | ARM64 | BLOCKED (no ARM64 macOS runner) |
| .pkg | x64 | BLOCKED (no macOS runner) |
| .pkg | ARM64 | BLOCKED (no macOS runner) |

## iOS Build Results

| Component | Status |
|-----------|--------|
| Source | BLOCKED (no iOS source in repository) |
| Xcode project | BLOCKED (no Xcode available) |
| Simulator build | BLOCKED |
| Device archive | BLOCKED |
| IPA | BLOCKED (no signing credentials) |

## Signing Verification

All Android release APKs are signed with the release keystore at `app/keystore/release.keystore`. Debug builds use the default debug keystore.

## ABI Verification

Native libraries verified for arm64-v8a, armeabi-v7a, x86_64 architectures via CMake externalNativeBuild.

## R8/ProGuard Verification

Release builds use R8 minification with proguard-android-optimize.txt and custom proguard-rules.pro.

## Genuine Blockers

1. **iOS:** No iOS source code exists. No Apple Developer credentials available.
2. **Windows ARM64:** No ARM64 Windows cross-compilation toolchain.
3. **macOS ARM64:** No `macos-arm64` GitHub-hosted runner label.
4. **Linux/macOS desktop:** No local runners available (requires GitHub Actions).
5. **Runtime testing:** No physical devices or emulators available.
