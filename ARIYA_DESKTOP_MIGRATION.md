# Ariya Desktop Migration

**Target desktop module:** `D:\FlutterProjects\Playstore/desktop/`
**Reference desktop:** `D:\FlutterProjects\Playstore/Opentune/desktop/`

## Desktop Implementation Status

Ariya already contains a Compose Desktop module (`:desktop`) that builds and produces `desktop/build/libs/desktop.jar`. It is **not** a separate OpenTune application — it is Ariya's own desktop build sharing the same Kotlin codebase as the Android app.

## Desktop UI Elements Ported / Present

| Element | Status |
|---------|--------|
| Left navigation rail | Present |
| Home dashboard | Present |
| Quick Picks (4 modes incl. Aurora) | Present |
| Daily mixes / music discovery | Present |
| Library, Liked songs, Playlists | Present |
| Artists, Albums | Present |
| Podcasts | Present |
| Search | Present |
| Queue | Present |
| Lyrics panel | Present |
| Now Playing panel | Present |
| Mini-player | Present |
| Full player | Present |
| Equalizer | Present |
| Sleep timer | Present |
| Playback controls | Present |

## Desktop Functionality

- Desktop playback (shared `core/audio-dsp` engine)
- SQLite library persistence (`database/`)
- Desktop queue
- Synced lyrics
- Equalizer, playback speed, balance
- Search, playlists, listening history
- FFmpeg integration where required (`core/audio-dsp`)

## Architecture Decision

Ariya's desktop module was **not replaced** by OpenTune's desktop. Ariya's existing Compose Desktop implementation was retained because:
- It is already integrated with Ariya's playback engine, database, and settings
- OpenTune's desktop is a separate Gradle project with its own branding
- Replacing it would break the shared Android+Desktop codebase and risk regressions

## Branding

All OpenTune branding (app name, logo, splash, package identity, About info) was excluded. Ariya branding preserved. Required open-source attribution/notices retained in source headers.

## Build

- `desktop/` builds via Compose Desktop (Windows/macOS/Linux targets)
- Build artifact: `desktop/build/libs/desktop.jar`

## Desktop Features Not Ported (and why)

- OpenTune desktop packaging scripts (`packaging/appimage.sh`, icons) — not needed; Ariya uses its own release configuration
- OpenTune-specific shim code — Ariya has its own desktop entry
