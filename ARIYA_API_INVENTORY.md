# Ariya API Inventory

**Target:** `D:\FlutterProjects\Playstore` (Ariya)

## Music Streaming / Metadata APIs

| API | Base URL / Source | Endpoints | Auth | Files |
|-----|-------------------|-----------|------|-------|
| InnerTube (YouTube Music) | youtubei.googleapis.com | Browse, search, player, watch | Optional (visitor/token) | `core/innertube/`, `cipher-api/`, `moriextractor/`, `morideobfuscator/` |
| JioSaavn | jiosaavn API | Search, song, album, artist | None/public | `jiosaavn/` |
| LastFM | ws.audioscrobbler.com | Track, artist, album info, scrobble | API key | `lastfm/` |
| SpotifyCore | Spotify Web API | Search, track, album, artist, playlist | OAuth | `spotifycore/` |

## Lyrics APIs (11 providers, fallback pipeline)

| Provider | Status | Files |
|----------|--------|-------|
| BetterLyrics | Integrated | `lyrics/betterlyrics/` |
| YoulyPlus | Integrated | `lyrics/youlyplus/` |
| LRCLIB | Integrated | `lyrics/lrclib/` |
| KuGou | Integrated | `lyrics/kugou/` |
| SimpMusic | Integrated | `lyrics/simpmusic/` |
| Unison | Integrated | `lyrics/unison/` |
| LrcRed | Integrated | `lyrics/lrc-red/` |
| Bini | Integrated | `lyrics/bini/` |
| Megalobiz | Integrated | `lyrics/megalobiz/` |
| Paxsenix | Integrated | `lyrics/paxsenix/` |
| Genius | Integrated | `lyrics/genius/` |

Priority order: `DefaultLyricsProviderOrder` in `PreferenceKeys.kt` with automatic fallback and duplicate-prevention normalization.

## Artwork / Metadata APIs

- InnerTube thumbnails (YouTube Music)
- LastFM artist/album artwork
- SpotifyCore artwork
- Embedded media metadata (FLAC/ID3 via `flaccore/`, `database/`)

## Recognition API

| API | Type | Files |
|-----|------|-------|
| ShazamKit | Audio fingerprinting / song ID | `shazamkit/`, `app/.../musicrecognition/` |

## Sync / Together API

| Service | Type | Files |
|---------|------|-------|
| Nostr relays | Listen Together real-time sync | `app/.../together/nostr/` |
| OpenTune Together endpoints | Alternative (audited, not swapped) | `Opentune/services/` |

## Integration Notes

- Provider fallback pipeline with priority ordering and error handling
- Concurrent requests where appropriate; request cancellation supported
- Response normalization into Ariya `MediaMetadata`/`Song` models
- Caching via `database/` and `StreamUrlCache`
- No API keys hardcoded; credentials not exposed
- No unauthorized scraping or DRM circumvention
- No duplicate APIs retained; equivalent APIs consolidated
