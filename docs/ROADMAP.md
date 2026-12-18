# Roadmap

Ideas for after 0.1.8, roughly in order of value. None is promised or scheduled; an issue is
opened when one is picked up.

## Distribution

- **Hosted model source.** A public source for the models BitLake Lab's apps use, so an app
  works without running a server. Until then, apps bring their own
  ([Where models come from](HOW_IT_WORKS.md#where-models-come-from)).
- **Maven Central.** Publishing is prepared ([Publishing](PUBLISHING.md)); it waits for the
  namespace, the signing key and the final licence terms
  ([Open-source checklist](OPEN_SOURCE_CHECKLIST.md)).
- **Swift Package.** An XCFramework of the Kotlin API for Swift-only apps.

## Tooling

- **A Gradle plugin to bundle a model** in the app (APK asset pack, iOS on-demand resource, or
  a file in the desktop distribution), seeded into `dataDir` on first start so the app works
  offline from the first launch.
- **A Gradle plugin to fetch the runtime's binaries** for a version, replacing
  `scripts/fetch-natives.sh` in builds that consume the SDK from source.
- **A mock runtime** for tests: an in-memory `CavsMesh` with scripted answers, so apps can test
  more than the functions they inject.
- **Continuous integration** for this repository: unit tests, Dokka, the sample's desktop test,
  and the runtime scenarios on a schedule against a test source.

## API

- `Flow`-based progress for `remove` and for several models at once (a download queue that
  survives the app going to the background on Android, through WorkManager).
- A `ChatState` for agents: tool calls run by app-provided functions, with the loop handled.
- Compose helpers for the other tasks: transcription from the microphone, text to speech
  playback, a segmentation overlay.
- Free-space checks before a download, with a clear error.

## Platforms

- `iosX64` (the simulator on Intel Macs), `macosArm64` (native macOS without the JVM),
  `linuxArm64` desktop JVM, and 32-bit Android if there is demand.
- GPU on Linux and Windows desktops, tested.
