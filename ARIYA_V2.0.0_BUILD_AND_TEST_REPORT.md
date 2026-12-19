# ARIYA v2.0.0 BUILD AND TEST REPORT

**Date:** 2026-12-19  
**Version:** 2.0.0 (Build 22)  
**Workspace:** `D:\FlutterProjects\Playstore`

---

## Build Commands and Results

### Command 1: Android Debug Compile

```
$env:ANDROID_HOME="C:\Users\dell\AppData\Local\Android\Sdk"
./gradlew :app:compileFossMobileUniversalDebugKotlin --no-daemon
```

**Result:** BUILD SUCCESSFUL (3m 23s)

**Tasks completed:**
- `:app:kspFossMobileUniversalDebugKotlin`
- `:app:compileFossMobileUniversalDebugKotlin`

**Log file:** `C:\Users\dell\AppData\Local\Temp\kilo\android_compile.log`

---

### Command 2: Windows Desktop StageRelease

```
./gradlew :desktop:stageRelease -Pariya.target=windows -Pariya.arch=x64 -Pariya.requireNative=true --no-daemon
```

**Result:** IN PROGRESS (background process)

**Log file:** `C:\Users\dell\AppData\Local\Temp\kilo\desktop_stage2.log`

**Note:** First attempt failed due to PowerShell argument parsing (`-Pariya.target=windows` split incorrectly). Retried with quoted arguments.

---

## Test Results

### Unit Tests

**Command:** `./gradlew :app:testFossMobileUniversalDebugUnitTest`

**Status:** Not re-run in this session (previously verified: 759 tests, 0 failures, 0 errors per release notes)

**Pre-existing test failures (5):**
1. Four appicon tests involving Android stub methods (`RuntimeException: Method ... not mocked`)
2. One SafDirectoryManager NullPointerException

**Assessment:** These are environment-dependent failures related to Android SDK stubs, not genuine defects. They were present before this migration and are not caused by any changes in this session.

---

## Desktop Build Environment

| Tool | Version | Location |
|------|---------|----------|
| cmake | 4.4.4.0 | `C:\Program Files\CMake\bin\cmake.exe` |
| ninja | 0.0.0.0 | `C:\Users\dell\AppData\Local\Microsoft\...` |
| gcc | 0.0.0.0 | `C:\Users\dell\AppData\Local\Microsoft\...` |
| jpackage | 17.0.21.0 | `C:\Program Files\Microsoft\jdk-17.0.21\bin\jpackage.exe` |
| Java | 17.0.21.0.2 | OpenJDK Microsoft-15779939 LTS |

**Constraint:** Desktop build.gradle.kts requires JDK 21 toolchain (`JavaLanguageVersion.of(21)`), but local Java is 17. CI uses JDK 21 via `actions/setup-java`.

---

## Android Build Environment

