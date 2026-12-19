# Ariya — Codebase Overview

> Structured analysis of the workspace at `D:\FlutterProjects\Playstore`, generated 2026-12-11.
> Root Gradle project name is **`Ariya`** (`settings.gradle.kts:48`). Despite the folder name
> `Playstore`, this is **not a Flutter project** — there is no `pubspec.yaml` and no Dart code
> in the included build. It is a Kotlin/JVM monorepo: a native Android app plus a Compose
> Desktop app, sharing concepts but implemented as two largely independent stacks.

---

## 1. High-Level Architectural Summary

Ariya is a hybrid music client (GPL-3.0): Spotify-style discovery/UI, YouTube Music as the
primary streaming catalogue, lossless FLAC via Qobuz/addon resolvers, local-file playback,
synchronized lyrics, and optional Spotify/Last.fm/Canvas/Shazam integrations. It evolved
from ArchiveTune/Metrolist/SimpMusic, through YumaPlayer, absorbing features audited from
OpenTune and LastWave-Native (see §8).

The build is a **31-module Gradle build** (`settings.gradle.kts`), organized as two stacks
under one root build:

| Stack | Entry modules | Dependency shape |
|---|---|---|
| **Android** (primary) | `:app` (applicationId `com.ariya.music`, v1.6.0/code 18) | `:app` is the composition root and depends on 26 project modules. Everything else is a library it consumes. |
| **Desktop** (parallel reimplementation) | `:desktop` → `:ariya` (UI) → `:shared` (data/playback) | Self-contained Kotlin Multiplatform/JVM + Compose Desktop stack. `:app` does **not** depend on it and vice versa. |

**Stated vs. actual architecture.** `docs/architecture/ARCHITECTURE.md` prescribes Clean
Architecture + Unidirectional Data Flow (UI → UseCase → Repository interface → Data), with
strict neighbor-only communication. In practice the Android app is a large `:app` monolith
(1,294 Kotlin files under the legacy package `moe.rukamori.archivetune`): domain logic,
ViewModels, repositories, and playback orchestration are colocated in `:app`, and many
features call provider singletons directly (e.g. `YouTube.*`, `Spotify.*`, `LastFM.*` —
initialized in `App.kt`). Layering is therefore *conventional, not enforced by modules*:
there are no `:feature:*`, `:core:model`, or `:data` modules (explicitly reserved names,
`docs/architecture/MODULES.md` §6). The module system mainly isolates *external providers,
persistence, design system, and DSP* from the app.

**Integration pattern.** Almost every external service is a pure-JVM Kotlin module exposing
an `object`/facade with `suspend` functions, adapted into `:app` by thin wrappers, wired in
`App.kt` (startup init) and `di/AppModule.kt` (Hilt). App-defined seam interfaces are:
`LyricsProvider` (`:app`, one wrapper per lyrics module), `CipherEngine`/`CipherBridge`
(`:cipher-api`), `MusicBackend`/`YouTube` facade (`:core:innertube`),
`AudioDeck`/`DeckController`/`AnalysisStore` (`:core:audio-dsp`, implemented in `:app`),
and `FlacConfig`/`FlacKvStore`/`AddonConfigStore` (`:flaccore`/`:addons`, implemented in `:app`).

---

## 2. Directory Structure Map

### 2.1 Included in the root build (31 Gradle modules + 2 build inputs)

