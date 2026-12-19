# OpenTune Feature Audit

**Source:** `D:\FlutterProjects\Playstore\Opentune` (GPL-3.0)
**Target:** `D:\FlutterProjects\Playstore` (Ariya)

## Source Folders Inspected

- `Opentune/app/` — Android app (UI, player, settings, together)
- `Opentune/core/` — core data, repository, settings, audio
- `Opentune/desktop/` — Compose Desktop (Windows/macOS/Linux)
- `Opentune/ios/` — iOS
- `Opentune/tv/` — Android TV
- `Opentune/wear/` — Wear OS
- `Opentune/services/` — Together sync service, MusicTogether, Nostr
- `Opentune/usage-api/` — usage/statistics server
- `Opentune/distribution/` — release/packaging
- `Opentune/docs/` — documentation
- `Opentune/examples/` — example code
- `Opentune/third_party/` — third party notices
- `Opentune/web/` — Web (EXCLUDED from migration)

## OpenTune Architecture Summary

Multi-platform Compose application (Android, iOS, Desktop, TV, Wear, Web). GPL-3.0. Features:
- Home/music discovery with Quick Picks
- Music player (cassette/glass aesthetic)
- Lyrics with animations
- Equalizer
- Listen Together (real-time sync via custom endpoints)
- App icon switching
- Appearance/glassmorphism settings
- Desktop navigation rail

## Feature Inventory & Integration Status

| Feature | OpenTune | In Ariya (Target) | Integrated? |
|---------|----------|-------------------|-------------|
| Quick Picks (4 modes: HERO/CARD/LIST/AURORA) | Yes | Yes | Yes |
| Glassmorphism (LIQUID/FROSTED/CLEAR/FLAT) | Yes | Yes | Yes |
| Live appearance previews | Yes | Yes | Yes |
| Dynamic app icon switcher | Yes | Yes | Yes |
| Lyrics animations (8 styles) | Yes | Yes | Yes |
| Player UI styles (DEFAULT/OPENTUNE/LASTWAVE) | Yes | Yes | Yes |
| Equalizer styles (ARIYA/LASTWAVE/OPENTUNE) | Yes | Yes | Yes |
| Audio effects (3D/8D/Reverb/Speed/Pitch) | Yes | Yes | Yes |
| Slowed+Reverb / Nightcore / SpedUp | Yes | Yes | Yes |
| FLAC quality (CD/HI_RES/MAX) | Yes | Yes | Yes |
| What's This Song (Shazam) | Yes | Yes | Yes |
| Listen Together | Yes (OpenTune endpoints) | Yes (Nostr-based) | Yes (retained Ariya impl) |
| Desktop (Compose) | Yes | Yes | Yes |
| Android TV | Yes | Yes | Yes |
| Wear OS | Yes | No | No (no wear module) |
| iOS | Yes | No | No (no ios module) |
| Web | Yes | No | Excluded per task |

## Files Ported / Adapted

All OpenTune-inspired features were already implemented natively in Ariya using Ariya's architecture:
- `PreferenceKeys.kt` — enums + persistence (QuickPicksDisplayMode, PlayerPageStyle, GlassStyle, LyricsAnimationStyle, EqualizerStyle, FlacQuality)
- `AppearancePreviewsSection.kt` — live preview selectors
- `QuickPicksSection.kt` / `QuickPicksAuroraContent.kt` — 4 display modes
- `UnifiedPlayerSheetLayers.kt` — player UI style dispatch
- `RemixEffectController.kt` / `RemixBottomSheet.kt` — audio effects
- `musicrecognition/` + `shazamkit/` — What's This Song
- `together/` — Listen Together
- `desktop/` — Compose Desktop

## License Note

OpenTune is GPL-3.0. Ariya is GPL-3.0. Compatible; attribution preserved in source file headers. No license conflict.
