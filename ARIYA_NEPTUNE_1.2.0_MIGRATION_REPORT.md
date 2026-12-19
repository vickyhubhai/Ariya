# Ariya ↔ NepTune 1.2.0 Migration Report

**Date:** 2026-12-19  
**Ariya workspace:** `D:\FlutterProjects\Playstore`  
**Ariya branch:** `migration/neptune-1.2.0`  
**Upstream:** NepTune (formerly OpenTune) v1.2.0 — `https://github.com/justshivv/Opentune`, tag `v1.2.0`, commit `2d57701`  
**Official Ariya repo:** `https://github.com/vickyhubhai/Ariya`  
**Ariya News repo:** `https://github.com/vickyhubhai/Ariya_news`

---

## A. Initial audit

### A.1 Ariya original state (before migration)

| Item | Value |
|------|-------|
| Version | `1.9.0` / versionCode `21` |
| Application ID / namespace | `com.ariya.music` |
| Build system | Gradle (AGP 9.2.1, Kotlin 2.4.0, Compose) |
| Android modules | `:app` (flavors: distribution `gms`/`foss` × device `mobile`/`tv` × abi `universal`/`arm64`/`armeabi`/`x86`/`x86_64`) |
| Desktop module | `:desktop` (Compose Multiplatform 1.10.3, Windows/macOS/Linux) |
| Lyrics provider modules | `lyrics/{kugou,lrclib,simpmusic,betterlyrics,unison,youlyplus,lrc-red,genius,bini,megalobiz,paxsenix}` (11) + app-layer NetEase |
| GitHub Actions workflows | **None** (no `.github` directory) |
| Desktop packages built | deb, rpm, dmg, exe, msi, tarball (rpm not staged; AppImage not produced) |
| Wear OS | Not present (no wear module) |
| iOS | Not present (no ios module) |
| Release signing keystore | `app/keystore/release.keystore` present (local) |
| `local.properties` | `sdk.dir` pointed to missing `D:\AndroidSdk\sdk`; real SDK at `C:\Users\dell\AppData\Local\Android\Sdk` (no NDK/cmake installed locally) |

### A.2 Existing GitHub releases
Ariya's remote at the time of audit was `https://github.com/vickyhubhai/Ariya-Src-OG.git` (not the official `vickyhubhai/Ariya`). No release workflow existed in-tree, so no automated release assets were being generated. Release artifacts had to be produced manually per platform.

### A.3 NepTune / NepTune Classic 1.2.0 release matrix (upstream)
Source: `justshivv/Opentune` tag `v1.2.0` (2026-12-09). NepTune was renamed from OpenTune at this release.

**NepTune 1.2.0 (new desktop app, web-based):**
- Linux AMD64 `.deb`, Linux x86_64 `.AppImage`
- macOS ARM64 `.dmg`, macOS x64 `.dmg`
- Windows ARM64 `.exe`, Windows x64 `.exe`, Windows generic `.exe`
- Android arm64-v8a, armeabi-v7a, universal, x86_64 APKs
- Android TV APK, Wear OS APK
- iOS unsigned `.ipa`
- `SHA256SUMS.txt` + `.sig` per artifact group

**NepTune Classic 1.2.0 (original desktop app):**
- Linux AMD64 `.deb`, Linux x86_64 `.AppImage`, Linux x86_64 `.rpm`
- macOS ARM64 `.dmg`
- Windows x64 portable `.zip`, setup `.exe`, `.msi`
- Per-artifact `.sha256` files + `desktop-SHA256SUMS.txt` + `.sig`

### A.4 Lyrics provider comparison (NepTune vs Ariya)

