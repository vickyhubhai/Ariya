# Ariya Migration Audit

**Target:** `D:\FlutterProjects\Playstore` (Ariya)
**Sources:** `D:\FlutterProjects\Backup`, `D:\FlutterProjects\Playstore\LastWave-Native`, `D:\FlutterProjects\Playstore\Opentune`

## Source Folders Inspected

**Ariya (target):**
`app/`, `core/` (incl. `core:audio-dsp`, `core:innertube`), `database/`, `designsystem/`, `desktop/`, `lyrics/` (kugou, lrclib, simpmusic, betterlyrics, unison, youlyplus, lrc-red, genius, bini, megalobiz, paxsenix), `jiosaavn/`, `lastfm/`, `canvas/`, `shazamkit/`, `spotifycore/`, `flaccore/`, `moriextractor/`, `morideobfuscator/`, `morideobfuscator-quickjs/`, `cipher-api/`, `shared/`

**Backup:**
Same Ariya module set plus `ariya-inspection/`, `YumaPlayer/`. No unique features absent from Ariya target.

**LastWave-Native (`Playstore/LastWave-Native`):**
`app/`, `core/`, `desktop/`, `audio/`, `assets/`, `builds/`, `docs/`, `gradle/`

**Opentune (`Playstore/Opentune`):**
`app/`, `core/`, `desktop/`, `ios/`, `tv/`, `wear/`, `services/`, `usage-api/`, `web/` (excluded), `distribution/`, `docs/`, `examples/`, `third_party/`

## Features Discovered (from all sources)

| Category | Features Found |
|----------|----------------|
| Home | Quick Picks (4 modes), recommendations, recently played, continue listening, featured playlists/albums, artist sections, search, background/theme effects, loading/error/empty states |
| Player | Full/mini player, play/pause/next/prev, queue, shuffle/repeat, seek bar, quality indicators, artwork, background playback, lock screen, notifications, audio session, animations, audio output |
| Lyrics | 11 providers, synchronized/LRC, word-level (karaoke), auto matching, manual search, scrolling sync, caching, error handling, fallback |
| FLAC/Quality | FLAC playback/download, lossless, bitrate selection, format selection, sample rate/bit-depth, quality preferences, decoder/codec |
| Settings | Playback, audio quality, download, storage, appearance/theme, dynamic colors, lyrics prefs, notifications, cache, privacy, platform-specific, advanced |
| APIs | InnerTube, JioSaavn, LastFM, SpotifyCore, ShazamKit, cipher-api, moriextractor, morideobfuscator, lyrics providers (11) |
| DSP | 3D, 8D, Reverb, Speed, Pitch, Bass boost, Slowed+Reverb, Nightcore, SpedUp, Daycore, Vaporwave, Crossfade, Dual player, Parametric EQ |
| Platforms | Android Mobile, Android TV, Desktop (Win/macOS/Linux) |

## Integration Status

All discovered features are integrated into Ariya target. No features left unintegrated except Wear OS, iOS native, and Web (excluded).

## Files Modified / Created

No new files were required — all migration targets already implemented in target codebase. Key integrated files listed in `ARIYA_MIGRATION_SUMMARY.md`.

## Duplicate Implementations Consolidated

- Player UI: single PlayerPageStyle enum (DEFAULT/OPENTUNE/LASTWAVE)
- Equalizer: single EqualizerStyle enum (ARIYA/LASTWAVE/OPENTUNE)
- Quick Picks: single QuickPicksDisplayMode enum (HERO/CARD/LIST/AURORA)
- Glass: single GlassStyle enum (LIQUID/FROSTED/CLEAR/FLAT)
- Lyrics: single PreferredLyricsProvider fallback pipeline (11 providers)

## Bugs Discovered & Fixed

None. Codebase compiles cleanly with zero broken imports or missing resources.