```
Playstore/                              <- Ariya root build (settings.gradle.kts)
├── app/                                <- :app  Android application (composition root)
│   ├── src/main/kotlin/moe/rukamori/archivetune/   (legacy package name, 50+ packages)
│   ├── src/main/cpp/                   <- CMake native audio/FLAC support
│   ├── src/{gms,foss,tv,debug,test}/   <- flavor source sets (Cast/Play-Update vs stubs)
│   └── schemas/                        <- Room schema location is in :database
├── designsystem/                       <- :designsystem  Android Compose UI kit (YDS/Yuma)
├── database/                           <- :database  Room persistence (v39, song.db)
│   └── schemas/.../InternalDatabase/   <- exported schemas 1..39 (gaps = auto-migrations)
├── core/                               <- :core  tiny shared JVM utils; api-> :core:innertube
│   ├── innertube/                      <- :core:innertube  YouTube Music InnerTube client
│   └── audio-dsp/                      <- :core:audio-dsp  Media3 DSP, EQ, crossfade/automix
├── lyrics/                             <- 11 pure-JVM lyrics provider modules (see §4.4)
│   ├── kugou/ lrclib/ simpmusic/ betterlyrics/ unison/ youlyplus/
│   └── lrc-red/ genius/ bini/ megalobiz/ paxsenix/
├── jiosaavn/                           <- :jiosaavn  JioSaavn catalogue + stream resolution
├── lastfm/                             <- :lastfm  Last.fm/Libre.fm scrobbling
├── canvas/                             <- :canvas  animated artwork (Spotify/Apple/Tidal/BL)
├── shazamkit/                          <- :shazamkit  audio fingerprint recognition client
├── spotifycore/                        <- :spotifycore  Spotify GraphQL/REST/spclient client
├── flaccore/                           <- :flaccore  lossless FLAC resolution (QBDLX+Mono)
├── cipher-api/                         <- :cipher-api  CipherEngine contract + CipherBridge
├── morideobfuscator/                   <- :morideobfuscator  Rhino player-JS cipher (JVM)
├── morideobfuscator-quickjs/           <- :morideobfuscator-quickjs  QuickJS cipher (Android)
├── moriextractor/                      <- :moriextractor  remote extractor backend client
├── addons/                             <- :addons  user JS/HTTP lossless addons (BitChord)
├── shared/                             <- :shared  KMP-JVM desktop data/playback layer
├── ariya/                              <- :ariya  KMP-JVM Compose Multiplatform desktop UI
├── desktop/                            <- :desktop  Compose Desktop executable (MainKt)
│   └── native/                         <- CMake window/analysis native libs
├── buildSrc/                           <- build input: GenerateIconPackTask (not a module)
├── IconPack/                           <- build input: metadata.json + 7 SVGs (not a module)
├── gradle/libs.versions.toml           <- single version catalog for the whole build
├── docs/                               <- contributor/architecture docs (14 .md, see §7)
├── scripts/                            <- release/brand tooling (PowerShell + Python)
└── assets/                             <- logo/screenshots for README & brand scripts
```

Included-build inventory (excluding `build/`, `.gradle/`, `.kotlin/`):
**≈3,261 files — 2,301 `.kt`, 34 `.kts`, 391 `.xml`, 31 native `.cpp/.h`**, plus JSON schemas/resources.

### 2.2 Present in the workspace but NOT compiled by the root build