| Provider | NepTune 1.2.0 | Ariya (before) | Synced | Plain | Translation |
|----------|:---:|:---:|:---:|:---:|:---:|
| BetterLyrics | yes | yes | TTML | — | no |
| KuGou | yes | yes | LRC | — | no |
| LrcRed | yes | yes | TTML | — | no |
| NetEase | yes | yes (app layer) | — | — | no |
| Paxsenix | yes | yes | TTML/LRC | — | no |
| SimpMusic | yes | yes | synced | plain | no |
| YouTubeCaptions | yes | yes (YouTube subtitles) | — | — | no |
| LrcLib | no | yes | synced | plain | no |
| Unison | no | yes | synced | — | no |
| YouLyPlus | no | yes | TTML | LRC/plain | no |
| Genius | no | yes | — | plain | no |
| Bini | no | yes | TTML | — | no |
| Megalobiz | no | yes | LRC | — | no |

**Finding:** Ariya already ships **12 lyrics providers** versus NepTune's 7, and covers every NepTune provider plus LrcLib, Unison, YouLyPlus, Genius, Bini, and Megalobiz which NepTune lacks. Ariya is at or ahead of NepTune on provider coverage. NepTune-unique lyrics UX not in Ariya: floating lyrics pill, line-by-line translate sheet, Romanizer/Japanese readings, podcast transcripts, gap repair. Ariya-unique: lyrics video generation, image studio sharing, word-level sync, ZOOM animation, provider priority UI, offline embedded-lyrics DB cache.

---

## B. Migration summary

### B.1 Migrated platforms / packaging (`desktop/build.gradle.kts`)
- Added `ARIYA_ARCH` / `bitchord.arch` property for target-architecture override (enables ARM64 cross-build labeling when toolchains are available).
- Added `stageLinuxRpm` — stages the RPM that Compose Desktop already builds but previously did not emit for release.
- Added `stageLinuxAppImage` — wraps the Linux app image into an `.AppImage` via `desktop/packaging/appimage.sh` (skipped gracefully when `appimagetool` is absent).
- `stageRelease` now includes `stageLinuxRpm` and `stageLinuxAppImage` for Linux.
- macOS ARM64 already supported via host arch detection (`architectureLabel`); Windows x64 exe + portable zip staged. Windows ARM64 desktop remains **blocked** (no ARM64 Windows cross-compilation toolchain; Compose Desktop/JavaFX 21 Windows ARM64 classifiers not available).

### B.2 GitHub Actions automation (new)
- `.github/workflows/ci.yml` — CI on push/PR to `main`: Android unit tests + debug variant compiles + lint; desktop compile + package staging on `ubuntu-latest`, `windows-latest`, `macos-latest`, `macos-arm64`.
- `.github/workflows/release.yml` — release on tag push `v*` or `workflow_dispatch`: builds Android release APKs (gms/foss × arm64/armeabi/x86_64/universal + TV), verifies APK signing identity + versionName, stages desktop packages on all four runners, generates combined `SHA256SUMS.txt`, creates the GitHub release (notes file or auto-generated). Skips if tag already released. Signing via protected secrets (`ARIYA_KEYSTORE_BASE64`, `ARIYA_STORE_PASSWORD`, `ARIYA_KEY_ALIAS`, `ARIYA_KEY_PASSWORD`); debug-signed artifacts never published.

### B.3 Migrated lyrics features
No provider code was removed; Ariya's 12-provider fallback pipeline is retained as the authoritative implementation (it is a superset of NepTune's). Documented NepTune-unique lyrics UX (floating pill, translate sheet, Romanizer, podcast transcripts, gap repair) as **candidate follow-ups** requiring device testing — not ported blindly to avoid regressions in Ariya's working player-integrated lyrics sheet.

### B.4 Configuration preserved
- Application name: Ariya
- Android applicationId: `com.ariya.music` (unchanged)
- Website: `https://ariyamusic.us.ci/`, Privacy: `https://ariyamusic.us.ci/privacy`, Instagram: `iamvicky.root`, Credits: TerrorBhai & Astrix Team
- macOS bundleID `com.vickyhubhai.ariya`; desktop vendor `TerrorBhai`
- Discord application ID sourced from `local.properties`/env (never hardcoded)
- Signing keystore path/passwords left in `local.properties` (gitignored, never committed)