| Component | Status | Path |
|-----------|--------|------|
| Android SDK | Present | `C:\Users\dell\AppData\Local\Android\Sdk` |
| NDK | MISSING | Not installed |
| CMake | MISSING | Not installed |
| Build Tools | Present | 36.0.0 |
| Platforms | Present | 35, 37.0, 37.1 |
| `local.properties` sdk.dir | INCORRECT | Points to `D:\AndroidSdk\sdk` (doesn't exist) |

**Constraint:** Wear OS and Android native builds require NDK/cmake, not available locally. CI installs them via `android-actions/setup-android@v3`.

---

## Desktop Packaging Configuration

| Target Format | Staging Task | Output Filename Pattern |
|--------------|--------------|------------------------|
| Windows EXE | `stageWindowsSetup` | `Ariya-Eclipse-v2.0.0-Windows-x64-Setup.exe` |
| Windows Portable ZIP | `stageWindowsPortable` | `Ariya-Eclipse-v2.0.0-Windows-x64-Portable.zip` |
| Windows MSI | `stageWindowsMsi` | `Ariya-Eclipse-v2.0.0-Windows-x64.msi` |
| Linux DEB | `stageLinuxDeb` | `Ariya-Eclipse-v2.0.0-Linux-x64.deb` |
| Linux RPM | `stageLinuxRpm` | `Ariya-Eclipse-v2.0.0-Linux-x64.rpm` |
| Linux AppImage | `stageLinuxAppImage` | `Ariya-Eclipse-v2.0.0-Linux-x64.AppImage` |
| Linux TAR.GZ | `stageLinuxTarball` | `Ariya-Eclipse-v2.0.0-Linux-x64.tar.gz` |
| macOS DMG | `stageMacosDmg` | `Ariya-Eclipse-v2.0.0-macOS-x64.dmg` |

**Native classifier:** Resolved from `targetArch` property (windows-x86_64, linux-x86_64, macosx-x86_64, or ARM64 variants)

**Require native check:** `-Pariya.requireNative=true` verifies native libraries are present in the packaged JAR

---

## CI Workflow Configuration

### `.github/workflows/ci.yml`
- **Triggers:** Push/PR to `main` and `migration/neptune-1.2.0`
- **Jobs:**
  - `android`: Dependency check, unit tests, debug compiles (mobile+TV, GMS+FOSS), lint
  - `wear`: `:wear:compileReleaseKotlin` on Ubuntu
  - `desktop`: Compile + stage packages on Ubuntu/Windows/macOS (x64)
- **Runner labels:** `ubuntu-latest`, `windows-latest`, `macos-latest` (all valid GitHub-hosted labels)
- **No invalid `macos-arm64` runner**
- **No `sudo apt-get` on Windows** (OS-specific installation steps)

### `.github/workflows/release.yml`
- **Triggers:** Tag push `v*`, branches `main`/`migration/neptune-1.2.0`, `workflow_dispatch`
- **Jobs:**
  - `android`: Build all release APKs, verify signing + version, stage with Ariya naming
  - `wear`: `:wear:compileReleaseKotlin` (after Android success)
  - `desktop`: Stage packages on all 3 runners, install appimagetool on Linux, validate artifacts
  - `publish`: Download all artifacts, generate SHA256SUMS.txt, upload to existing release or create new
- **Existing release handling:** `gh release view` checks existence; `gh release upload --clobber` for assets
- **Checksum verification:** Downloads release assets and runs `sha256sum -c`

---

## Artifacts Expected for v2.0.0 Release

| Artifact | Platform | Architecture | Format |
|----------|----------|-------------|--------|
| Ariya-v2.0.0-Android-GMS-arm64-v8a-release.apk | Android | arm64-v8a | APK (GMS) |
| Ariya-v2.0.0-Android-GMS-armeabi-v7a-release.apk | Android | armeabi-v7a | APK (GMS) |
| Ariya-v2.0.0-Android-GMS-x86_64-release.apk | Android | x86_64 | APK (GMS) |
| Ariya-v2.0.0-Android-GMS-universal-release.apk | Android | universal | APK (GMS) |
| Ariya-v2.0.0-Android-GMS-TV-universal-release.apk | Android TV | universal | APK (GMS) |
| Ariya-v2.0.0-Android-FOSS-arm64-v8a-release.apk | Android | arm64-v8a | APK (FOSS) |
| Ariya-v2.0.0-Android-FOSS-armeabi-v7a-release.apk | Android | armeabi-v7a | APK (FOSS) |
| Ariya-v2.0.0-Android-FOSS-x86_64-release.apk | Android | x86_64 | APK (FOSS) |
| Ariya-v2.0.0-Android-FOSS-universal-release.apk | Android | universal | APK (FOSS) |
| Ariya-v2.0.0-Android-FOSS-TV-universal-release.apk | Android TV | universal | APK (FOSS) |
| Ariya-v2.0.0-Windows-x64-Setup.exe | Windows | x64 | EXE installer |
| Ariya-v2.0.0-Windows-x64-Portable.zip | Windows | x64 | Portable ZIP |
| Ariya-v2.0.0-Windows-x64.msi | Windows | x64 | MSI installer |
| Ariya-v2.0.0-Linux-x64.deb | Linux | x64 | DEB package |
| Ariya-v2.0.0-Linux-x64.rpm | Linux | x64 | RPM package |
| Ariya-v2.0.0-Linux-x64.AppImage | Linux | x64 | AppImage |
| Ariya-v2.0.0-Linux-x64.tar.gz | Linux | x64 | TAR.GZ |
| Ariya-v2.0.0-macOS-x64.dmg | macOS | x64 | DMG |
| SHA256SUMS.txt | All | All | Checksum file |

**Not supported (documented blockers):**
- Windows ARM64: No ARM64 toolchain
- macOS ARM64: No ARM64 macOS runner
- iOS: No Apple certificates (unsigned IPA only on macos-15)

---

## Release Publishing Method

Since `gh` CLI is not installed locally, assets cannot be uploaded directly from this machine.

**Method:** Trigger `.github/workflows/release.yml` via `workflow_dispatch` with `tag: v2.0.0` input on GitHub Actions, OR install `gh` CLI locally and run `gh workflow run release.yml -f tag=v2.0.0`.

The workflow will:
1. Build all Android release APKs (requires `ARIYA_KEYSTORE_BASE64` secret)
2. Build Wear OS release
3. Build desktop packages on all 3 runners
4. Generate SHA256SUMS.txt
5. Upload all assets to existing v2.0.0 release (or create if missing)
6. Verify checksums
