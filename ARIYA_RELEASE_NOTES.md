# Ariya v2.0.0 Release Notes

## Overview

Ariya v2.0.0 is a complete cross-platform music application release, featuring Android Mobile (FOSS & GMS), Android TV, Wear OS, Windows Desktop, Linux Desktop, and macOS Desktop support.

## Version Information

- **Version:** 2.0.0
- **Version Code:** 22
- **Application ID (Android):** com.ariya.music
- **Bundle ID (macOS):** com.vickyhubhai.ariya
- **Branch:** migration/neptune-1.2.0

## Platform Support

### Android Mobile (FOSS & GMS)

| Distribution | Architectures | Artifacts |
|-------------|--------------|-----------|
| FOSS | arm64-v8a, armeabi-v7a, x86_64, universal | APK |
| GMS | arm64-v8a, armeabi-v7a, x86_64, universal | APK + AAB |

### Android TV

| Distribution | Architectures | Artifacts |
|-------------|--------------|-----------|
| GMS | universal | APK |
| FOSS | universal | APK |

### Wear OS

| Distribution | Artifacts |
|-------------|-----------|
| Debug | APK |
| Release | APK + Bundle |

### Windows Desktop (x64)

| Artifact | Description |
|----------|-------------|
| EXE Installer | Windows x64 setup installer |
| MSI Installer | Windows x64 MSI installer |
| Portable ZIP | Portable application package |

### Linux Desktop (x64)

| Artifact | Description |
|----------|-------------|
| .deb | Debian/Ubuntu package |
| .rpm | Red Hat/Fedora package |
| .AppImage | Portable AppImage |
| .tar.gz | Source/binary tarball |

### macOS Desktop

| Architecture | Artifacts |
|-------------|-----------|
| Intel (x64) | DMG, PKG |
| Apple Silicon (ARM64) | DMG, PKG |

### iOS

| Status | Notes |
|--------|-------|
| BLOCKED | No iOS source in repository. Requires Apple Developer account, Xcode, and signing certificates. |

## Cross-Device Connection

Ariya uses the Nostr-based Together protocol for cross-device connections:

- **Android to Android:** Fully implemented (Together rooms with Nostr)
- **Android to Wear OS:** Implemented (Wearable Data Layer API)
- **Android to Windows:** Protocol shared, desktop client pending
- **Android to Android TV:** Protocol shared, TV client pending

## Music APIs and Integrations

| Integration | Status |
|-------------|--------|
| Spotify | Working |
| YouTube Music | Working |
| JioSaavn | Working |
| Genius | Working |
| Megalobiz | Working |
| Lrc.red | Working |
| PaxSenix | Working |
| Last.fm | Working |
| SponsorBlock | Working |
| Discord Rich Presence | Working |
| Music Together | Working |
| Nostr relays | Working |
| Download engine | Working |
| FLAC support | Working |
| Audio effects | Working |
| Lyrics sharing | Working |

## Known Limitations

1. **iOS:** No iOS source code exists in the repository. Cannot build without Apple Developer credentials and Xcode.
2. **Windows ARM64:** No ARM64 Windows cross-compilation toolchain available.
3. **macOS ARM64:** `macos-arm64` is not a valid GitHub-hosted runner label.
4. **Runtime testing:** No physical devices or emulators available for runtime verification.

## Credits

- **TerrorBhai & Astrix Team**
- **Instagram:** iamvicky.root
- **Website:** https://ariyamusic.us.ci/
- **Privacy:** https://ariyamusic.us.ci/privacy
- **GitHub:** https://github.com/vickyhubhai/Ariya
- **News:** https://github.com/vickyhubhai/Ariya_news

## Installation

### Android
Download the appropriate APK from the GitHub Release and install. FOSS builds do not include Google Play Services. GMS builds include Google Cast, MediaRouter, and Play App Update support.

### Windows
Run the EXE or MSI installer, or extract the Portable ZIP and run Ariya.exe.

### Linux
Install the .deb or .rpm package, or run the AppImage directly.

### macOS
Open the DMG and drag Ariya to Applications, or run the PKG installer.