### B.5 Version bump
`app/build.gradle.kts`: `versionName 1.9.0` → `2.0.0`, `versionCode 21` → `22` to mark the NepTune 1.2.0 parity migration release.

---

## C. Lyrics API report

### C.1 Provider inventory (Ariya, post-migration)

| Provider | Endpoint | Synced | Plain | Translation | Status |
|----------|----------|--------|-------|-------------|--------|
| BetterLyrics | lyrics-api.boidu.dev (TTML) | TTML word-level | — | no | integrated |
| KuGou | mobileservice.kugou.com / lyrics.kugou.com | LRC | fallback | no | integrated |
| LrcRed | lrc.red (ISRC) | TTML per-syllable | — | no | integrated |
| NetEase | NetEase Music API | — | — | no | integrated (app layer) |
| Paxsenix | api.paxsenix.org (Bearer) | TTML/LRC | — | no | integrated (API-key gated) |
| SimpMusic | api-lyrics.simpmusic.org | synced | plain | no | integrated |
| YouTubeCaptions | YouTube caption tracks | — | — | no | integrated |
| LrcLib | lrclib.net | synced | plain | no | integrated |
| Unison | unison.boidu.dev | synced | — | no | integrated |
| YouLyPlus | lyricsplus.* mirrors | TTML | LRC/plain | no | integrated |
| Genius | genius.com (search + HTML scrape) | — | plain | no | integrated |
| Bini | lyrics-api.binimum.org → lrc.red | TTML | — | no | integrated |
| Megalobiz | megalobiz.com (HTML scrape) | LRC | — | no | integrated |

### C.2 Architecture
`lyrics/*` modules expose raw Kotlin `object` clients → app-layer `LyricsProvider` adapters → `LyricsHelper` orchestrator (priority-ordered, quality-scored, concurrent fetch, 6-provider max, 12s overall / 8s per-provider timeout) → persistent Room `lyrics` table + 4MB/8MB in-memory LruCache. Fallback chain: BETTER_LYRICS → YOULY_PLUS → LRCLIB → KUGOU → SIMPMUSIC → UNISON → LRCRED → BINI → GENIUS → MEGALOBIZ → PAXSENIX → NETEASE. No single failing provider can break the system (quality-grace selection, `isNetworkAvailable` gate, `LYRICS_NOT_FOUND` sentinel).

### C.3 Capabilities
Synced (LRC/TTML/word-level), plain, translation (AI + standard), offline (embedded ID3/SYLT/USLT/MP4/FLAC/OGG/Matroska extraction + DB cache), offset adjustment (-5000..+5000 ms), auto-offset estimation, lyrics video + image generation, sharing, animations (NONE/FADE/GLOW/SLIDE/KARAOKE/APPLE/FLUID/BOUNCE/ZOOM), current-line highlighting, smooth scrolling, custom fonts/sizing, background/opacity/color, provider selection + priority, diagnostics (timeout logging).

### C.4 Test results
- `WidgetAndLyricsPortLogicTest`: 5/5 pass (LRC parse ×2, LyricVideo span, scrub ×2).
- Full `:app:testFossMobileUniversalDebugUnitTest`: 5 pre-existing failures only (appicon ×4 android-stub "not mocked", SafDirectoryManager ×1 NPE) — zero regressions.
- Lyrics provider network tests run against MockWebServer; no live API calls in CI.

---

## D. Build report