| Directory | Files | What it is |
|---|---|---|
| `Opentune/` | 2,556 | Independent multiplatform app (own Gradle build + native Swift iOS + TS/Electron web). Migration **reference source**: feature-audited into Ariya; Wear/iOS/Web and its Together endpoints deliberately not ported. |
| `YumaPlayer/` | 2,377 | Predecessor/ancestor of Ariya (own 20-module build, near-subset of Ariya's). Source of `Yuma*` naming/headers persisting in Ariya. |
| `LastWave-Native/` | 1,069 | Independent Android client + C++/Oboe audiophile native layer. Migration **reference source** (player/EQ styles, DSP ideas); license flagged “review per-file”. |
| root `ARIYA_*.md`, `OPENTUNE_FEATURE_AUDIT.md` | 8 | Migration/license/platform/test audit documents (§7). |

These three trees are self-contained clones with their own `.git/`; editing them has no
effect on the Ariya APK/desktop builds. Total workspace ≈9,326 files excluding build/git.

---

## 3. Android Stack — `:app` Internals

Package root: `app/src/main/kotlin/moe/rukamori/archivetune/` (the `com.ariya.music`
applicationId wraps this legacy ArchiveTune package name throughout).

### 3.1 Entry points

| Component | Location | Role |
|---|---|---|
| `App` | `App.kt` (`@HiltAndroidApp`, Coil `SingletonImageLoader.Factory`) | Startup init: BotGuard, PreferenceStore, Together/Nostr, then critical sync — proxy, Cipher (QuickJS default), Canvas, Spotify hash refresher, lyrics engine, YouTube locale, Last.fm |
| `MainActivity` | `MainActivity.kt` (`@AndroidEntryPoint`) | Injects DB/DownloadUtil/SyncUtils, binds `MusicService` via binder, `setContent { YumaApp() }`; handles YouTube/`ariya://` deep links & shares (manifest) |
| `YumaApp` | `YumaApp.kt` | Compose root: NavController, theme/preferences, onboarding gate, `ScaffoldShell` (NavHost + player overlay) |
| Navigation | `ui/navigation/NavigationHost.kt`, `NavigationBuilder/MediaRoutes/SettingsRoutes.kt` | Start = Home/Library; tabs defined in `:designsystem` `Screens.kt`; ~28 settings routes; Spotify-home can replace Home |
| DI | `di/{App,Repository,Network,Dispatchers}Module.kt`, `LyricsHelperEntryPoint.kt` | Hilt: DataStore, Room `MusicDatabase`, Media3 `DatabaseProvider`, `@PlayerCache/@DownloadCache/@CanvasCache` SimpleCaches, FLAC/Monochrome/QBDLX/Addon singletons, OkHttp, repository `@Binds` |

Manifest components: `MusicService` (mediaPlayback FGS), `ExoDownloadService`,
WorkManager `SystemForegroundService` + Media3 `PlatformScheduler`, 2 QS tiles
(music recognition, AOD), 8 Glance widget receivers, Android Auto metadata,
`RestoreBackupFileActivity`, `DebugActivity`, `PoTokenExtractionActivity`, Discord OAuth callback.

### 3.2 Feature/package map (grouped)

| Area | Packages | Responsibility |
|---|---|---|
| UI | `ui/{screens,player,component,menu,scaffold,navigation,main,state,system,svg,utils}` | All Compose screens (29 screen subdirs; 71 ViewModels total, most colocated with features — `ui/PlayerViewModel.kt` holds playback/queue/lyrics state) |
| Playback | `playback/` (+`engine,session,queues,queue,resolvers,recovery,crossfade,crossmix,smart,audio,listeners,host,history,together,discord`) | `MusicService` (`MediaLibraryService`, ~2,000 lines) coordinating subsystem holders; dual-deck ExoPlayer engine; queue orchestration; stream resolvers; SponsorBlock; Together sync; Discord RPC presence |
| Discovery | `home/`, `search/`, `library/`, `artist/` | Non-UI logic (repos/use-cases/VMs) for home, search, library top-mixes, artist blocking/prefetch |
| Spotify mode | `spotify/{auth,library,sync,transfer}` | Spotify home/library/playlists/liked VMs, lazy queue matching, playback resolver, sync & playlist transfer |
| Alt. sources | `podcasts/`, `radio/`, `audiobooks/`, `subsonic/` | Content repositories for non-YouTube catalogues |
| Lyrics | `lyrics/{providers,language,parsing,model}` | `LyricsHelper` orchestration (see §5.3), provider wrappers, LRC/TTML parsing, romanizer/translator, AI translation |
| Lossless/cipher | `lossless/`, `cipher/` | FLAC/QBDLX/Monochrome/addon config + resolvers; `CipherBootstrap` registers QuickJS/Rhino engines |
| Downloads | `download/`, `downloads/` | Media3 downloads + FLAC WorkManager pipeline (§5.4) |
| Local data | `localmedia/`, `storage/`, `backup/` | Local song scanner + embedded lyrics, storage/backup-restore |
| Integrations | `discord/`, `scrobbling/`, `sponsorblock/`, `cast/`, `musicrecognition/`, `recognize/`, `together/`, `ai/`, `aicontentfilter/`, `autoeq/`, `playlistcopy/`, `playlisttags/` | OAuth/RPC presence; Last.fm; segment skipping; GMS Cast (FOSS stubs); Shazam recognition; Nostr Listen-Together; AI translate/filter; AutoEq; playlist copy/tagging |
| Foundation | `repository/`, `data/repository/`, `models/`, `constants/`, `extensions/`, `network/`, `deeplink/`, `utils/` (~50 utils incl. `StreamUrlCache`, PoToken, updater), `di/`, `widget/`, `onboarding/`, `auth/`, `about/`, `appicon/` | Repositories & settings, `MediaMetadata`/`PersistQueue` models, preference keys, connectivity, deep links |

Flavor source sets: `src/gms` (Cast + Play in-app-update, 8 files) vs `src/foss` (3 stub files);
`src/tv` (leanback launcher). Product flavors form a 20-variant matrix:
`distribution(gms|foss) × device(mobile|tv) × abi(universal|arm64|armeabi|x86|x86_64)`;
build types `debug / profile / release` (release is minified/shrunk and, when
`requireReleaseSigning=true`, fails fast without keystore credentials from
`local.properties`/env — never silently debug-signed).

---

## 4. Core Modules and Responsibilities

### 4.1 Android foundation

| Module | Type | Responsibility / key API |
|---|---|---|
| `:core` | kotlin-jvm | Tiny shared code: packed `Lyrics` value class + LRC sentence parser; `levenshteinDistance`, color/palette/image math. `api(:core:innertube)` re-export. |
| `:database` | Android lib | Room `song.db`, **version 39**: facade `MusicDatabase` (transactions, WAL, schema repair, auto-migrations 2→22 + manual 1→2, 33→36, 38→39) over `InternalDatabase`; **21 entities** (Song/Artist/Album/Playlist + maps, Lyrics, Format, Event/history, PlayCount, Tags, `SpotifyMatchEntity`, `TrackAnalysisEntity`, top-mix) + 3 views; **10 DAOs**. Consumed only by `:app`. |
| `:designsystem` | Android lib (Compose) | “Yuma” UI kit: `YumaTheme`/`ArchiveTuneTheme`, YDS tokens, glass/sheet/chip/slider/switch components, settings preference components, lyric rendering engine (`YumaLyricsLayoutEngine`, karaoke word-sweep), `Screens` (nav tabs), haptics, shimmer. No persistence/business logic. Consumed by `:app` + `:database`. |
| `:core:audio-dsp` | Android lib | Playback DSP single home: Media3 `AudioProcessor`s (`CustomEqualizerAudioProcessor` 10-band, `DjFilterAudioProcessor`, `RemixAudioProcessor`, `PeakLimiter`, biquads/parametric EQ), `AudioTap`/spectrum, automix/crossfade planning (`TransitionPlanner`, `CrossfadeConfig/Constants`, beatmatch tiers), deck interfaces `AudioDeck`/`DeckController`/`AnalysisStore` implemented by `:app`'s engine. |

### 4.2 Streaming backends

| Module | Responsibility / key API |
|---|---|
| `:core:innertube` | Primary backend. Ktor InnerTube transport to `music.youtube.com/youtubei/v1/*` (+ ReturnYouTubeDislike, rotating SOCKS/HTTP proxy list, DoH). `object YouTube` facade over `SearchClient/BrowseClient/PlayerClient/PlaylistClient`; `MusicBackend` contract; `PlaybackAuthState(cookie, visitorData, dataSyncId, PoTokens)`; page parsers (Home/Search/Artist/Album/Playlist/Library/Charts/Related/Next); playlist mutations; stripped local NewPipeExtractor 0.26.3. |
| `:spotifycore` | Spotify mirror for browsing/sync/import: REST `api.spotify.com/v1`, GraphQL `api-partner.spotify.com/pathfinder` (persisted-query SHA-256 hashes discovered from the web-player bundle, live-refreshed), spclient; auth via login5/client-token/TOTP/hashcash. `object Spotify` (search, playlists CRUD, liked, top/recent, recommendations, home). |
| `:jiosaavn` | Alternative source: JioSaavn search → strict recording match (title/artist/±5s) → DES-decrypt `encrypted_media_url` → `*.saavncdn.com` stream (320 kbps rewrite gated on API flag). Used in the playback fallback chain. |
| `:canvas` | Animated artwork resolution: `ArchiveTuneCanvas.getBySongArtist/AlbumId` across BetterLyrics artwork host, Spotify canvaz-cache, Apple Music (JWT scraped from music.apple.com), Tidal; source selection, identity matching, 60 s cache, 20 s/provider timeout. |
| `:lastfm` | Scrobbling/metadata: `object LastFM` — token/session auth (MD5 `api_sig`), `updateNowPlaying`/`scrobble` to Last.fm/Libre.fm/custom endpoint. |
| `:shazamkit` | Recognition: 16 kHz FFT-peak fingerprint generator (`ShazamSignatureGenerator.feedPcm16Mono`) + queued client (2 concurrent, retries/backoff, cache) posting to `amp.shazam.com`; returns title/artist/ISRC/YouTube/Spotify links. |

### 4.3 Low-level stream engines (YouTube deobfuscation & extraction)

| Module | Responsibility |
|---|---|
| `:cipher-api` | Contract only: `CipherEngine { signatureTimestamp, resolveStreamUrl, transformN }` + `CipherBridge` registry, default **QUICKJS** with automatic fallback to **RHINO** on failure. |
| `:morideobfuscator-quickjs` | Android QuickJS engine: executes the YouTube player-JS decipher plan on a dedicated worker thread. |
| `:morideobfuscator` | JVM Rhino engine: downloads `/s/player/{id}/player_es6…/base.js`, compiles signature/`n` transform plan, caches artifact (`active_player.json`). Also supplies the player-script provider to QuickJS. |
| `:moriextractor` | Remote fallback: `StreamingExtractionManager` → `GET extractor.koiiverse.cloud/api/extract` (Bearer) returning a proxy-playable URL, forwarding the app's PoToken/cookies/GVS token. |

### 4.4 Lyrics providers (11 modules + 3 app-only)

Each module is a pure-JVM client (`suspend getLyrics/getAllLyrics`); **none** implements
`LyricsProvider` — that interface lives in `:app`, with one wrapper per module. Final
fallback order in `LyricsHelper.kt` (`baseProviders`):
BetterLyrics → YouLyPlus → LRCLIB → KuGou → SimpMusic → Unison → LrcRed → Bini →
Genius → Megalobiz → Paxsenix (Bearer API key required) → NetEase (app-only) →
YouTube subtitles → YouTube. Order is user-configurable (`PreferredLyricsProvider`) and
gated per-provider by DataStore enable keys.

| Module | Source | Notes |
|---|---|---|
| `:lyrics:betterlyrics` | `lyrics-api.boidu.dev` (Kugou/QQ mirrors) | Raw TTML; TTML/QRC parsers; requires injected HttpClient |
| `:lyrics:youlyplus` | 5 mirrors (binimum/prjktla/atomix/vercel) | TTML v1 → v2 fallback |
| `:lyrics:lrclib` | `lrclib.net/api/search` | Synced preferred, ±2 s match; depends on `:core` for Levenshtein |
| `:lyrics:kugou` | KuGou mobile search + lyrics download | Base64 LRC, ±8 s tolerance, traditional-Chinese variant |
| `:lyrics:simpmusic` | `api-lyrics.simpmusic.org/v1/{videoId}` | Keyed by videoId |
| `:lyrics:unison` | `unison.boidu.dev` | By videoId or title metadata, cached ids |
| `:lyrics:lrc-red` | `lrc.red` search → Apple TTML by ISRC | Strict title/artist/version/±3 s match |
| `:lyrics:bini` | `lyrics-api.binimum.org` → `lrc.red` TTML | Two-hop |
| `:lyrics:genius` | `genius.com` search + page scrape (jsoup) | Plain text, last resort |
| `:lyrics:megalobiz` | `megalobiz.com` search/download scrape (jsoup) | Community LRC |
| `:lyrics:paxsenix` | `api.paxsenix.org` (Musixmatch/Spotify/LRCGET) | **Bearer user API key required**; gated in app settings |

### 4.5 Lossless FLAC & addons

| Module | Responsibility |
|---|---|
| `:flaccore` | `FlacStreamRegistry.resolve(query, quality)` races providers: **QBDLX** (Qobuz `getFileUrl`, per-token signed requests, rotating credential pool, dead-token eviction) and **Monochrome** (`tracks.monochrome.st` + user relays, FLAC probing). App implements `FlacConfig`/`FlacKvStore`/`MonochromeConfig`; matching via `TrackMatcher`. |
| `:addons` | User BitChord addons: JS modules run in QuickJS with host fetch, or plain HTTP addons, discovered from user repository URLs. `AddonManager.getResolvers()` is injected into `FlacStreamRegistry` as dynamic resolvers, so addons compete with QBDLX/Monochrome. |

### 4.6 Desktop stack (independent reimplementation)

| Module | Type | Responsibility |
|---|---|---|
| `:shared` | KMP, JVM target only (JVM 17) | Non-UI desktop layer (legacy `com.music.bitchord` packages): own YouTube catalogue (`YtMusicRepository`), InnerTubeX + stream resolvers + PoToken generator, lyrics providers/parsers, Spotify import, Canvas data, queue/transition/automix rules (`QueueBuilder`, `TransitionPlanner`), Listen-Together models, Discord RPC (Kizzy). Android intentionally excluded — `:app` builds its own equivalents. |
| `:ariya` | KMP-JVM + Compose Multiplatform UI | Desktop UI fork: player/queue/lyrics panels, Home/Explore/Library/Search screens, glass theme, `AppUi`/`PlayerHost` host interfaces implemented by `:desktop`. |
| `:desktop` | JVM app, Compose Desktop 1.10.3 | Executable: `MainKt` installs `DesktopPlayerHost`/`DesktopAppUiHost`, cookie/visibility services, JavaFX-WebView PoToken flow, presence/Discord; audio engine via FFmpeg/JavaCPP + custom processors; persistence (SQLite JDBC browser cookies, secret store); native EXE/MSI (Win), DMG/PKG (macOS), DEB/RPM (Linux) packaging; MPRIS on Linux. Consumes no other Ariya module and is consumed by none. |

### 4.7 Build inputs (not modules)

- `buildSrc/` — `GenerateIconPackTask` (Batik SVG rasterizer): turns `IconPack/metadata.json` + SVGs into per-variant res/assets/manifest icon-pack entries (wired in `app/build.gradle.kts`). Deleting `IconPack/` breaks the `:app` build.
- `scripts/` — brand-asset generation/verification and release-manifest hashing (`SHA256SUMS.txt`); standalone PowerShell/Python, not in Gradle.

---

## 5. Primary Data Flow & Execution Logic

### 5.1 Startup (Android)

```text
App (@HiltAndroidApp)
 ├─ Coil ImageLoader, PreferenceStore, Together/Nostr client
 ├─ YouTube.authState/locale/cookie/PoToken/proxy  <- settings
 ├─ CipherBootstrap: register QuickJS (default) + Rhino -> CipherBridge
 ├─ Spotify: logger + hash refresher (spotify_gql_hashes.json cache)
 ├─ Canvas.initialize(BuildConfig tokens)  (+ Spotify token provider)
 ├─ Lyrics engine init (KuGou zh-TW flag, Paxsenix key gate)
 └─ LastFM.initialize(BuildConfig key/secret)
MainActivity -> bindService(MusicService) -> PlayerConnection -> setContent { YumaApp }
```

Secrets (`LASTFM_*`, `CANVAS_*`, `EXTRACTOR_BEARER`, `TOGETHER_BEARER_TOKEN`, Discord id)
are injected at build time from `local.properties`/env into `BuildConfig` — none hardcoded.

### 5.2 Catalogue / search / library flow (UDF-style, per-feature)

```mermaid
flowchart LR
  UI[Compose screen] --> VM[ViewModel: StateFlow UiState]
  VM --> SRC{Provider}
  SRC --> YT[YouTube facade\n:core:innertube]
  SRC --> SP[Spotify.*\n:spotifycore]
  SRC --> JS[JioSaavn / local scan / Subsonic / podcasts]
  YT --> DTO[Page DTOs]
  SP --> DTO
  JS --> DTO
  DTO --> MAP[Map to MediaMetadata / domain models]
  MAP --> ROOM[(Room :database)] -. cache .-> VM
  MAP --> VM
```

ViewModels expose `StateFlow` UI state; repositories merge remote pages with Room-cached
entities (songs/albums/playlists/lyrics/history/stats/tags), deduplicate across scripts/
sources, and support continuation paging and cancellation. Spotify queues match lazily:
initial window = 5 before + selected + 10 after; forward batches of 20 (fetching 50-entry
source pages when exhausted); backward batches over the already-loaded prefix only
(`SpotifyLazyTrackMatcher`, mutex-serialized, generation-guarded against reset races).

### 5.3 Playback flow (the critical path)

```mermaid
flowchart TD
  Q[Queue impl: YouTube / Local / Spotify / List] --> ORCH[QueuePlayOrchestrator\nshuffle, persist, automix, blocked-artist eviction]
  ORCH --> SVC[MusicService\nMediaLibraryService + session]
  SVC --> ENG[PlayerEngineHolder\nDualPlayerEngine: ExoDeck A/B atomic role swap]
  ENG --> RES{Stream resolver ladder}
  RES --> FLAC[:flaccore registry\nQBDLX / Monochrome / Addons]
  RES --> YTYT[InnerTube player\n+ CipherBridge transformN/signature]
  RES --> JS2[JioSaavn resolve]
  RES --> LOCAL[Local file / SAF]
  RES --> EXT[moriextractor remote fallback]
  RES --> CACHE[StreamUrlCache\nmediaId -> url/itag/expiry/authFingerprint]
  ENG --> DSP[:core:audio-dsp processors\nEQ, DJ filter, remix, limiter, loudness]
  DSP --> OUT[(ExoPlayer -> device / Cast / USB-DAC)]
  ENG -. N+1 prefetch .-> RES
  ENG -. crossfade .-> PLAN[TransitionPlanner: BPM/energy/cue analysis]
```

Key mechanics:

- **Service/connection:** `MusicService` is a thin coordinator delegating to
  `ServiceAudioPolicyHolder` (focus/EQ/routing), `PlayerEngineHolder` (decks/caches/
  renderers), `ServiceSessionHolder` (MediaLibrarySession/notification/Android Auto),
  and `ServiceConfigCollector` (prefs/Together state). UI talks to it through a direct
  binder (`MusicServiceBinding` → `PlayerConnection`), which also builds a MediaController
  from the session token; Cast is wrapped GMS-only.
- **Dual-deck crossfade/automix:** two independent ExoPlayers with atomic role swapping;
  `TransitionPlanner` (in `:core:audio-dsp`) plans outro/intro cues, BPM/energy tiers and
  the 0.45–0.55 bass-swap window; DSP chains (10-band EQ, DJ sweep, remix FX, peak limiter,
  EBU-R128-style loudness) are inserted as Media3 `AudioProcessor`s in the renderer factory.
  Stall recovery degrades crossfade to a hard cut and revives streams on reconnect.
- **Resolution ladder:** lossless registry first (when enabled/matched), else InnerTube
  player response deobfuscated by CipherBridge (QuickJS → Rhino fallback), else remote
  extractor, JioSaavn, then local file. URLs are cached in `StreamUrlCache` keyed by
  `mediaId` + auth fingerprint (60 s expiry margin), shared by playback and N+1 prefetch.
  SponsorBlock segments are skipped by the service's playback listeners; history,
  Last.fm scrobbling, Discord presence, and Together clock-sync are service-side observers.
- **Together (Listen Together):** Nostr relays carry room state; `ServiceTogetherCoordinator`
  applies host/guest control and playback-position correction.

### 5.4 Lyrics flow

`LyricsHelper` walks the ordered provider list (§4.4), skipping disabled providers,
normalizing titles/durations to prevent duplicates, and stopping at the first accepted
result (synced preferred where available). Parsing handles LRC, TTML, and QRC; results are
cached in Room (`LyricsEntity`) and preloaded for upcoming queue items. Display uses the
`:designsystem` lyric engine (original + romanization + translation tiers, karaoke sweep),
with on-the-fly AI translation in `:app`.

### 5.5 Download flow

- **YouTube/general:** Media3 `DownloadManager` (`DownloadUtil`, parallel + retry) served
  by `ExoDownloadService` with `PlatformScheduler` for constrained re-downloads.
- **FLAC:** `FlacDownloader` enqueues `FlacDownloadWorker` (WorkManager `CoroutineWorker`)
  → `FlacTransferEngine` streams the resolved FLAC → MP4-container remux/tag-writing →
  user-chosen SAF location. A periodic `UpdateCheckWorker` (FOSS flavor/updater-enabled only)
  checks for releases.

### 5.6 Desktop flow

`desktop/Main.kt` installs the `:ariya` host interfaces (`DesktopPlayerHost`,
`DesktopAppUiHost`), initializes `:shared`'s `InnerTubeXResolver` (PoToken minted through a
JavaFX WebView), presence/Discord services, then opens the Compose Desktop window
(`AriyaDesktopApp`). All catalogue/playback/lyrics logic runs through `:shared`'s own
implementations (YtMusicRepository, StreamResolver, `NativeAnalysisLibrary` built from
native CMake + `:app`'s analyzer sources) — it does not reuse the Android modules.

---

## 6. Key Technologies & Dependencies

Single version catalog: `gradle/libs.versions.toml`. Toolchain: **Gradle 9.6.1, AGP 9.2.1,
Kotlin 2.4.0, JDK/JVM 21** (desktop/shared JVM targets 17 in places), **compile/target SDK 37,
minSdk 26**, core-library desugaring enabled.

| Concern | Choice (version) |
|---|---|
| UI | Jetpack Compose 1.12.0-beta02 + Material3 1.5.0-alpha23; Compose Multiplatform/Desktop 1.10.3 (desktop only); Navigation-Compose 2.9.8; Haze blur 2.0.1; Lottie, Shimmer, SquigglySlider, Reorderable, Palette (Monet), Coil 3.5.0 (OkHttp/GIF) |
| Playback | Media3 1.10.1 (ExoPlayer, HLS, Session, UI-Compose, OkHttp datasource; Cast/MediaRouter GMS-only); Kopus 1.6.1.3 (Opus), native FLAC via CMake in `:app` |
| Persistence/settings | Room 2.8.4 (KSP, schema export), DataStore Preferences 1.2.1, WorkManager 2.11.2, Glance widgets |
| DI/lifecycle | Hilt 2.60 + KSP 2.3.9, Lifecycle/ViewModel 2.11.0 |
| Networking | Ktor client 3.5.1 (OkHttp/CIO/WebSockets/content-negotiation) for JVM modules; OkHttp 5.4.0 (app/FLAC); kotlinx-serialization & coroutines 1.11.0; Jsoup 1.22.2; re2j; Brotli; Markwon (Markdown) |
| YouTube extraction | NewPipeExtractor 0.26.3 (JitPack, stripped), Rhino 1.9.1 engine, QuickJS-KT 1.0.15, protobuf-javalite |
| Security | Credentials in `BuildConfig` from `local.properties`/env; Spotify session vault uses Android Keystore **AES/GCM** (`javax.crypto`, `SpotifySessionVault.kt`) — note: the README's “Google Tink” claim has no corresponding dependency in the catalog |
| Desktop-only | JavaFX 21 (PoToken WebView/media), FFmpeg/JavaCPP 7.1.1, GraalVM Polyglot JS 24.1.2, SQLite JDBC (browser cookies), JNA (DPAPI), D-Bus Java (MPRIS) |
| Testing | JUnit 4, MockK, Turbine, kotlinx-coroutines-test, MockWebServer; **203 test `.kt` files** in included modules (`:app` 121, `:desktop` 69, innertube 5, lyrics 5 singles, designsystem 2, audio-dsp 1); no `androidTest` source set despite the instrumentation runner config |

Repositories: Google + Maven Central, with JitPack restricted to
`com.github.therealbush`, `com.github.TeamNewPipe`, `com.github.MetrolistGroup.innertubex`
(exclusive content); `FAIL_ON_PROJECT_REPOS` enforced.

---

## 7. Documentation & Audit Trail

- `docs/` — Ariya contributor docs: `architecture/{ARCHITECTURE,MODULES,DECISIONS,EDGE_CASES,LEGACY_WARNING}`,
  `development/{YUMA_RULES,CODING_STANDARD,DEVELOPMENT_GUIDE,PLAYLIST_COPY,TECHSTACK}`,
  `design/{YDS,YDS_ru,COMPONENT_GUIDE}`. **Partially stale**: MODULES.md still says 20 modules
  and Room v36/v38 (actual: 31 modules, v39), and its dependency matrix forbids the
  `:database → :designsystem` edge that now exists. `detekt.yml` + `lint.xml` configure static analysis.
- Root audits — `ARIYA_MIGRATION_SUMMARY.md` / `ARIYA_MIGRATION_AUDIT.md` (OpenTune +
  LastWave-Native + Backup → Ariya feature integration, claimed COMPLETE),
  `OPENTUNE_FEATURE_AUDIT.md` (per-feature matrix; Wear/iOS/Web not ported),
  `ARIYA_API_INVENTORY.md` (wired API/provider map, summarized in §4),
  `ARIYA_DESKTOP_MIGRATION.md` (Ariya's own `:desktop` retained over OpenTune desktop),
  `ARIYA_LICENSE_AUDIT.md` (GPL-3.0 compatible for OpenTune; LastWave per-file review),
  `ARIYA_PLATFORM_SUPPORT.md` (Android mobile/TV + desktop; no Wear/iOS/Web),
  `ARIYA_TEST_REPORT.md` (compile verified, tests inventoried but not executed).

## 8. Provenance in One Paragraph

Ariya = ArchiveTune rebuild (Metrolist/SimpMusic foundations) → renamed/rebuilt as
**YumaPlayer** (the `moe.rukamori.archivetune` package, `Yuma*` UI, and `ar`/`YumaApp`
names survive everywhere) → rebranded **Ariya**, absorbing audited features from the
in-tree **OpenTune** and **LastWave-Native** reference clones (Quick Picks, glass player,
lyrics tiers, FLAC pipeline, recognition, Together, desktop). Those clones are evidence,
not dependencies: the shipping build is the 31 modules in §2.1.
