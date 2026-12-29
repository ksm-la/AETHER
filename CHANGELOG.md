# Changelog

All notable changes to AETHER are documented in this file.

## [1.2.5] - 2026-12-29

### Changed
- **Removed** the UPI QR code image and coffee/payment UI from Settings and the Support popup.
- **Added** **Star on GitHub** and **Share** actions to both the **Support AETHER** Liquid Glass card in Settings and the first-install / post-update Support popup (100% free & open source — no ads, paywalls, or locked features).
- Delivered via the built-in GitHub Releases update system (`ksm-la/AETHER`) using the same package name (`io.github.aethermusic`) and signing certificate for seamless in-place upgrades.

## [1.2.4] - 2026-12-29

### Added
- Prepared repository for public open-source release at `ksm-la/AETHER`.
- Configured built-in GitHub Releases updater to check `ksm-la/AETHER` by default.
- Added comprehensive `THIRD_PARTY_NOTICES.md`, updated `README.md`, expanded `.gitignore` (excluding signing keys, credentials, tokens, personal backups, AI models, build caches, and private UPI QR assets), and updated GitHub Actions CI to fetch `llama.cpp v1.2.0`.
- Made private `support_upi_qr` drawable lookup optional at runtime so public source clones compile cleanly out of the box while personal builds still render the unmodified QR image.

## [1.2.3] - 2026-12-29

### Added
- Voluntary **Support AETHER** Liquid Glass popup on first launch after install and once after each update (respects **Don't Show Again** across future updates and never interrupts active playback).
- Built-in **GitHub Releases Update System**: checks newer stable versions, shows release notes & APK size, resumable download with pause/resume/retry/cancel, SHA-256 + package identity + downgrade + signing certificate verification, `FileProvider` standard Android install confirmation, 6h throttled automatic checks, and Wi-Fi-only toggle.

## [1.2.2] - 2026-12-29

### Added
- Voluntary **Support AETHER** Liquid Glass card in Settings with coffee icon, tap-to-enlarge dialog, and unmodified UPI QR display.

## [1.2.1] - 2026-12-29

### Added
- Manual **Load Model**, **Unload Model** / **Cancel Load**, and **Verify Qwen** controls in **AETHER Intelligence**.
- Real-time runtime status (`Unloaded`, `Loading`, `Ready`, `Generating`, `Error`), live `llama.cpp` loading progress bar, tokens/sec speed, process & model RAM RSS, generation time, 60s idle auto-unload countdown, and non-silent error/fallback reporting.

## [1.2.0] - 2026-12-29

### Added
- Dedicated fullscreen vertical **Shorts** player (`PlayerView`, `RESIZE_MODE_ZOOM`), strict Shorts-only parsing & pagination, auto-pause on exit, and in-player Comments sheet.
- **AETHER Intelligence** (`:intelligence` module) powered by native `llama.cpp v1.2.0` (`arm64-v8a`) with optional downloadable `Qwen2.5-0.5B-Instruct Q4_K_M` model, Smart Autoplay, Queue Next Pick, and Personalized Mixes.
