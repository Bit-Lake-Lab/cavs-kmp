# Changelog

All notable changes to the SDK. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow the policy in [docs/VERSIONING.md](docs/VERSIONING.md). "Runtime" is the CAVS Mesh
runtime commit the prebuilt binaries come from ([docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)).

## [Unreleased]

### Added

- `LICENSE` (Apache-2.0) and `NOTICE` for the SDK's source; `LICENSE-BINARIES.md` (draft) for the
  prebuilt runtime binaries.
- `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, issue and pull request templates, and
  `docs/OPEN_SOURCE_CHECKLIST.md`.
- `scripts/fetch-natives.sh`: downloads the runtime's prebuilt binaries for a release from this
  repository's GitHub Releases and verifies their SHA-256 sums, so the SDK builds and its tests
  run without access to the runtime's source. `scripts/package-natives.sh` makes those bundles.

### Changed

- `scripts/build-natives.sh` (maintainers) no longer has a default runtime repository: set
  `CAVS_MESH_DIR` or `CAVS_MESH_REPO`.

## [0.1.7] - 2026-12-18

Runtime `838b588`.

### Fixed

- Android: a GPU that fails while running a model no longer aborts the app. The call fails with
  `MESH-E-ENGINE` ("the GPU failed: …") and the model is unloaded.
- No runtime panic crosses into Kotlin: it surfaces as `CavsMeshException` with code
  `MESH-E-INTERNAL`.

### Added

- Android: the runtime's log goes to logcat under the tag `cavs-mesh`.

## [0.1.6] - 2026-12-18

Runtime `2ffd0bd`.

### Changed

- Lower memory use on Apple GPUs (Metal) while a model is loaded.
- The vision and audio parts of a multimodal model are made ready with the first image or sound,
  not when the model loads: a text-only chat loads faster and uses less memory.
- Gemma 4 E4B runs on the GPU of the iOS simulator; warm loads are faster.

### Added

- The media test scenario reports the process's memory as the model loads and reads an image and
  a sound.

## [0.1.5] - 2026-12-18

Runtime `119545f`.

### Added

- Two more text-to-speech models behind `speak`: Kyutai's Pocket TTS (one model per language,
  seven languages) and Gradium's Phonon 31M. Both refuse a `speed` other than 1.

## [0.1.4] - 2026-12-18 (not published)

Runtime `e42fb4c`. Merged and superseded by 0.1.5 before it was published.

### Added

- Gemma 3n E2B and E4B (text) on the native engine.

## [0.1.3] - 2026-12-18

Runtime `ede93fa`. Includes 0.1.2, which was not published on its own.

### Changed

- A pulled model takes about its own size on the device (no second copy); `installed()` reports
  it in `bytesOnDisk`.
- Gemma 4's vision part runs on the GPU.

### Fixed

- A rebuilt runtime library with an unchanged header now rebuilds the iOS klibs.

## [0.1.2] - 2026-12-18 (not published)

Runtime `858e517`.

### Added

- `transcribe` (Parakeet TDT v3) with optional word timestamps (`Transcript.words`).
- `speak` (Kokoro 82M).
- `segment` with taps (`Point`) or strokes (`Stroke`, `Brush`: positive, negative, lasso);
  `Mask.coverage`.
- `embedParts` takes sounds as well as images (EmbeddingGemma 2).
- Speech and segmentation test scenarios on the desktop, the iOS simulator and Android.

## [0.1.1] - 2026-12-18

Runtime `b193f57`.

### Added

- Images and sound in chat: `Part.Image` (PNG, JPEG, WebP; `ImageDetail` Auto, Low, High) and
  `Part.Audio` (WAV), for models that take them (Gemma 4); `Timings.imageMs` and `audioMs`.
- A media test scenario on every platform.

## [0.1.0] - 2026-12-18

Runtime `650b48c` (runtime version 0.6.0).

### Added

- `com.bitlakelab.cavs:mesh`: `CavsMesh` for Android (arm64-v8a, x86_64), iOS (arm64, simulator
  arm64) and the desktop JVM (macOS arm64, Linux x86-64, Windows x86-64): `catalog`, `ensure` with
  progress, `installed`, `remove`, `unload`, `chat`, `chatStream`, tool calls, sessions, `embed`,
  `embedParts`, `resetSession`, `deviceInfo`.
- `com.bitlakelab.cavs:models`: `ModelCatalog`, `CatalogClient`, `DeviceFit`.
- Published to GitHub Packages and `mavenLocal`.

[Unreleased]: https://github.com/orelvis15/cavs-kmp/compare/v0.1.7...HEAD
[0.1.7]: https://github.com/orelvis15/cavs-kmp/releases/tag/v0.1.7
[0.1.6]: https://github.com/orelvis15/cavs-kmp/compare/da62433...432d615
[0.1.5]: https://github.com/orelvis15/cavs-kmp/compare/8b198e5...da62433
[0.1.4]: https://github.com/orelvis15/cavs-kmp/compare/c300e2d...8b198e5
[0.1.3]: https://github.com/orelvis15/cavs-kmp/compare/8f55580...c300e2d
[0.1.2]: https://github.com/orelvis15/cavs-kmp/compare/6810cba...8f55580
[0.1.1]: https://github.com/orelvis15/cavs-kmp/compare/6d78724...6810cba
[0.1.0]: https://github.com/orelvis15/cavs-kmp/commits/6d78724
