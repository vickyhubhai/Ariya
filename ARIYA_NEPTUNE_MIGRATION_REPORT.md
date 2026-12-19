# Ariya ↔ NepTune/OpenTune Migration Report (v1.1.0 / v1.2.0 batch)

**Date:** 2026-12-12
**Source:** `D:\FlutterProjects\Playstore\Opentune` (tags to `v1.2.0`, HEAD `43dd2e7`)
**Target:** `D:\FlutterProjects\Playstore` (Ariya root; nested clones excluded)
**Prior passes:** `OPENTUNE_FEATURE_AUDIT.md`, `ARIYA_MIGRATION_SUMMARY.md`, `CODEBASE_OVERVIEW.md`, `OPENTUNE_TO_ARIYA_MIGRATION_REPORT.md` (addon-protocol backport + ringtone, v1.6.0)

Rules honoured: Ariya architecture/UI/branding/package (`com.ariya.music`) preserved; all ports additive; no OpenTune branding in the app (one pre-existing internal filename `OpenTuneAudioPipelineSheet.kt` from an earlier pass was left untouched to avoid churn — it is not user-visible).

## 1. Versions

| | Before | After |
|---|---|---|
| Ariya versionName | 1.6.0 | **1.7.0** (minor bump per task rules — not blindly NepTune's number); second batch (§14) → **1.8.0**; third batch (§15) → **1.9.0** |
| Ariya versionCode | 18 | **19** (never reused); second batch → **20**; third batch → **21** |
| OpenTune/NepTune analysed | tags `v1.1.0`…`v1.2.0` present in source | — |

## 2. Lyrics share — image & video

- **Image: already present** in Ariya (`LyricsShareDialog`/`LyricsShareImageDialog` with studio options, palette glass style, text+image choice dialog) — verified, kept as-is.
- **Video: ported.** OpenTune's `ui/share/LyricVideo.kt` (447 ln, pure-Canvas timed/word karaoke renderer with ambient cover colours) and `LyricVideoEncoder.kt` (429 ln, MediaCodec/MediaMuxer + EGL surface + optional AAC audio mux) adapted into `ui/component/lyrics/LyricVideo.kt` + `LyricVideoEncoder.kt` (package/log adaptation only; one quad-array typo caught and fixed during port). New `LyricsVideoDialog.kt`: live frame preview loop, Story/Card layout toggle, Ariya-logo toggle, include-song toggle, Save-to-`Movies/Ariya` + native share via existing FileProvider. Wired as third option in `LyricsShareChoiceDialog`; timed lines built from Ariya's synced `LyricsEntry` list matched to the user's selection (word timing carried where present; background vocals excluded). Audio included when the song is readable as a file/content URI (local songs); otherwise silent with an explanatory toast — same graceful degradation as the source. Animated-cover (Spotify Canvas) backdrops are not wired (ambient path used, as supported by the source renderer).
- Renderer bugs forced by adaptation, fixed: nested-enum `Layout` shadowing in `LyricVideo.build()`; `MediaExtractor.setDataSource(Context, Uri)` replaced with a managed `FileDescriptor` path.

## 3. Signal Path

**Already implemented but unreachable.** Ariya had `AudioSignalPathState` (live source→decoder→resampler→DSP→output model built in `MusicService` from the real pipeline) and a full `AudioSignalPathOverlay`, but zero call sites. Wired it: new "Signal path" row in the player settings menu (`SettingsMenuContent`, after Equalizer) → `AudioSignalPathOverlay` collecting `service.audioSignalPath`. No fabricated data added — the existing live state is now visible. (OpenTune's DETAILS-vs-pipeline style switch was not ported; Ariya's overlay is the pipeline view.)

## 4. Player Copy Log

**New.** `utils/PlaybackDiagnostics.kt` builds a scrubbed diagnostics snapshot (app version, device/Android, track identity, playback state/position/queue, full signal-path stages, playback error kind) — constructed from state only, so stream URLs/headers/cookies/tokens can never appear; error messages additionally URL-stripped. "Copy log" row in the player settings menu copies to clipboard with a toast (`log_copied`).

## 5. Lyrics APIs & animations

- **APIs at parity or ahead** (verified inventories): Ariya modules kugou, lrclib, simpmusic, betterlyrics, unison, youlyplus, lrc-red (LrcRed+), genius, bini, megalobiz, paxsenix + app providers (NetEase, YouTube, YouTube subtitles/transcripts) + AI translation + line translation + `LyricsCandidatesManager` fallback + DB caching. OpenTune-unique extras (Furigana readings → Ariya has Romanizer; gap repair; podcast transcripts) noted in §10.
- **Animations:** OpenTune styles FLUID/KARAOKE/ZOOM/Minimal map onto Ariya's FLUID/APPLE, KARAOKE, FADE/NONE. Added the one missing preset: **`ZOOM` ("Focus zoom")** — strong active/rest scale contrast with dimmed rest lines (pairs with the existing line-blur toggle), enum value + token preset + picker/preview/label entries + `lyrics_animation_style_zoom` string. Persisted via the existing enum preference (name-based, additive-safe).

## 6. Home-screen widgets (all 8)

OpenTune's RemoteViews system (`NowPlayingWidget` base + `StyledWidgets` + `HubWidgets` + `WidgetArt` + 52 drawables + 8 layouts + 8 info XMLs + `values/widget.xml` styles) ported into Ariya alongside its existing Glance widgets:

- **Glass, Frost, Nightstand, Marquee, Cassette, Pocket Player, Music Hub, Retro TV** — real `AppWidgetProvider`s (`widget/remote/`), each with its OpenTune layout/info/drawables (copied; `widget_open` string rebranded "Tap to open Ariya"; one PNG in `drawable-nodpi`).
- **State plumbing:** `MusicServiceWidgetUpdater.pushState()` now also calls `StyledNowPlayingWidget.refresh(...)` with player/meta/art-file/lyrics; progress ticks drive Pocket lyric lines (`updateLyrics`) and a 5s bar ticker; last state persisted in `ariya_widget_remote` prefs so widgets survive restarts.
- **Actions:** Ariya's existing `WIDGET_PLAY_PAUSE/SKIP_NEXT/SKIP_PREV` service actions reused (play uses foreground-start PendingIntent when paused); new `WIDGET_LIKE` (service `toggleLike()`) and `WIDGET_PLAY_IDS`/`WIDGET_SHUFFLE_LIKED` (Hub row taps → `MediaMetadata.toMediaItem()` queue + play) handled in `MusicService.onStartCommand` after lifecycle delegation.
- **Hub rows** from Ariya Room via the existing Hilt entry point (`historyDao.recentSongs`, `likedSongsByCreateDateAscUnion` — MusicDatabase delegates DAOs directly): Home=recent, Library=shuffle-liked + liked, Radio=artist radios from recent history; tab state persisted; covers fetched via Coil with cache.
- **Pocket lyrics:** current/next synced lines from stored lyrics (LRC parsed service-side), partial-updated on change.
- One new dependency: `com.materialkolor:material-color-utilities:4.1.0` (required by `WidgetArt` HCT tones; pure Kotlin, fetched successfully).

## 7. Playback engine (§4 of task) — status

Already present in Ariya (verified): Automix/Crossmix (tempo/style/stunts settings + `CrossmixDirector`), crossfade + gapless toggle, cipher ladder QuickJS→Rhino→remote extractor, stream URL cache, FLAC racing (QBDLX/Monochrome/add-ons) with this session's earlier protocol hardening, bitrate/sample-rate/depth display via Signal Path. Not ported: OpenTune's InnerTubeX-first failover memory/test-fetch/mid-song quality upgrade and per-network quality ceiling (playback-ladder surgery; cipher fallback covers part — see previous report §7). No bit-perfect claims made.

## 8. Music videos, podcasts, library, recommendations — assessment

- **Music videos/PiP:** Ariya has `isMusicVideo` metadata but no video surface or PiP (verified: no `PlayerView` surface, no `enterPictureInPictureMode`). Porting OpenTune's video path means player-surface lifecycle + PiP + adaptive/FIXED quality settings — major surgery on the player, unverifiable without a device. Not ported (§10).
- **Podcasts:** Ariya present (Apple/iTunes directory in `PodcastsRepository` [verified `DIRECTORY_URL`], subscriptions, speed). ±10s/±30s **buttons** absent from player UI (service seek callbacks exist) — player-controls surgery, not ported (§10). Transcripts: YouTube transcript API exists (lyrics provider); podcast transcript UI absent.
- **Library:** multi-select present in History (and playlist search); bulk ops partial. Smart playlists, daylist/streaks/badges, artist-follow release alerts: absent (verified filename/content scans) — not ported (§10).
- **Recommendations/Replay/Wrapped:** present (`stats`, `recap`, `yearinmusic`, reco home) from prior passes. **ListenBrainz exists** in Ariya (`ListenBrainzManager`, wired in `PlaybackHistoryStore`) — correction to the previous report, which wrongly marked it missing based on a filename scan.

## 9. Connect — not migrated (exact reasons)

OpenTune Connect (`data/connect/`, 10 files) is a bespoke protocol: shared-secret device groups (`ConnectGroup`), `RelayPool` message formats, `PlayMail`/`PlaysSync`/`WatchPairing`, bound to OpenTune's `Together.PlayerConnection` and i18n. Ariya's Together/Nostr implementation is independent (prior audit). A faithful port requires adopting OpenTune's group-secret scheme + relay message formats + pairing UX + a second physical device to verify against — none available here; a local-only fake was explicitly prohibited by the task. Recommended next step if wanted: spec-only adoption decision (which relay conventions Ariya should share), then implement against Ariya's relay layer.

## 10. Not migrated — exact reasons (summary)

| Item | Reason |
|---|---|
| Connect (§9) | OpenTune group-secret/relay protocol; needs adoption decision + 2 devices to verify |
| Music-video playback + PiP + video quality settings | No video surface in Ariya player; major lifecycle surgery, device-unverifiable here |
| DLNA/Chromecast-protocol casting (from prior pass) | `CastUiState` lacks device-list seam; needs renderer to verify (roadmap in prior report) |
| Wear OS app | No shared Android engine in Ariya to build a watch app on |
| Telegram/TDLib | New native `.so` dependency + user API credentials; account-model conflict |
| TV phone-QR pairing | Two-peer LAN crypto flow; needs TV + phone to verify |
| Podcast ±seek buttons / transcripts UI | Player-controls surgery; service callbacks exist |
| Smart playlists, daily mixes, daylist, streaks/badges, release alerts | Each is a subsystem (rules engine, WorkManager polling, reco extensions); identified, not started |
| Lyrics-while-seeking preview | Seekbar drag-preview UI absent in Ariya |
| RemoteConfig / community catalog / usage counting | Need Ariya-hosted signed endpoints; inventing URLs prohibited |
| Exportify WebView import | Amazon + CSV importers already present; marginal value |
| Two-engine failover/test-fetch/quality-upgrade | Playback-ladder surgery risk (prior report §7) |
| AC-4/E-AC3 capability messaging | No capability-detection UI exists; codec shown in Signal Path instead |

## 11. Files changed in this batch

**New Kotlin:** `widget/remote/WidgetArt.kt`, `widget/remote/StyledNowPlayingWidget.kt`, `widget/remote/HubWidget.kt`, `ui/component/lyrics/LyricVideo.kt`, `ui/component/lyrics/LyricVideoEncoder.kt`, `ui/component/lyrics/LyricsVideoDialog.kt`, `utils/PlaybackDiagnostics.kt`; test `widget/remote/WidgetAndLyricsPortLogicTest.kt` (5 tests).
**Modified:** `PlaybackDiagnostics` wiring in `PlayerSheetDialogs.kt`; `SettingsMenuContent.kt`/`FullPlayerOptionsMenu.kt` (Signal path + Copy log rows); `LyricsShareChoiceDialog.kt` + `LyricsEnhanced.kt` (video option + timed lines); `PreferenceKeys.kt` (ZOOM enum); `LyricsAnimationStyleScreen.kt`, `AppearanceMiscSection.kt`, `AppearancePreviewsSection.kt` (ZOOM entries); `MusicServiceWidgetUpdater.kt` (widget refresh + lyric ticks); `MusicService.kt` (WIDGET_LIKE/PLAY_IDS/SHUFFLE_LIKED handling); `AndroidManifest.xml` (8 receivers); `app/build.gradle.kts` (implementation(libs.materialkolor), version 1.7.0/19); `gradle/libs.versions.toml` (materialkolor 4.1.0); `res/values/strings.xml` (widget/lyrics-video/signal/copy-log strings).
**New resources:** 8 layouts, 53 drawables (+1 drawable-nodpi PNG), 8 widget info XMLs, `values/widget.xml` styles — all copied from OpenTune `res/` (names verified collision-free against Ariya).
**Modified (previous batch, for reference):** addon protocol files and ringtone — see `OPENTUNE_TO_ARIYA_MIGRATION_REPORT.md`.

## 12. Testing results

| Check | Result |
|---|---|
| `:app:testFossMobileUniversalDebugUnitTest --tests "*WidgetAndLyricsPortLogicTest*"` | **5/5 pass** (LRC parse ×2, LyricVideo.span, scrub ×2) |
| Full `:app:testFossMobileUniversalDebugUnitTest` | Same **5 pre-existing failures** only (appicon ×4 android-stub "not mocked", SafDirectoryManager ×1 NPE) — zero regressions from this batch |
| `:addons:testDebugUnitTest` | 36/36 (previous batch; files untouched this round) |
| `:app:compileFossMobileUniversalDebugKotlin` | BUILD SUCCESSFUL |
| `:app:compileGmsMobileUniversalDebugKotlin` | BUILD SUCCESSFUL |
| `:app:compileFossTvUniversalDebugKotlin` | BUILD SUCCESSFUL |
| `:app:assembleFossMobileUniversalDebug` | **BUILD SUCCESSFUL — `Ariya-debug.apk` 83.8 MB, versionName 1.7.0 / versionCode 19** |
| Resource linking | Fixed during port: duplicate `widget_previous`/`widget_pause` strings removed; unescaped apostrophes in `video_failed`/`video_no_audio` fixed to curly quotes; missing `Widget*` styles + `widget_control_background` + `widget_tv_scanline` (drawable-nodpi PNG) copied |

Not verifiable in this environment (no device/emulator): actual widget rendering on a launcher, lyric-video encode playback, PiP/video (not ported), Connect (not ported), on-device ringtone/signal-path visuals. Compile + unit-test level verification only for those paths, per task §17 honesty rule.

## 13. Remaining limitations

1. Hub rows refresh on playback-state pushes and tab switches (no live DB flow watching like OpenTune's `watch()`); rows can be one push stale.
2. Lyric-video audio only for file/content-backed songs (local); streamed/downloaded-cache songs render silent with a toast.
3. materialkolor is a new dependency (build-time fetch required; now cached).
4. Ariya git tree was already dirty on arrival (1,812 entries incl. `.github/` deletions) — untouched; commit only this batch's files when ready.
5. `OpenTuneAudioPipelineSheet.kt` (pre-existing internal filename from an earlier pass) left as-is.

## 14. Second batch (2026-12-12, Ariya 1.8.0 / versionCode 20)

Continuation of the same migration: the remaining playback/data/queue gaps confirmed by audit.

- **Resume after other apps.** Ported `ResumeAfterOthers` decision logic (`playback/audio/ResumeAfterOthers.kt`: `QUIET_MS=1500`, `WINDOW_MS=10 min`, `RESUME/WAIT/FORGET`). Wired end-to-end: state in `ServiceAudioPolicyHolder`, delegates + `AUDIOFOCUS_LOSS` timestamping in `MusicServiceAudioFocusRoute.kt` (polls via `AudioManager.AudioPlaybackCallback`, skips while in a call, re-requests audio focus before `play()`), collector in `MusicServiceLifecycle.kt`, toggle in player audio settings (`ResumeAfterOtherAppsKey`).
- **Data saver (3-state).** `DataPolicy.decide(setting, metered, systemSaver)` with `DataSaver {OFF, MOBILE, ALWAYS}` (`DataSaverKey`); legacy `LowDataModeKey` (`networkMetered`) still honoured as fallback (`fromLegacyLowData`) and written alongside for downgrade safety. Settings UI: `EnumListPreference` replacing the old low-data switch (`PlayerContract`/`PlayerSettings`/`PlayerSections`). Metered/system-saver detection upgraded in `utils/LowDataMode.kt` (`isMeteredNetworkNow`, `isSystemDataSaverOn`), used by downloads/lyrics preload as before.
- **Data-saver load control.** New `playback/audio/DataSaverLoadControl.kt` wrapping the primary `DefaultLoadControl` (crossfade player intentionally keeps its plain max-buffer control): while saving, streamed (http/https) items fetch at most 120 s ahead (30 s while paused), next song prefetches 60 s, with a 30 s resume gap (hysteresis). Saving state is live: `ServiceAudioPolicyHolder.isDataSaving` ← `MusicServiceLifecycle` collector ← `PlayerEngineHolder.dataSaverSaving`. Adapted from OpenTune `LossyHoldBack`'s saving branch only (no FLAC hold-back; Ariya's lossless path differs).
- **Dolby codec labelling.** New `playback/audio/DolbyCodec.kt`: names AC-4 / E-AC-3 JOC (Atmos) / E-AC-3 / AC-3 from mime+codec; AC-4 reported as unplayable ("No Dolby AC-4 decoder on this device"). Surfaced in the signal path source label (`MusicService.buildAudioSignalPathState`) and the Copy Log `selection:` line.
- **Podcast/audiobook transport.** `PlayerUiState.isEpisode` (from `MEDIA_TYPE_PODCAST_EPISODE`/`MEDIA_TYPE_AUDIO_BOOK` in `PlaybackStateHolder`); `PlayerAction.Rewind10`/`FastForward30` seek clamped via the existing seek path; transport controls swap prev/next for Replay-10/Forward-30 icons while an episode is active.
- **Clear Up Next + Undo.** `QueueStateHolder.clearUpNext()` snapshots removed items; `UndoClearUpNext` restores them at their original index within a 10 s window (`upNextUndoCount` in state). Menu row in `QueueOptionsMenu`; inline undo bar in `QueueScreen` ("Up next cleared — Undo"), wired through `PlayerQueueLayer`.
- **Daylist & listening streaks.** Adapted OpenTune `Daylist`/`Streaks` into `home/intelligence/ListeningIntelligence.kt` over Ariya's `Event`/`EventWithSong` history (`ListenRecord` adapter in `StatsViewModel`: UTC timestamps, `playTime` as listened ms, song duration fallback). Surfaced in Stats via new `StatsIntelligenceSection` (streak/new-artist/artist-hours chips + tappable daylist card playing through `ListQueue`). The `genreOf` hook exists but nothing feeds it yet, so daylist titles use weekday + day-part only.

**Verification (this batch):**

| Check | Result |
|---|---|
| `:app:compileFossMobileUniversalDebugKotlin` | BUILD SUCCESSFUL (after fixing duplicate `R.string.undo` and one extra brace each in `QueueScreen.kt` / `StatsIntelligenceSection.kt`) |
| New unit tests `DataSaverAndDolbyTest` (8) + `ListeningIntelligenceTest` (5) | **13/13 pass** |
| Full `:app:testFossMobileUniversalDebugUnitTest` | 694 tests, same **5 pre-existing failures** only (appicon ×4, SafDirectoryManager ×1) — zero regressions |
| `:app:lintFossMobileUniversalDebug` | BUILD SUCCESSFUL |
| `:app:assembleFossMobileUniversalDebug` | **BUILD SUCCESSFUL — `Ariya-debug.apk` 83.9 MB, versionName 1.8.0 / versionCode 20** (output-metadata verified) |
| `:app:compileGmsMobileUniversalDebugKotlin` + `:app:compileFossTvUniversalDebugKotlin` | BUILD SUCCESSFUL (both variants) |

**Still outstanding from the audit:** Smart Playlists (OpenTune ~1200-line `SmartPlaylistScreens`, needs its own pass/product decision); daylist genre titles (hook present, no genre source wired); on-device verification of resume-after-others, save-control behaviour, undo bar, and episode transport (no device/emulator in this environment).

## 15. Third batch (2026-12-17, Ariya 1.9.0 / versionCode 21) — customizable Discord Rich Presence

**Sources read.** `LastWave-Native/app/src/main/java/com/lastwave/app/presence/` (`DiscordPresence.kt`, `DiscordIpcTransport.kt`, `DiscordPresenceManager.kt`) was read in full. **OpenTune source is not present on disk** (`Playstore/Opentune` does not exist; no OpenTune files were available anywhere in the workspace), so no OpenTune RPC code was inspected or migrated — the LastWave-vs-OpenTune RPC comparison could only cover LastWave, not OpenTune.

**Ariya RPC before this batch.** Ariya already had a token/OAuth Gateway path: `DiscordOAuthRepository` + `GatewayClient` + `DiscordSocialPresenceClient` (Discord Gateway v10 handshake/identify/heartbeat) with `DiscordPresenceManager`, `utils/DiscordRPC.kt`, `playback/discord/*` policy/orchestrator/applier, and Settings `DiscordSettings.kt` with OAuth account UI, legacy activity source fields, images, buttons, platform/status/type, and a static preview. It required an OAuth access token, had no local IPC fallback, no templates/toggles/custom text placeholders, no paused/idle templates, no artwork fallback or custom app ID, no refresh-mode controls, no connection status, no Test/Reset, and Settings gated Discord RPC behind login.

**LastWave comparison / what was migrated.** LastWave publishes presence tokenless over Android AIDL (`com.discord.socialsdk.rpc.IDiscordRpcService` → `connect(appId, "1", callback)` → `IDiscordRpcConnection.sendFrame(...)`), using desktop-compatible `SET_ACTIVITY` JSON frames (seconds timestamps, https image URLs directly in asset slots, null activity to clear), explicit exported-service discovery across the four Discord packages, signature dedupe + 15 s push throttle + 15 s retry throttle, start/end timestamps, and no join/spectate/listen-along UI. Migrated: the AIDL transport and package/service discovery (with 4 s reconnect cooldown), tokenless IPC fallback when no token exists or Gateway fails, pure activity-signature dedupe (using Ariya's full activity fields rather than LastWave's `MusicPlayerState`), start/end timestamp convention (IPC seconds; Gateway ms via `×1000`), and direct URL image slots for IPC. Kept Ariya's existing OAuth/Gateway path and its policy/orchestrator/held-state logic; only one transport is active at a time (Gateway success closes IPC; Gateway failure tears down and falls back to IPC).

**Ariya customization added.** New preferences (all reset by Reset; OAuth token/account keys and `EnableDiscordRPCKey` are not cleared): template `DEFAULT`/`MINIMAL`/`DETAILED`/`AESTHETIC`/`CUSTOM`, display toggles (title/artist/album/playlist/timestamp/duration), custom template fields + aesthetic fields, placeholders `{title}`, `{artist}`, `{album}`, `{duration}`, `{playlist}`, `{app}` with cleanup/fallback, paused details/state/hover overrides, idle details/state templates + hide-when-idle, refresh mode (event-driven default / periodic interval clamped 15–300 s), artwork fallback (app icon/artist/none), large/small image type + custom URL + custom asset ID overrides, custom application ID (positive numeric else default `BuildConfig.DISCORD_APPLICATION_ID_LONG`), auto-connect on launch/music start, disconnect on stop. UI in `DiscordRpcCustomizationSettings.kt` (integrated into `DiscordSettings.kt`): connection status indicator with transport/state and current activity, Test RPC and Reset actions with snackbar feedback, frosted-glass live preview (labeled PREVIEW, updates as fields change; uses current song or sample track), template cards with preview-before-apply, modern toggles/lists, existing OAuth account card now allows enabling RPC without login for local IPC. Existing legacy source/platform/activity-type/button fields remain wired as fallbacks/runtime inputs. No fabricated join/spectate/listen-along/deep-link/invite buttons were added; only protocol-supported fields and up to two buttons.

**Files.** New: `discord/DiscordRpcCustomization.kt`, `DiscordRpcPreferences.kt`, `DiscordRpcStatus.kt`, `DiscordRpcUpdateGate.kt`, `DiscordIpcPresenceClient.kt`, `DiscordIpcTransport.kt`; `ui/screens/settings/discord/DiscordRpcCustomizationSettings.kt`; AIDL Java stubs under `app/src/main/java/com/discord/socialsdk/rpc/`; tests `discord/DiscordRpcCustomizationTest.kt`, `playback/DiscordPresenceLocalIpcPolicyTest.kt`. Modified: `PreferenceKeys.kt`, `DiscordSocialPresenceClient.kt`, `DiscordAssetRegistrar.kt`, `utils/DiscordRPC.kt`, `DiscordPresenceManager.kt`, `DiscordPresencePolicy.kt`, `DiscordSyncOrchestrator.kt`, `DiscordPresenceApplier.kt`, `MusicServiceIntegrations.kt`, `MusicService.kt`, `MusicServiceLifecycle.kt`, `DiscordSettings.kt`, `AndroidManifest.xml` (`<queries>` for Discord packages), `strings.xml`. **Dependencies:** none added (uses existing `org.json`, OkHttp, coroutines, and the AIDL interface stubs). **Compile fixes during port:** missing imports in `MusicService.kt`/new settings file, null-safe placeholder fallback, `AlbumEntity` constructor args, cached-span calculation, `EditTextPreference`-incompatible description args removed.

**Verification.**

| Check | Result |
|---|---|
| New tests `DiscordRpcCustomizationTest` (19) + `DiscordPresenceLocalIpcPolicyTest` (2) + existing `DiscordPresencePolicyTest` (22) | **43/43 pass** |
| Full `:app:testFossMobileUniversalDebugUnitTest` | **BUILD SUCCESSFUL** — 750 tests in 136 suites, 0 failures, 0 errors, 20 skipped |
| `:app:compileFossMobileUniversalDebugKotlin` | **BUILD SUCCESSFUL** (run as part of the full test task) |

**Limitations / unverified.** Real Discord Android AIDL handshake/presence display could not be tested here (no Android device/emulator with Discord installed) — transport/engine logic is compiled and unit-tested only; Gateway live update likewise unverified against Discord servers. OpenTune RPC source unavailable. Preview uses a sample track when nothing is playing and does not simulate every state transition. Refresh interval is clamped client-side to 15–300 s but actual rate limiting still depends on Discord's server responses. Custom asset IDs only resolve if uploaded to the selected Discord application.

**Release notes (1.9.0, versionCode 21).** Discord Rich Presence is now customizable: presence templates (Default, Minimal, Detailed, Aesthetic, Custom) with preview-before-apply, live frosted-glass preview, display toggles and placeholders, paused/idle activity templates, artwork fallback and custom Discord application/asset IDs, refresh interval control, auto-connect/disconnect options, Test RPC and Reset. Presence can now fall back to local Discord Android IPC without OAuth (and no longer requires login to enable RPC), while keeping the existing Gateway account path. Fixed presence sync to only push changed activities and respect stop/idle behavior.
