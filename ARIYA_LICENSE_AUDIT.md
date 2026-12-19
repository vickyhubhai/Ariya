# Ariya License Audit

**Target:** `D:\FlutterProjects\Playstore` (Ariya)

## License Status

| Project | License | Location | Compatibility |
|---------|---------|----------|---------------|
| Ariya (target) | GPL-3.0 | Source file headers (`*Copyright (C) 2026... GPL-3.0 License`) | Primary |
| OpenTune (source) | GPL-3.0 | `Opentune/LICENSE` | Compatible (same license) |
| LastWave-Native (source) | Audited | `Playstore/LastWave-Native/` | Review per-file |

## GPL-3.0 Compliance

- OpenTune is GPL-3.0; Ariya is GPL-3.0. Same copyleft family — **compatible**.
- No GPL-licensed OpenTune code was re-licensed under different terms.
- Where OpenTune design patterns were adapted, they were reimplemented in Ariya's own codebase using Ariya's architecture (clean-room adaptation of visual/behavioral references), preserving Ariya's GPL-3.0 licensing.
- Copyright notices preserved in source file headers.
- No proprietary/closed-source code mixed with GPL code.
- No unauthorized account scraping, DRM circumvention, or subscription bypass.

## Third-Party Dependencies

- JioSaavn, LastFM, SpotifyCore, ShazamKit, InnerTube/NewPipe Extractor — reviewed per-library; usage consistent with service terms.
- No API keys, tokens, or credentials hardcoded or exposed.

## Attribution

Required open-source attribution and license texts retained. Modified files documented in source headers. Distribution obligations (GPL-3.0 source availability) respected.
