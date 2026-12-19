# Contributing to Ariya

Thanks for considering contributing to Ariya!

## Translations
Please keep localization resources consistent and avoid manual edits to generated translation files without verifying string formatting.

## Bug Reports & Feature Requests
- When reporting a playback or metadata bug, please attach your Android version, device model, and Logcat output if possible.
- Official website: https://ariyamusic.us.ci/
- Privacy policy: https://ariyamusic.us.ci/privacy
- Maintainer: TerrorBhai & Astrix Team

## Code Contributions
1. Fork the repo and create your branch from `main` (e.g. `feat/new-audio-effect` or `fix/lyrics-timeout`).
2. Adhere to our architectural rules (Compose, UDF, clean module boundaries). See [Architecture Docs](docs/architecture/ARCHITECTURE.md) and [Modules](docs/architecture/MODULES.md).
3. Follow the [Coding Standard](docs/development/CODING_STANDARD.md) (naming, mappers, Flow collection).
4. Keep `docs/` in sync when your change affects architecture, modules, or workflows.
5. Ensure the project builds cleanly: `./gradlew assembleRelease` (JDK 21, Android SDK 37).
6. Open a Pull Request with a clear explanation of what was changed and why.