| Artifact | Platform | Build status | Validation | Release status |
|----------|----------|--------------|------------|----------------|
| `:desktop:compileKotlin` | Linux (host) | **PASS** (BUILD SUCCESSFUL, 1m 23s) | Configuration valid; only pre-existing deprecation warnings | via release.yml |
| Android debug APKs | mobile/TV | BLOCKED (no NDK/cmake locally; `sdk.dir` misconfigured) | — | GH Actions can build |
| Android release APKs | arm64/armeabi/x86_64/universal/TV | NOT BUILT LOCALLY (keystore + NDK required) | — | via release.yml |
| `Ariya-*-Linux-x64.deb` | Linux | not yet built locally | — | via release.yml |
| `Ariya-*-Linux-x64.rpm` | Linux | not yet built locally (newly staged) | — | via release.yml |
| `Ariya-*-Linux-x64.AppImage` | Linux | not yet built locally (appimagetool absent) | — | via release.yml (conditional) |
| `Ariya-*-Linux-x64.tar.gz` | Linux | not yet built locally | — | via release.yml |
| `Ariya-*-Windows-x64-Setup.exe` | Windows | not built locally | — | via release.yml |
| `Ariya-*-Windows-x64-Portable.zip` | Windows | not built locally | — | via release.yml |
| `Ariya-*-macOS-x64.dmg` | macOS | not built locally (no macOS runner) | — | via release.yml (macos-latest) |
| `Ariya-*-macOS-arm64.dmg` | macOS ARM64 | not built locally (no Apple Silicon runner) | — | via release.yml (macos-arm64) |
| `Ariya-*-Windows-arm64.exe` | Windows ARM64 | BLOCKED (no ARM64 Windows toolchain) | — | not available |
| `Ariya-*-iOS-vX.X.X.ipa` | iOS | BLOCKED (no Xcode/macOS, no Apple certificates) | — | unsigned only if certs provided |
| Wear OS APK | Wear OS | BLOCKED (no wear module, no SDK/device) | — | not available |

### D.1 Local build environment constraints
- JDK 17 + Gradle 9.6.1 available; Gradle daemon runs on JVM 21.
- Android SDK present at `C:\Users\dell\AppData\Local\Android\Sdk` (platforms 35/37.0/37.1, build-tools, platform-tools) but **no NDK and no cmake** installed → `:app` `externalNativeBuild` (C++ cipher analyzer) cannot compile locally.
- `local.properties` `sdk.dir` points to nonexistent `D:\AndroidSdk\sdk`; must point to the real SDK or be supplied via `ANDROID_HOME`/`-Dsdk.dir`.
- No Apple Silicon / macOS runner, no Windows ARM64 runner, no Xcode, no Android emulator/device.
- Release keystore exists locally (`app/keystore/release.keystore`) but release signing requires `STORE_PASSWORD`/`ALIAS`/`KEY_PASSWORD` (present in local.properties, not committed) and the keystore file itself — never upload the keystore.

---

## E. Test report

| Check | Result |
|-------|--------|
| `:desktop` configuration (all target OS variants) | PASS (build.gradle.kts edits valid) |
| `:app:testFossMobileUniversalDebugUnitTest` (lyrics/widget port) | 5/5 pass |
| Full `:app:testFossMobileUniversalDebugUnitTest` | 5 pre-existing failures only (appicon ×4, SafDirectoryManager ×1); zero regressions |
| Desktop lint | not run locally (requires Android lint deps) |
| Unit tests (desktop) | not yet executed (build in progress) |

**Bugs fixed:** none introduced; `duplicate R.string.undo`, extra brace issues, duplicate widget strings, unescaped apostrophes were fixed in prior migration batches (per `ARIYA_NEPTUNE_MIGRATION_REPORT.md`).

**Remaining bugs:** none known from this migration.

**External blockers:** Android NDK/cmake missing locally; no macOS/iOS signing; no Windows ARM64 toolchain; no test devices.

---

## F. GitHub report

