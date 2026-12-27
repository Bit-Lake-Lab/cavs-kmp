# Compose chat sample

A small Compose Multiplatform app on Android, iOS and the desktop, built on CAVS KMP and its
`compose` module. It connects to a model source, offers the models there, shows the chosen
model downloading and loading, and chats with it, the answer streaming in.

| File | What it shows |
| --- | --- |
| [`App.kt`](composeApp/src/commonMain/kotlin/com/bitlakelab/cavs/sample/chat/App.kt) | the whole UI, shared: `rememberCavsMesh`, `rememberModelState`, `rememberChatState`, `ChatMessageList` |
| [`Main.kt`](composeApp/src/jvmMain/kotlin/com/bitlakelab/cavs/sample/chat/Main.kt) | the desktop window and its settings |
| [`MainActivity.kt`](composeApp/src/androidMain/kotlin/com/bitlakelab/cavs/sample/chat/MainActivity.kt) | the Android activity |
| [`MainViewController.kt`](composeApp/src/iosMain/kotlin/com/bitlakelab/cavs/sample/chat/MainViewController.kt) and [`iosApp/`](iosApp) | the iOS screen and the Swift app around it |
| [`SampleTest.kt`](composeApp/src/jvmTest/kotlin/com/bitlakelab/cavs/sample/chat/SampleTest.kt) | a desktop UI test, and an end-to-end test against a real model source |

## What you need

- A model source: a CAVS DB repository that holds models, reachable by URL (or a local path on
  the desktop). The sample reads a source, not the catalog. To try models without a source of
  your own, use the catalog as in the [README's quick start](../../README.md#quick-start).
  See [How it works](../../docs/HOW_IT_WORKS.md#where-models-come-from).
- JDK 17 or later (21 recommended); the Android SDK for Android; Xcode 16 or later for iOS.
- The SDK. By default the sample builds this repository's modules from source (Gradle's
  composite build), so it needs the runtime's binaries in this checkout once:

  ```sh
  ../../scripts/fetch-natives.sh
  ```

  To build against published artifacts instead, as an app outside this repository does, set
  `cavs.sdk=maven` (and `cavs.sdk.version`, 0.2.0 or later) in `gradle.properties`. The sample
  then reads `mavenLocal()` first and Maven Central; no token is needed. See
  [Getting started](../../docs/GETTING_STARTED.md).

## Desktop

```sh
./gradlew :composeApp:run
```

The first screen asks for the model source. To skip it, and load a model straight away:

```sh
./gradlew :composeApp:run -Dcavs.sample.source=http://127.0.0.1:8787 -Dcavs.sample.model=gemma-3-1b-it
```

| Setting (`-Dcavs.sample.…` or `CAVS_SAMPLE_…`) | Meaning |
| --- | --- |
| `source` / `SOURCE` | the model source; set, the sample connects at once |
| `token` / `TOKEN` | the source's token, if it needs one |
| `model` / `MODEL` | a model to load at once: `name` (the latest version) or `name@vN` |
| `device` / `DEVICE` | `Cpu`, `Gpu` or `Auto` (the default) |
| `threads` / `THREADS` | CPU threads for the model; by default the runtime picks the fast cores |
| `maxTokens` / `MAX_TOKENS` | the longest answer, in tokens |
| `dataDir` / `DATA_DIR` | where models are kept; `~/.cavs-compose-chat` by default |

## Android

```sh
./gradlew :composeApp:installDebug
```

Then open "CAVS chat". On the emulator, `http://10.0.2.2:8787` reaches a source on the machine
running it; on a device, `adb reverse tcp:8787 tcp:8787` makes `http://127.0.0.1:8787` reach
it. (The runtime downloads with its own network code, so Android's cleartext policy does not
apply to it; an app's own HTTP calls still need HTTPS or a network security configuration.)
To connect and load a model at start:

```sh
adb shell am start -n com.bitlakelab.cavs.sample.chat/.MainActivity \
    --es source http://10.0.2.2:8787 --es model gemma-3-1b-it
```

Models are kept in the app's files directory. On phones, `Auto` runs on the CPU; pick `Gpu` to
use the GPU.

## iOS

```sh
open iosApp/iosApp.xcodeproj
```

Pick a simulator or, with your team in `iosApp/Configuration/Config.xcconfig`, a device, and
run. The Xcode build calls Gradle (`:composeApp:embedAndSignAppleFrameworkForXcode`) for the
Kotlin framework. From the command line, for the simulator:

```sh
cd iosApp
xcodebuild -project iosApp.xcodeproj -scheme iosApp \
    -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
```

The simulator reaches a source on the Mac at `http://127.0.0.1:8787`. To connect at start, set
`CAVS_SAMPLE_SOURCE` and `CAVS_SAMPLE_MODEL` in the scheme's environment (Product › Scheme ›
Edit Scheme › Run › Arguments). The project is generated from `iosApp/project.yml` with
[XcodeGen](https://github.com/yonaskolb/XcodeGen); run `xcodegen` there after changing it.

## Tests

```sh
./gradlew :composeApp:jvmTest
```

`theFirstScreenAsksForASource` needs nothing. `downloadsAModelAndChats` runs the whole sample on
the desktop against a real source and is skipped unless it is given one:

```sh
CAVS_SAMPLE_SOURCE=http://127.0.0.1:8787 CAVS_SAMPLE_MODEL=gemma-3-1b-it \
CAVS_SAMPLE_DATA_DIR=/tmp/cavs-sample CAVS_SAMPLE_MAX_TOKENS=48 \
    ./gradlew :composeApp:jvmTest --tests '*downloadsAModelAndChats*'
```

## Licence

Apache-2.0, as the rest of this repository. The runtime's binaries the app carries are under
[their own terms](../../LICENSE-BINARIES.md).
