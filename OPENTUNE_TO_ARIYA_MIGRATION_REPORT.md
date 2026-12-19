# OpenTune → Ariya Feature & Integration Migration Report

**Date:** 2026-12-11
**Source:** `D:\FlutterProjects\Playstore\Opentune` (GPL-3.0, commit `43dd2e7`)
**Target:** `D:\FlutterProjects\Playstore` (Ariya root; nested `Opentune\`, `YumaPlayer\`, `LastWave-Native\` excluded)
**Rule honoured throughout:** Ariya's architecture, UI, branding, package (`com.ariya.music`), and every existing feature were preserved. All changes are additive. No new dependencies were added. No OpenTune branding was introduced.

> Evidence levels below: **[verified]** = inspected in code this session; **[prior audit]** = from `CODEBASE_OVERVIEW.md` / `OPENTUNE_FEATURE_AUDIT.md` / `ARIYA_MIGRATION_SUMMARY.md` already in this repo (not re-verified line-by-line).

---

## 1. What OpenTune is (source inventory) [verified]

Gradle modules: `app`, `core`, `desktop`, `ios`, `tv`, `wear`, `web`; plus `site/` (website, already migrated to `Ariya-Web` in an earlier task), `examples/audio-addon`, `services/lossless-addon` (Cloudflare Worker storefront, BitChord HTTP protocol), `docs/` (23 topic docs incl. `audio-addons.md`, `features.md`, `service-integrations.md`).

Key subsystems in `core/.../data`: innertube (16 files), addons (12: BitChord HTTP + protocol + SSRF-hardened transport), lossless (12), lyrics (17), spotify (12), together (7, Nostr), reco (14), connect (10, Nostr device sync), telegram (14, TDLib), account (LAN pairing/WebShare), config (signed RemoteConfig), amazon (4), cast (Chromecast 373 ln + DLNA 229 ln + media server 244 ln), covers (Apple/Deezer/CAA hi-res), subsonic, podcasts, audiobooks, radio, recognize, comments, history (Smart Playlists, Wrapped), autoeq, discord, lastfm, listenbrainz, sponsorblock, tips, metadata, local, download, library, settings.

OpenTune's documented playback (`docs/features.md`): InnerTubeX-first with own-client backup + 10-minute failover memory + pre-playback test-fetch, NewPipe last resort; best-audio Opus>AAC ranking with per-network quality ceiling; mid-song quality upgrade; FLAC via BitChord add-ons (QBDLX-style providers behind the same protocol, lossless-worker storefront); Spotify recommendations as autoplay source via ListenBrainz lookup; DLNA casting without Google libraries; Wear OS app; TV phone-QR sign-in (AES-256-GCM LAN transfer — `docs/features.md` "Sign in on TV from your phone"); Telegram chat streaming (TDLib); signed RemoteConfig sections/banners; community add-on catalog; usage counting; Connect (play-sync across own devices over Nostr relays).

## 2. Ariya before this session [prior audit + verified spot-checks]

31 Gradle modules [prior audit]: `:app` (flavors foss/gms × device mobile/tv × abi), `:desktop/:shared/:ariya` (JVM stack), `:core:innertube`, `:cipher-api`, `:morideobfuscator*` (QuickJS/Rhino cipher engines + remote-extractor fallback), `:flaccore` (QBDLX + Monochrome resolvers + `FlacStreamRegistry` racing), `:addons` (BitChord JS + HTTP add-ons), `:spotifycore`, `:jiosaavn`, `:lastfm`, `:canvas` (animated artwork), `:shazamkit`, `:lyrics:*` (11 providers), `:database`, `:designsystem`, root `:core` (audio DSP: equalizer, crossfade, remix).

A prior migration (documented in the three audit files above) already integrated most OpenTune features and compiled. Spot-verified present this session: `ui/screens/stats`, `recap`, `yearinmusic` (Wrapped/Replay equivalents) [verified]; `LyricsImageCard`/`LyricsShareDialog` [verified]; `AmazonMusicImporter` + CSV playlist import [verified]; `SongEntity.explicit` [verified]; InnerTube + QuickJS→Rhino + remote-extractor cipher ladder [prior audit]; Spotify search/home/import/play [prior audit]; JioSaavn fallback [prior audit]; Last.fm scrobble [prior audit]; 11 lyrics providers + fallback order [prior audit]; Nostr Listen Together [prior audit]; casts (GMS real, FOSS stub) [verified]; Subsonic, local files, radio, podcasts, FLAC download worker, backup/restore, widgets [prior audit].

## 3. Feature comparison (OpenTune vs Ariya, before this session)

| Capability | OpenTune | Ariya (before) | Notes |
|---|---|---|---|
| InnerTube + cipher ladder | InnerTubeX → own client, 10-min failover memory, test-fetch, mid-song quality upgrade | QuickJS → Rhino → remote extractor [prior audit] | Partial equivalent; failover-memory/test-fetch/upgrade absent |
| Best-audio format ranking (Opus>AAC, network ceiling) | Yes | Unverified | Engine-level |
| FLAC/lossless providers | QBDLX-style via BitChord add-ons + lossless worker | QBDLX + Monochrome + add-ons racing [verified] | Ariya equal/ahead |
| BitChord HTTP add-ons | manifest.json, search, stream/{id}; SSRF-hardened transport; TTL caches; 429 cooldown | Same endpoints, plain OkHttp transport, no SSRF guard/cooldown [verified] | **Ported this session (§4)** |
| Add-on manifest permissions | `allowDownloads`, `checkValidLossless` (wired-output gate) | Flags discarded by detector [verified] | **Ported this session (§4)** |
| Add-on stream transport (HLS/DASH) | Detected, rejected for file downloads | No transport field [verified] | **Ported this session (§4)** |
| JS add-ons (QuickJS host APIs) | n/a (HTTP only) | Present [verified] | Ariya ahead |
| Spotify | Same-day search/home/play/import built-in | Same [prior audit] | Parity |
| JioSaavn / Last.fm | JioSaavn no; Last.fm yes | Both [prior audit] | Ariya ahead |
| ListenBrainz (scrobble + reco shelf) | Yes | Missing (filename scan) [verified] | Not ported (§7) |
| Lyrics providers (11) + synced + cards | Yes | Yes [verified/prior audit] | Parity (seek-preview gap, §7) |
| Wrapped / Replay / stats | Yes | Yes (`stats`, `recap`, `yearinmusic`) [verified] | Parity |
| Smart playlists (rules) | Yes | Not verified present | Not ported (§7) |
| Daily mixes on-device | Yes | Not verified | Not ported (§7) |
| Artist follow + new-release alerts | Yes | Missing (filename scan) [verified] | Not ported (§7) |
| Hi-res covers (Apple 3000px etc.) | Yes | Canvas animated art; upgrade unverified [prior audit] | Not ported (§7) |
| Ringtone / notification / alarm | Yes | Missing [verified] | **Ported this session (§5)** |
| Explicit markers + hide | Yes | `explicit` field exists [verified]; hide-setting unverified | Partial |
| DLNA + Chromecast-protocol casting w/o Google libs | Yes | GMS Cast only; FOSS stub [verified] | Assessed, not ported (§7) |
| TV flavor + phone-QR sign-in | Yes (`tv`/`androidtv`, AES-GCM LAN) | TV flavor exists [prior audit]; QR pairing unverified | Not ported (§7) |
| Wear OS app | Yes (`wear` module) | No | Not portable safely (§7) |
| iOS / desktop / web | KMP shared engine | Desktop JVM stack yes; iOS/web no [prior audit] | Architecture-bound (§7) |
| Listen Together (Nostr) | Yes | Yes [prior audit] | Parity |
| Connect (own-device play sync, Nostr) | Yes | No [verified filename scan] | Not ported (§7) |
| Telegram (TDLib chat streaming) | Yes | No | Not ported (§7) |
| RemoteConfig (signed sections/banners) | Yes | No | Not ported (§7) |
| Community add-on catalog | Yes (owner-hosted JSON) | No | Not ported (§7) |
| Usage counting (serverless) | Yes | No (and website counter disabled at migration) | Not ported (§7) |
| Amazon Music import / Exportify | Amazon yes; Exportify WebView yes | Amazon yes [verified]; Exportify no | Minor gap (§7) |
| Podcasts / audiobooks / radio / Subsonic / local | Yes | Yes [prior audit] | Parity |
| Recognition (ShazamKit) | Yes | Yes [prior audit] | Parity |
| Downloads (streaming + FLAC) | Yes | Yes incl. dual-engine FLAC worker [prior audit] | Parity |
| Bit-perfect USB DAC / clarity curve | Yes | Unverified [filename scan: missing] | Not ported (§7) |

## 4. Migrated this session — add-on protocol backport (the critical §4 gap)

OpenTune's HTTP add-ons already spoke Ariya's existing BitChord HTTP protocol (`manifest.json` / `search?q=` / `stream/{id}` [verified both sides]), so compatible add-ons were already usable. What Ariya lacked was OpenTune's protocol *behaviour* around that transport. Ported additively into `:addons` + `:flaccore` + app wiring:

1. **Manifest permission flags.** `AddonUrlDetector.detect()` now parses `allowDownloads` (default true) and `checkValidLossless` (default false) into new `AddonDescriptor.allowDownloads` / `outputRequired` fields (tri-state flag parsing incl. string/numeric forms, 32-setting/80-char-key/500-char-default bounds mirroring OpenTune). `BitChordHttpAddonClient.manifest()` fetches+merges the add-on's live `manifest.json` (10-min cache, fail-soft) and `AddonManager.syncRepositories()` refreshes HTTP descriptors from it.
2. **Download gate.** `AddonManager.allowsDownloads(origin)`; `FlacCoreLosslessStreamResolver.resolveCandidates()` (download-only path, used by `FlacDownloadWorker`) drops candidates from add-ons declaring `allowDownloads=false`. Playback is unaffected.
3. **Wired-output gate.** `AddonManager.outputAllowed` predicate; HTTP add-ons with `outputRequired=true` are skipped unless a wired/USB/HDMI output is present (`AppModule` installs an `AudioManager` check; Bluetooth never qualifies).
4. **Transport detection.** `transport` ("hls"/"dash"/null) parsed from manifest/mediaType/format keys or `.m3u8`/`.mpd` paths in both the HTTP client and `AddonResponseParser`, carried through `AddonStream` → `FlacStreamUrl.transport`; segmented candidates are excluded from file downloads.
5. **HTTP hardening** (ported from OpenTune `AddonHttp`/`AddonProtocol`): no ambient cookies/authenticators; bounded timeouts (4s connect / 8s read / 10s call); DNS guard (loopback hostnames → loopback answers only; internet names → public answers only); manual redirects (≤5) with loopback-bounce refusal; base/media URL validation (HTTPS anywhere, HTTP only on this device, no credentials/fragments); per-add-on 429 cooldown honouring `Retry-After` (seconds or HTTP-date, capped 10 min).
6. **Stream/track parsing hardening:** explicit unsupported codecs rejected (Ariya keeps accepting m4a/mp4 containers — documented deviation from OpenTune's stricter set); bits/sample-rate/bitrate range clamps; search-track artwork (`artworkURL`/`albumArtworkURL`); 100-track search cap and id-length guard. Existing TTL cache/coalescing (`SharedCalls` 10m/10m/5m) already matched OpenTune and was kept.

## 5. Migrated this session — ringtone / notification / alarm

New `utils/RingtoneSetter.kt` (adapted from OpenTune `Ringtones.kt`, folder rebranded to `Ringtones/Ariya`): local MediaStore songs are used in place; downloaded FLAC files (public `Music/Ariya/…` or SAF tree) are published as `IS_*` MediaStore entries with copy + pending-flag lifecycle (legacy pre-Q path included). Song menu gains **Set as ringtone** (visible only when on-device audio exists) → kind picker (Ringtone / Notification sound / Alarm) → `Settings.System.canWrite` gate opening `ACTION_MANAGE_WRITE_SETTINGS` when needed, with toasts. Media3 lossy cache downloads are intentionally not offered (no stable file path).

## 6. Newly verified already-present (no code needed)

Wrapped/Replay/stats screens, lyric image cards + share dialog, Amazon Music import + CSV import, `explicit` metadata plumbing into `TrackQuery`, BitChord HTTP endpoint compatibility with OpenTune-hosted add-ons, TTL cache/coalescing parity. Lyric-cards/stats were confirmed by file inventory; their internal wiring was not re-audited this session.

## 7. Not migrated — exact reasons

| Feature | Reason |
|---|---|
| **DLNA casting (FOSS)** | Assessed in depth. OpenTune's stack (`Receiver`/`RemoteStatus`, `Dlna` SOAP+polling 229 ln, `CastServer` media server 244 ln, CastSheet UI) needs Ariya-side work Ariya's cast seam cannot express today: `CastUiState` has no discoverable-devices list, and `CastPlaybackRepository.createPlayer` needs a new ForwardingPlayer → renderer bridge plus a device-picker UI. ~800+ lines across models/UI/FOSS impl, and it cannot be verified without a physical DLNA renderer on the LAN (unavailable here). Shipping unverifiable casting code was judged worse than a documented gap. Roadmap: (1) add `devices: List<CastDeviceUiModel>` + selection state to `CastUiState`; (2) port `Dlna`+`CastServer` into foss `cast/` (adapted: `Http`→OkHttp client, `DebugLog`→Timber); (3) `DlnaCastPlayer` ForwardingPlayer in foss `DefaultCastPlaybackRepository`; (4) picker UI in existing cast screen; (5) verify against VLC/Kodi renderer. |
| **Chromecast protocol without Google libs** | Same seam problem as DLNA, plus Cast SDK session protocol surface; GMS flavor already provides real casting. |
| **Wear OS app** | OpenTune `wear` builds on its KMP `core` engine. Ariya's mobile app is an Android-only monolith (`:app` + `:core:innertube` etc. are not an Android shared engine for a watch app); porting wear means extracting a shared engine first — an architectural project, not a migration. Would also require new module + watch UI from scratch. |
| **TV phone-QR sign-in (AES-256-GCM)** | Two-sided flow (TV renderer + phone signer + LAN session server). Ariya's TV is a flavor of `:app`, so the pieces fit in principle, but the flow needs both peers to test; neither a TV emulator session nor a second device is available in this environment. |
| **Telegram (TDLib)** | New native dependency (`libtdlib` .so per ABI) + user-supplied API id/hash + separate account model. Large supply-chain and UX addition; not compatible with "preserve architecture, no new deps" constraints of a safe pass. |
| **RemoteConfig + Community catalog + Usage counting** | All three are *hosted services* (signed JSON endpoints, owner catalog, usage endpoint). There is no Ariya-hosted equivalent to point at, and inventing URLs is prohibited. Porting the client shells without servers would be placeholder code. (The NepTune/Minaduki usage endpoint this workspace previously used was already disabled during the website migration.) |
| **Connect (own-device sync)** | OpenTune-protocol feature over their Together/Nostr relay conventions; Ariya's Together implementation is independent [prior audit]. Interop would require adopting their relay message formats/servers. |
| **ListenBrainz** | Needs token-entry UX + scrobble pipeline + recommendations shelf. Last.fm scrobbling already exists; privacy posture (third-party listening uploads) warrants its own opt-in design pass. |
| **Playback engine: test-fetch, 10-min failover memory, mid-song quality upgrade, best-audio network ceiling** | Deep surgery inside the resolver ladder/`StreamClient` request profiles. Ariya already has a 3-stage cipher fallback (QuickJS→Rhino→remote extractor) [prior audit]; replacing/rewiring the ladder around OpenTune's two-engine model risks the working playback path for unverifiable gain in this environment (no device playback testing possible). Explicitly deferred, not silently dropped. |
| **Lyrics while seeking** | Needs seekbar drag-preview UI in the lyrics surface; Ariya's seekbar has no preview hook today [verified]. Pure UI feature, medium size. |
| **Smart playlists, daily mixes, artist-follow release alerts, hi-res cover upgrade, clarity EQ, bit-perfect USB** | Each is a real subsystem (rules engine over DB, on-device ML-free mixing, WorkManager polling + notifications, artwork pipeline, DSP, USB audio HAL). None verified present; none is a copy-paste port. Listed as future candidates in priority order: release alerts ≈ daily mixes > smart playlists > clarity/USB > hi-res covers. |
| **Exportify (WebView) import** | Ariya already imports Amazon + CSV [verified]. Exportify adds a WebView capture flow for one more source; low value vs. risk. |

## 8. Files changed in this session

**New:**
- `addons/.../AddonProtocolPortTest.kt` — 10 tests (flags, transport, codec reject, bounds, artwork, URL/redirect rules, output gate, downloads gate)
- `app/.../utils/RingtoneSetter.kt` — ringtone/notification/alarm setter

**Modified:**
- `addons/.../AddonModels.kt` — `allowDownloads`, `outputRequired`, `AddonTrack.artworkUrl`, `AddonStream.transport`/`isLossless`
- `addons/.../AddonUrlDetector.kt` — manifest flag parsing, settings bounds, tri-state `flagValue`
- `addons/.../AddonResponseParser.kt` — artwork keys, codec rejection, metadata clamps, transport detection, caps
- `addons/.../BitChordHttpAddonClient.kt` — hardened transport (SSRF DNS, redirect guard, no ambient auth, bounded timeouts), 429 cooldown, `manifest()` fetch+cache
- `addons/.../AddonManager.kt` — `outputAllowed` gate, `allowsDownloads()`, manifest merge on sync, transport passthrough
- `flaccore/.../streaming/FlacStreamUrl.kt` — `transport` field
- `app/.../lossless/FlacCoreLosslessStreamResolver.kt` — injects `AddonManager`; download candidates filtered (direct-file + permitted)
- `app/.../di/AppModule.kt` — wired-output predicate; resolver construction updated
- `app/.../ui/menu/song/SongMenuOtherActions.kt` — "Set as ringtone" item + kind dialog + permission flow
- `app/.../ui/menu/song/SongMenuContent.kt` — `context` pass-through
- `app/src/main/res/values/strings.xml` — 7 ringtone strings
- `app/src/test/.../FlacCoreLosslessStreamResolverTest.kt` — constructor fix + download-candidates test
- `app/src/test/.../FlacQualityTest.kt` — constructor fix

**Dependencies / build config:** none added or changed. No manifest/permission changes (ringtone uses the `ACTION_MANAGE_WRITE_SETTINGS` special-access intent; no new `<uses-permission>`).

## 9. Testing results

| Check | Result |
|---|---|
| Baseline before changes (`:app` foss compile + `:addons` tests) | BUILD SUCCESSFUL |
| `:addons:testDebugUnitTest` (26 pre-existing + 10 new) | **36/36 pass** (one new test initially failed on wrong expected data — sampleRate scaling — fixed in test, code was correct) |
| `:flaccore:test` | Pass (no failures) |
| `:app:testFossMobileUniversalDebugUnitTest` | 671/676 pass; **5 pre-existing failures** in `appicon` (4× "android stub not mocked") and `download.SafDirectoryManager` (1× NPE) — untouched by this change, environmental (no Robolectric), present independent of this diff |
| `:app:compileFossMobileUniversalDebugKotlin` | BUILD SUCCESSFUL |
| `:app:compileGmsMobileUniversalDebugKotlin` | BUILD SUCCESSFUL |
| `:app:assembleFossMobileUniversalDebug` | **BUILD SUCCESSFUL — `Ariya-debug.apk` (83.5 MB)** at `app/build/outputs/apk/fossMobileUniversal/` |
| Original OpenTune tree | Untouched (all work inside Ariya root) |

Not tested (environment limits): on-device playback of add-on streams, real DLNA/TV/wear flows, ringtone system-settings round-trip on a physical device, instrumentation tests. Reticle/browser tooling is not available in this session; verification is compile + unit-test level, per §8's "do not mark complete merely because code exists" the untested items above are reported as such.

## 10. Remaining limitations / follow-ups

1. DLNA casting for FOSS builds remains the largest functional gap vs OpenTune (roadmap in §7).
2. Add-on `outputRequired` gating is enforced for HTTP add-ons in `resolveTrack`; JS add-ons have no manifest concept and are unaffected (by design).
3. Stream codec rejection accepts m4a/mp4 (Ariya deviation from OpenTune's stricter supported set) to avoid breaking existing add-ons serving Apple containers.
4. Ariya git working tree arrived dirty (1812 pre-existing entries incl. `.github/` deletions) — untouched by this session; commit only the §8 files when ready.
5. The 5 pre-existing appicon/SafDirectoryManager unit-test failures should be fixed separately (Robolectric or `unitTests.isReturnDefaultValues`).
