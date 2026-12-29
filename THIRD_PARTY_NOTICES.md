# Third-Party Notices

AETHER is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. It uses or interacts with the following third-party open-source software, optional runtime models, and community APIs. All trademarks and copyrights belong to their respective owners.

## Native & AI Inference

| Component | License | Usage |
| --- | --- | --- |
| [llama.cpp](https://github.com/ggml-org/llama.cpp) (`v1.2.0`) & `ggml` | **MIT License** | Compiled locally via NDK/CMake into `libaether_llama.so` (`arm64-v8a` CPU-only) for offline inference. |
| [Qwen2.5-0.5B-Instruct GGUF](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) (`Q4_K_M`) | **Apache License 2.0** | **Not bundled** in this repository or APK. Optionally downloaded directly by the user at runtime for on-device ranking. |

## Kotlin, AndroidX & Networking Libraries

| Component | License |
| --- | --- |
| Kotlin Standard Library, `kotlinx-coroutines`, `kotlinx-serialization` | **Apache License 2.0** |
| AndroidX Core, Activity Compose, Lifecycle, Navigation, Palette, DataStore, Room | **Apache License 2.0** |
| Jetpack Compose BOM, Foundation, Material 3, Material Icons Extended | **Apache License 2.0** |
| AndroidX Media3 (`ExoPlayer`, `HLS`, `Session`, `DataSource`, `Database`, `UI`) | **Apache License 2.0** |
| [Ktor Client](https://ktor.io/) | **Apache License 2.0** |
| [OkHttp](https://square.github.io/okhttp/) | **Apache License 2.0** |
| [Coil 3](https://coil-kt.github.io/coil/) | **Apache License 2.0** |
| [JUnit 4](https://junit.org/junit4/) (test scope only) | **Eclipse Public License 1.0** |

## Optional External Community Services

AETHER does not bundle data from these services; requests are sent directly from the user's device only when the corresponding feature is used:

- **LRCLIB** — optional synchronized lyrics lookup fallback.
- **SponsorBlock** (`ajay.app`) — optional non-music segment skipping when enabled in Settings.
- **GitHub Releases API** — optional update checks against `ksm-la/AETHER` (or user-configured `owner/repo`).

## License Texts

- Apache License 2.0: <https://www.apache.org/licenses/LICENSE-2.0>
- MIT License: <https://opensource.org/licenses/MIT>
- Eclipse Public License 1.0: <https://www.eclipse.org/legal/epl-v10.html>
- GNU General Public License v3.0: see [LICENSE](LICENSE)
