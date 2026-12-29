# AETHER

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-3DDC84.svg)](#requirements)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.20-7F52FF.svg)](https://kotlinlang.org/)

A clean, modular, open-source Android music and video player built with **Kotlin**, **Jetpack Compose**, **AndroidX Media3**, and a custom **Liquid Glass** design system — featuring a dedicated vertical **Shorts** player, on-device **AETHER Intelligence** (`llama.cpp` + optional `Qwen2.5-0.5B-Instruct Q4_K_M`), real-time audio DSP, and a built-in GitHub Releases updater.

---

## Features

- **Liquid Glass Design System (`ui/glass`)**
  - Adaptive frosted cards, diagonal specular gradient borders, spring-physics animations, and dynamic **Ambient Mesh Background** extracted via AndroidX Palette.
  - Optimized for smooth battery-efficient scrolling on mid-range Android 10+ devices.
  - Responsive tablet `NavigationRail` layout and phone bottom navigation pill.
- **Dual-Mode Music & Video Experience**
  - Seamless `Music` | `Video` mode switcher preserving navigation state.
  - Instant mid-playback `Audio` ↔ `Video` switching at the exact millisecond with resolution selection (`Auto`–`1080p`), playback speed (`0.25×`–`4.0×` with `0.05×` slider), auto-dubbed audio language selection, fullscreen rotation, Picture-in-Picture (`PiP`), and off-screen audio play.
  - Channel pages with thumbnails, playlists & tabs; Artist pages with Top Songs, All Songs, Albums & Singles.
- **Dedicated Fullscreen Vertical Shorts Player**
  - True Media3 `PlayerView` (`RESIZE_MODE_ZOOM`) bound strictly to the active settled page, releasing inactive decoders automatically.
  - Smooth vertical swipe navigation, strict Shorts-only parsing & continuation pagination (never substitutes regular videos), double-tap Like burst, in-player Comments sheet, Subscribe, Share, Not Interested, Show Less, and Shorts History.
- **AETHER Intelligence (100% Local Offline AI)**
  - Native `llama.cpp` v1.2.0 CPU inference (`:intelligence`, `arm64-v8a`) running the optional downloadable **`Qwen2.5-0.5B-Instruct Q4_K_M`** GGUF model (`~469 MB`) directly on-device — zero API keys, zero external AI servers.
  - Manual **Load Model**, **Unload Model**, and **Verify Qwen** controls with real-time status (`Unloaded`, `Loading`, `Ready`, `Generating`, `Error`), live loading progress, inference speed (`tok/s`), process & model RAM RSS, generation time, and 60-second idle auto-unload.
  - Explicit non-silent error reporting and fast **Standard Local** heuristic ranking when the model is not installed.
  - Integrated with **Smart Autoplay**, **Queue Next Pick**, and **Personalized Mixes**.
- **AETHER Audio Studio & DSP (`:player`)**
  - Real-time software **Spatial Audio** profiles, virtual 7.1 surround, **10-band Equalizer**, **5-band native EQ & Bass Boost**, **Lifelike Audio** enhancement, loudness normalization, clipping protection, original bypass mode, and live Audio Pipeline telemetry.
  - Configurable **Crossfade** (`0s`–`10s`), **Sleep Timer**, and optional **SponsorBlock** non-music segment skipping.
- **Synced Karaoke Lyrics (`:lyrics`)**
  - Remote timed lyrics + **LRCLIB** fallback supporting plain text, `[mm:ss.xx]` line-synced LRC, and `<mm:ss.xx>` word-by-word timestamps.
- **Library, History, Downloads & Notifications**
  - Room DB for Liked Songs, custom playlists, subscriptions, search history, and app-private offline downloads (`SimpleCache` + resumable downloader).
  - Separate **Music**, **Video**, and **Shorts** history tabs with resume progress, search, pause, delete, clear, and authorized account sync.
  - In-app **Notification Center** with `All` / `Personalized` / `None` preferences and battery-friendly periodic checks.
  - One-tap JSON backup export/import (`aether_backup.json`) via Storage Access Framework.
- **Built-in Voluntary Update System**
  - Checks GitHub Releases (`ksm-la/AETHER`) for newer stable versions with optional 6-hour throttled auto-check and Wi-Fi-only downloads.
  - Resumable APK downloads with progress, speed, ETA, pause, resume, retry, and cancel.
  - Verifies **SHA-256 checksum**, **package identity**, **downgrade protection**, and **signing certificate match** before invoking Android's standard installation confirmation (preserving all user data, playlists, history, downloads & AI models).
- **Voluntary Support**
  - Completely optional, ad-free, paywall-free support card in Settings with zero locked features.

---

## Architecture

```mermaid
flowchart TD
    APP[":app\nCompose UI, Liquid Glass, ViewModels,\nRoom DB, Updater, History, Shorts"]
    PLAYER[":player\nMedia3 ExoPlayer, MediaSessionService,\nSpatial DSP, 10-Band EQ, SimpleCache"]
    INTEL[":intelligence\nllama.cpp v1.2.0 JNI (arm64-v8a),\nQwen2.5-0.5B Manager, Telemetry"]
    LYRICS[":lyrics (Pure JVM)\nLRC / Word-Sync Parser, LRCLIB Fallback"]
    IT[":innertube (Pure JVM)\nKtor Client, Music & Video/Shorts Parsers"]

    APP --> PLAYER
    APP --> INTEL
    APP --> LYRICS
    APP --> IT
    PLAYER -. "StreamResolver interface" .-> APP
    LYRICS -. "LyricsSource interface" .-> APP
```

| Module | Type | Responsibility |
| --- | --- | --- |
| `:app` | Android App | Jetpack Compose UI, Liquid Glass system, ViewModels, Room DB, DataStore prefs, GitHub Releases updater, History & Shorts |
| `:player` | Android Library | Media3 `ExoPlayer`, `MediaSessionService`, real-time DSP (Spatial Audio, 10-band EQ, Lifelike Audio), offline downloaders |
| `:intelligence` | Android Library + CMake/NDK | `llama.cpp` v1.2.0 JNI (`libaether_llama.so`), resumable `Qwen2.5-0.5B-Instruct` downloader, live telemetry, heuristic fallback |
| `:lyrics` | Pure Kotlin/JVM | LRC & word-by-word timestamp parser, LRCLIB fallback coordinator & cache |
| `:innertube` | Pure Kotlin/JVM | Decoupled client & response parsers for music, video, channels, artists, history & strict Shorts |

---

## Installation (Prebuilt APK)

1. Download the latest stable APK and `.sha256` checksum from **[GitHub Releases](https://github.com/ksm-la/AETHER/releases)**.
2. *(Optional but recommended)* Verify the APK checksum:
   ```bash
   sha256sum -c aether-v*.apk.sha256
   ```
3. Open the APK on your Android 8.0+ / Android 10+ device (allow *Install unknown apps* if prompted) and confirm installation.
4. Future updates can be checked inside **Settings → Check for Updates** (same package name `io.github.aethermusic` and matching signing certificate preserve all data automatically).

> **Optional Offline AI Model:** AETHER works out of the box with fast **Standard Local** recommendations. To enable on-device LLM ranking, open **AETHER Intelligence** and download `Qwen2.5-0.5B-Instruct Q4_K_M` (`~469 MB`) directly inside the app.

---

## Requirements

- **JDK 21**
- **Android SDK API 36** (`minSdk = 26`, `targetSdk = 36`)
- **Android NDK `28.2.13676358`** & **CMake `3.22.1`** (for building `:intelligence`)
- **Git** (to fetch `llama.cpp v1.2.0`)

---

## Build Instructions

```bash
# 1. Clone AETHER
git clone https://github.com/ksm-la/AETHER.git
cd AETHER

# 2. Fetch llama.cpp v1.2.0 (excluded from Git to keep repository lean)
git clone --depth 1 --branch v1.2.0 https://github.com/ggml-org/llama.cpp.git third_party/llama.cpp

# 3. Run all JVM & Android unit tests
./gradlew :innertube:test :lyrics:test :intelligence:testDebugUnitTest :player:testDebugUnitTest :app:testDebugUnitTest

# 4. Build APK
./gradlew :app:assembleDebug
```

The compiled APK is output to:
`app/build/outputs/apk/debug/app-debug.apk`

> **Private Support QR:** The maintainer's personal UPI QR image is intentionally excluded via `.gitignore`. Public source clones compile cleanly without it; personal builds may optionally place an unmodified PNG at `app/src/main/res/drawable-nodpi/support_upi_qr.png`.

> **Signing Key Safety:** Never commit `.keystore`, `.jks`, `keystore.properties`, or `local.properties`. When shipping updates for existing users, sign every release with the **same keystore** so Android allows in-place upgrades and preserves user data.

---

## Contributing & Third-Party Notices

- Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md).
- Third-party libraries, models, and licenses are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- Release history is tracked in [CHANGELOG.md](CHANGELOG.md).

## License

AETHER is free, open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text.

## Disclaimer

AETHER is an independent, open-source media player created for educational and personal listening purposes. It hosts no media, contains no ads or paywalls, and has no affiliation with any third-party streaming platform. See [DISCLAIMER.md](DISCLAIMER.md) for full details.