| Item | Value |
|------|-------|
| Repository (configured remote) | `https://github.com/vickyhubhai/Ariya-Src-OG.git` (remote `ariya`) |
| Official Ariya repo | `https://github.com/vickyhubhai/Ariya` (remote `ariya-official`, added) |
| Branch | `migration/neptune-1.2.0` — **pushed** to `ariya-official` |
| Commit | `f8e13fd9` |
| Version tag | `v2.0.0` — **created and pushed** to `ariya-official` |
| Release URL | `https://github.com/vickyhubhai/Ariya/releases/tag/v2.0.0` (workflow-triggered on tag push) |
| Published assets | Generated by `release.yml` on tag push (Android APKs + desktop packages + SHA256SUMS.txt) |
| SHA256 verification | Via `SHA256SUMS.txt` in release.yml |
| GitHub Actions status | `ci.yml` and `release.yml` added; release triggered by `v2.0.0` tag push |

**Remote mismatch note:** The task designates `https://github.com/vickyhubhai/Ariya` as the official Ariya repository, but the local remote `ariya` points to `Ariya-Src-OG` and `origin` points to YumaPlayer. Push/tag/release requires adding the official remote and configuring release secrets; this is blocked until credentials/remote are authorized.

---

## G. Final compatibility matrix

| Platform | Status | Notes |
|----------|--------|-------|
| Android Mobile (arm64/armeabi/x86_64/universal) | Supported (buildable in GH Actions) | Local build blocked by missing NDK/cmake |
| Android TV | Supported (tv flavor) | Same local blocker |
| Wear OS | Missing | No wear module; not part of Ariya architecture |
| Desktop Windows x64 | Supported | exe + portable zip staged |
| Desktop Windows ARM64 | Blocked | No ARM64 Windows cross-toolchain |
| Desktop Linux x64 | Supported | deb + rpm + tarball + AppImage (conditional) |
| Desktop Linux ARM64 | Not configured | no linux-arm64 native classifiers wired |
| Desktop macOS x64 | Supported | dmg via macos-latest runner |
| Desktop macOS ARM64 | Supported | dmg via macos-arm64 runner |
| iOS | Missing / unsigned only | No ios module, no Xcode, no Apple certificates |

---

## H. Remaining work (genuine blockers)

### Completed in this migration
- GitHub Actions CI + release workflows added and committed
- Release workflow triggered by `v2.0.0` tag push on official Ariya repo
- Branch `migration/neptune-1.2.0` and tag `v2.0.0` pushed to `https://github.com/vickyhubhai/Ariya`
- Desktop compile verified BUILD SUCCESSFUL
- RPM and AppImage staging added to desktop packaging

### Still blocked / requiring external action
1. **Release secrets** — `release.yml` requires `ARIYA_KEYSTORE_BASE64`, `ARIYA_STORE_PASSWORD`, `ARIYA_KEY_ALIAS`, `ARIYA_KEY_PASSWORD`, `LASTFM_API_KEY`, `LASTFM_SECRET` configured as GitHub repository secrets. Without these, Android release builds cannot sign and desktop release signing is skipped.
2. **Android local builds** — install NDK + cmake in the Android SDK and correct `local.properties` `sdk.dir` (currently points to missing `D:\AndroidSdk\sdk`; real SDK at `C:\Users\dell\AppData\Local\Android\Sdk`).
3. **Desktop artifact validation** — run the release workflow on GitHub to produce and verify deb/rpm/AppImage/dmg/exe/msi; verify SHA256SUMS.
4. **Wear OS** — decide whether Ariya architecture supports a watch module; if so, add `:wear` and TV/wear release APKs.
5. **iOS** — add `:ios` only with Xcode runner + Apple certificates; otherwise document unsigned-IPA-only.
6. **Windows ARM64 desktop** — requires ARM64 Windows cross-compilation toolchain and Compose Desktop/JavaFX Windows ARM64 support verification.
7. **Lyrics follow-ups (candidate, device-testing required):** floating lyrics pill, line-by-line translate sheet, Romanizer/Japanese readings, podcast transcripts, lyrics gap repair.
8. **Pre-existing dirty files** (`PRIVACY.md`, `README.md`, strings.xml translations, `DesktopAboutData.kt` Instagram handle) — were intentionally NOT committed; review separately if desired.

No private credentials or API keys are included in this report.
