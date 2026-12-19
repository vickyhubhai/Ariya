# Ariya Platform Support

**Target:** `D:\FlutterProjects\Playstore` (Ariya)

## Supported Platforms (verified in build configuration)

| Platform | Status | Implementation | Build Flavor / Module |
|----------|--------|----------------|----------------------|
| Android Mobile | Supported | Compose + Kotlin, `app/` module | `FossMobile*`, `GmsMobile*` (armeabi/universal) |
| Android TV | Supported | Compose, TV-focused navigation, remote focus | `FossTv*`, `GmsTv*` |
| Desktop (Windows) | Supported | Compose Desktop | `:desktop` module |
| Desktop (macOS) | Supported | Compose Desktop | `:desktop` module |
| Desktop (Linux) | Supported | Compose Desktop | `:desktop` module |

## Platforms NOT Supported

| Platform | Reason |
|----------|--------|
| Wear OS | No `wear/` module in Ariya target. Not part of current architecture. OpenTune has wear but Ariya does not. |
| iOS | No `ios/` module in Ariya target. OpenTune has ios but Ariya does not. |
| Web | **Explicitly excluded** per task requirement. OpenTune has `web/` but it was not migrated. |

## Platform-Specific Features

**Android Mobile:**
- Background playback (`playback/service/MusicServiceBinding.kt`)
- Notifications & lock-screen controls
- Audio effects (3D/8D/reverb via `core/audio-dsp`)
- Widgets (`widget/`)
- Android Auto (`cast/`)

**Android TV:**
- Remote-friendly navigation & focus management
- TV home, library, search, player interface
- TV build flavors (`FossTv`, `GmsTv`)

**Desktop (Windows/macOS/Linux):**
- Native desktop window, keyboard shortcuts, media controls
- Playback and library
- Shared audio engine

## Verification Note

Platform support claimed only where source modules + build flavors exist. Wear OS and iOS source files do not exist in the Ariya target and were not migrated. Web was explicitly excluded.
