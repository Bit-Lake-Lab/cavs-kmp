# Contributing to cavs-kmp

Thank you for helping. This repository is the Kotlin Multiplatform SDK for the CAVS Mesh
on-device AI runtime: the Kotlin code, its build, its tests, a Compose layer, samples and docs.
The runtime itself is not developed here. It ships as prebuilt binaries
([LICENSE-BINARIES.md](LICENSE-BINARIES.md)), so you can build, test and change everything in this
repository without access to the runtime's source.

## What you need

| for | what |
|---|---|
| everything | JDK 21 to run Gradle (the code targets Java 11), Git, Bash, `curl` |
| Android | the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`), platform 37 |
| iOS | macOS with Xcode (the iOS targets build only on a Mac) |
| fetching the binaries | the GitHub CLI (`gh`) logged in, or `GITHUB_TOKEN`, while the repository is private |

The Gradle wrapper (`./gradlew`) downloads the right Gradle version.

## Build

```sh
git clone <this repository> && cd cavs-kmp
./gradlew :cav-models:jvmTest :cav-runtime:jvmTest :cav-compose:jvmTest   # compiles and runs the unit tests
```

That works on a fresh clone: without the runtime's binaries everything compiles, and the tests
that need the runtime are skipped (they say so). To run the runtime too, fetch its binaries:

```sh
scripts/fetch-natives.sh                  # every platform, for the version in gradle.properties
scripts/fetch-natives.sh --platform jvm   # only the desktop libraries (also: android, ios)
```

The script downloads the bundles attached to the GitHub Release of that version, checks their
SHA-256 sums and that they were built from the runtime commit in
[natives/MESH_COMMIT](natives/MESH_COMMIT), and copies them where the build reads them. They are
gitignored; never commit them.

## Test

| command | what it runs | needs |
|---|---|---|
| `./gradlew :cav-models:jvmTest` | the catalog, `DeviceFit` | nothing |
| `./gradlew :cav-runtime:jvmTest` | the JSON mapping; the runtime scenarios when configured | the binaries and a model source for the scenarios |
| `./gradlew :cav-compose:jvmTest` | the Compose state holders and the chat list (desktop UI tests) | nothing |
| `cd samples/compose-chat && ./gradlew :composeApp:jvmTest` | the sample's first screen; the whole sample against a model source when configured | the binaries and a model source for the end-to-end test |
| `./gradlew :cav-runtime:iosSimulatorArm64Test` | the same on an iOS simulator | macOS, a booted simulator named by `cavs.ios.simulator` |
| `./gradlew :cav-runtime:connectedAndroidTest` | the same on an Android device or emulator | a device |

The runtime scenarios pull real models from a model source (a CAVS DB repository) named by
environment variables; [docs/guides/testing.md](docs/guides/testing.md) lists them.

Before you open a pull request, run at least the `jvmTest` tasks above, and compile the
targets your change touches (`./gradlew :cav-runtime:compileKotlinIosSimulatorArm64` on a Mac,
`./gradlew :cav-runtime:assembleRelease` for Android).

## Change the code

- Kotlin official code style (`kotlin.code.style=official`).
- Every public declaration has KDoc: it is the API reference (`./gradlew dokkaGenerate` writes
  it to `build/dokka/html` and warns about anything undocumented).
- The SDK is a thin layer over the runtime's C interface: requests and answers cross it as JSON
  (`mesh/src/commonMain/.../internal/Codec.kt`). A change to what crosses it starts with
  [docs/API.md](docs/API.md).
- Keep the public API source compatible inside a minor version: new parameters get defaults, new
  fields go last ([docs/VERSIONING.md](docs/VERSIONING.md)).
- Add a line to [CHANGELOG.md](CHANGELOG.md) under "Unreleased".
- Tests: unit tests for anything that does not need the runtime; a scenario in
  `mesh/src/commonTest` for anything that does.

## Pull requests

- One topic per pull request, from a branch named after it (`feat/…`, `fix/…`, `docs/…`).
- Say what changed and why, and what you ran to check it.
- Do not commit model files, keys, tokens or the runtime's binaries (`.gitignore` covers the
  usual ones).

## Changes to the runtime

Bugs or requests that are about the runtime itself (a model that answers wrongly, speed,
memory, a crash inside the native library) are welcome as issues here; describe what you ran and
what you saw. Maintainers move them to where the runtime is developed.

## Licence

Contributions to this repository are licensed under the Apache License 2.0
([LICENSE](LICENSE)), as section 5 of that licence says.

## Conduct

Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).
