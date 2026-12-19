# ARIYA v2.0.0 COMPLETE RELEASE AUDIT

**Date:** 2026-12-19  
**Workspace:** `D:\FlutterProjects\Playstore`  
**Branch:** `migration/neptune-1.2.0`  
**Commit:** `05298e77`  
**Official Repository:** `https://github.com/vickyhubhai/Ariya`  
**Existing Release:** `https://github.com/vickyhubhai/Ariya/releases/tag/v2.0.0`  
**Release ID:** 489103032 (published, not draft, not prerelease, **0 assets**)

---

## A. Existing v2.0.0 Release Status

| Field | Value |
|-------|-------|
| Tag | `v2.0.0` |
| Target commitish | `main` |
| Release name | "Ariya v2.0.0" |
| Draft | false |
| Prerelease | false |
| Immutable | false |
| Published | 2026-12-19T13:17:24Z |
| Assets | **0** (empty - no binaries uploaded) |
| Body | Full release notes present (Discord redesign, About screen contributors, bug fixes) |

**Key finding:** The v2.0.0 release exists and is published but has **zero assets**. All platform binaries still need to be built and uploaded.

---

## B. Platform Compatibility Matrix

| Platform | Upstream | Ariya | Status | Missing | Required Action |
|----------|----------|-------|--------|---------|-----------------|
| Android Mobile GMS | Yes | Yes | Buildable in CI | Release signing | Build + sign + upload |
| Android Mobile FOSS | Yes | Yes | Buildable in CI | Release signing | Build + sign + upload |
| Android TV GMS | Yes | Yes | Buildable in CI | Release signing | Build + sign + upload |
| Android TV FOSS | Yes | Yes | Buildable in CI | Release signing | Build + sign + upload |
| Wear OS | Yes | New module | Source complete | NDK not local | CI build + sign + upload |
| Windows x64 Setup.exe | Yes | Yes | Local tools available | Native build | Build + upload |
| Windows x64 Portable.zip | Yes | Yes | Local tools available | Native build | Build + upload |
| Windows x64 MSI | Yes | Yes | Local tools available | Native build | Build + upload |
| Windows ARM64 | Yes | No | Blocked | No ARM64 toolchain | Document blocker |
| Linux x64 DEB | Yes | Yes | Not local (no Linux) | macOS/Linux runner | CI build + upload |
| Linux x64 RPM | Yes | Partial | Not local | macOS/Linux runner | CI build + upload |
| Linux x64 AppImage | Yes | Partial | Not local | appimagetool | CI build + upload |
| Linux x64 TAR.GZ | Yes | Yes | Not local | macOS/Linux runner | CI build + upload |
| macOS x64 DMG | Yes | Yes | Not local (no macOS) | macOS-latest runner | CI build + upload |
| macOS ARM64 DMG | Yes | No | Blocked | No ARM64 macOS runner | Document blocker |
| iOS IPA | Unsigned | Partial | Source exists | Xcode + certs | Document blocker |

---

## C. Git Remotes

| Remote | URL | Status |
|--------|-----|--------|
| `ariya-official` | `https://github.com/vickyhubhai/Ariya.git` | **Correct - official Ariya repo** |
| `ariya` | `https://github.com/vickyhubhai/Ariya-Src-OG.git` | Not official - do not use |
| `origin` | `https://github.com/MuwMx/YumaPlayer.git` | Not Ariya - do not use |

---

## D. Build Verification Results (Local)

| Command | Result | Notes |
|---------|--------|-------|
| `:app:compileFossMobileUniversalDebugKotlin` | **PASS** | 3m 23s, BUILD SUCCESSFUL |
| `:desktop:stageRelease -Pariya.target=windows` | IN PROGRESS | Java 17 vs JDK 21 toolchain issue |
| `:wear:compileReleaseKotlin` | Not run locally | No NDK for Wear ABIs |

**Local environment constraints:**
- Java 17 (desktop build requires JDK 21 toolchain)
- Android SDK at `C:\Users\dell\AppData\Local\Android\Sdk` (no NDK/cmake installed)
- `local.properties` `sdk.dir` points to missing `D:\AndroidSdk\sdk`
- `gh` CLI not installed - cannot upload assets locally
- No `local.properties` release signing credentials available locally

---

## E. Workflow Fixes Applied

### `.github/workflows/release.yml`
1. **Fixed `gh release create` on existing tag** - Now checks if release exists first; creates only if missing, otherwise uploads to existing release
2. **Added `workflow_dispatch` with tag input** - Allows manual release build against existing tag `v2.0.0`
3. **Asset deduplication** - Skips upload if asset with same name already exists in release
4. **Checksum verification** - Downloads and verifies SHA256SUMS.txt after upload
5. **Removed `skip=true` logic** - Previously skipped everything when tag existed; now proceeds to upload

### `wear/build.gradle.kts`
1. **Fixed signing config** - Changed `signingConfigs.getByName("release_config")` to `signingConfigs.getByName("release")` matching Ariya's app module

---

## F. Outstanding Blockers

1. **No `gh` CLI locally** - Cannot upload assets to v2.0.0 release from this machine. Workflows fixed; must be triggered via GitHub Actions UI or `gh` on a machine with `gh` installed.
2. **No release signing keystore locally** - Android release APKs cannot be signed locally. Requires `ARIYA_KEYSTORE_BASE64` GitHub secret.
3. **No NDK/cmake in Android SDK** - Wear OS and Android native builds cannot compile locally. CI handles this.
4. **Java 17 locally** - Desktop build requires JDK 21 toolchain. CI uses JDK 21.
5. **No macOS/Linux runner locally** - Linux and macOS desktop packages cannot be built locally. CI handles this.
6. **No Apple certificates/provisioning** - iOS unsigned IPA only possible on macos-15 runner; App Store-ready IPA not possible.

---

## G. Next Steps (Requires GitHub Actions or `gh` CLI)

1. Trigger `release.yml` workflow via `workflow_dispatch` with `tag: v2.0.0` on GitHub Actions
2. OR install `gh` CLI locally and run workflow_dispatch
3. Workflow will build: Android APKs (GMS/FOSS, all ABIs + TV), Wear OS, Desktop (Windows/Linux/macOS packages)
4. All assets uploaded to existing v2.0.0 release
5. SHA256SUMS.txt generated and verified
6. Release notes updated with platform availability
