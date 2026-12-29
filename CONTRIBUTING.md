# Contributing to Aether

Thank you for helping improve **Aether**! This repository is structured to stay clean, modular, and easy for contributors to work on.

## Module Boundaries

- **`:innertube`** — Pure Kotlin/JVM. Do **not** add Android SDK imports here. Keep protocol endpoints inside `client/EndpointConfig.kt` and write hermetic parser unit tests using local JSON fixtures.
- **`:lyrics`** — Pure Kotlin/JVM. Keep parsing logic pure and deterministic, and test edge cases (malformed timestamps, multi-tag lines, word-sync tags).
- **`:player`** — Android library encapsulating Media3 (`ExoPlayer`, `MediaSessionService`, `SimpleCache`). Avoid Compose or UI dependencies here.
- **`:app`** — Jetpack Compose UI, Liquid Glass components (`ui/glass`), ViewModels, Navigation, Room persistence, and DI wiring.

## Development Workflow

1. Fork the repository and create a feature branch:
   ```bash
   git checkout -b feat/short-description
   ```
2. Keep changes focused and follow Kotlin official code style (`kotlin.code.style=official`).
3. Maintain original branding only — do not add third-party streaming logos, names, or copyrighted assets.
4. Run all tests and a debug build before opening a pull request:
   ```bash
   ./gradlew :innertube:test :lyrics:test testDebugUnitTest assembleDebug
   ```
5. Open a Pull Request describing what changed, why, and screenshots for any UI updates.

## Code of Conduct

Be respectful, constructive, and welcoming to all contributors.
