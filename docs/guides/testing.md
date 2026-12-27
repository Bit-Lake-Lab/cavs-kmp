# Testing

## An app's own tests

The SDK's types are plain Kotlin, and the calls an app makes are a handful of functions, so most
app logic is tested without the runtime by passing those functions in:

```kotlin
class Answerer(private val chatStream: (String, ChatRequest) -> Flow<ChatEvent>) { /* … */ }

// production
Answerer(mesh::chatStream)
// test
Answerer { _, _ -> flowOf(ChatEvent.Delta("Par"), ChatEvent.Delta("is"), ChatEvent.Done(fakeResponse)) }
```

The `compose` module's holders are built that way (`ModelStateHolder(scope, ensure)`,
`ChatState(scope, chatStream, resetSession)`); its own tests are examples
([`compose/src/commonTest`](../../compose/src/commonTest), and a desktop UI test in
[`compose/src/jvmTest`](../../compose/src/jvmTest)).

## Against a local model source

To test with real models, run a CAVS DB server on the development machine with the models
imported, and point the app or the tests at it: `http://127.0.0.1:<port>` from the desktop and
the iOS simulator (they share the Mac's network), `http://10.0.2.2:<port>` from the Android
emulator, or the same `127.0.0.1` URL after `adb reverse tcp:<port> tcp:<port>` on a device.
Setting up the server and importing models is outside this SDK.

The sample's end-to-end test is a compact example: it runs the whole app on the desktop against
such a source ([samples/compose-chat](../../samples/compose-chat#tests)).

## This repository's tests

| Command | What | Needs |
| --- | --- | --- |
| `./gradlew :cav-models:check` | the catalog: JVM, Android unit, iOS simulator, lint | a booted simulator for the iOS part |
| `./gradlew :cav-runtime:jvmTest` | the JSON mapping; the runtime scenarios when configured | the binaries; a model source for the scenarios |
| `./gradlew :cav-runtime:iosSimulatorArm64Test` | the same on the iOS simulator | a booted simulator named by `cavs.ios.simulator` |
| `./gradlew :cav-runtime:connectedAndroidTest` | the same on a device or emulator | a device; arguments below |
| `./gradlew :cav-compose:jvmTest` | the Compose state holders and the chat list | nothing |

`cavs.ios.simulator` in `gradle.properties` names the simulator (`-Pcavs.ios.simulator=<name>`
for another).

### The runtime scenarios

`mesh/src/commonTest/.../MeshScenarios.kt` (catalog, ensure and its cancellation, chat,
streaming and its cancellation, session reuse, tool calls, embeddings, the unsupported calls,
remove; an image and a sound on Gemma 4) and `SpeechScenarios.kt` (speech, segmentation, media
embeddings) run against a model source named by the environment (desktop and simulator) or by
instrumentation arguments (Android), and are skipped without it:

| Variable | What |
| --- | --- |
| `CAVS_KMP_TEST_SOURCE` | the model source: a server's URL (`http://127.0.0.1:8791`, or `…/r/<repo>`), the URL of a static export, or a local path |
| `CAVS_KMP_TEST_TOKEN` | a token that can read it |
| `CAVS_KMP_TEST_REQUIRES` | a requirement on what is pulled: `signed-by <hex key>` |
| `CAVS_KMP_TEST_MODEL` | a small chat model (`smollm2-135m-instruct@v1`) |
| `CAVS_KMP_TEST_GEMMA3` | Gemma 3 270M (`gemma-3-270m-it@v1`), chatted with as well |
| `CAVS_KMP_TEST_FUNCTIONGEMMA` | FunctionGemma 270M (`functiongemma-270m-it@v1`), for tool calls |
| `CAVS_KMP_TEST_EMBED` | a model to embed with (the chat model when unset) |
| `CAVS_KMP_TEST_FILE` | a file object of the source to read with `readFile` (`cavchat/catalog.json`) |
| `CAVS_KMP_TEST_CATALOG` | a catalog v5 signed with the hub key, a URL or a path (the backend's, or a test catalog); with `CAVS_KMP_TEST_CATALOG_MODEL`, a small model of it (`qwen3-0.6b-gguf`), the catalog scenario installs that model from its publisher, chats, removes it and installs it again (it downloads the model twice); on Android the catalog must be a URL the device reaches |
| `CAVS_KMP_TEST_GEMMA4` | Gemma 4 E2B imported with its vision and audio parts (`gemma-4-e2b-it@v1`), for the media tests; they print the process's memory as the model loads and reads |
| `CAVS_KMP_TEST_IMAGE`, `CAVS_KMP_TEST_AUDIO` | other files for them (default: `mesh/src/commonTest/resources/media`, which the Android test APK carries as assets) |
| `CAVS_KMP_TEST_SEGMENT` | an interactive segmenter (`magic-touch@v1`) |
| `CAVS_KMP_TEST_EMBED_MEDIA` | a model that embeds images and sounds (`embeddinggemma-2@v1`) |
| `CAVS_KMP_TEST_TRANSCRIBE` | speech to text (`parakeet-tdt-0.6b-v3@v1`) |
| `CAVS_KMP_TEST_SPEAK` | text to speech (`kokoro-82m@v1`, `pocket-tts-english@v1` or `phonon-31m-en@v1`); read back with the transcriber when both are set |

The speech, segmentation and media embedding scenarios need the source and any of the last
four (or `CAVS_KMP_TEST_EMBED` with a text embedder such as `embeddinggemma-300m@v1`, which
must refuse an image); they need no chat model. Their inputs are made for the tests
(`TestMedia.kt`: a PNG of a disc and a rectangle, a WAV made with macOS `say`).

Desktop and simulator (the Gradle task passes these variables to the simulator):

```sh
export CAVS_KMP_TEST_SOURCE=http://127.0.0.1:8791
export CAVS_KMP_TEST_TOKEN="$(cat <token file>)"   # read it where it is used; do not echo it
export CAVS_KMP_TEST_REQUIRES="signed-by <hex key>"
export CAVS_KMP_TEST_MODEL=smollm2-135m-instruct@v1
export CAVS_KMP_TEST_GEMMA4=gemma-4-e2b-it@v1
./gradlew :cav-runtime:jvmTest :cav-runtime:iosSimulatorArm64Test
```

Android: forward the port, then pass the same names as instrumentation arguments. `am
instrument` splits arguments at spaces, so write the requirement as `signed-by+<hex key>` (the
test turns `+` back into a space). The device test runs the core path with
`CAVS_KMP_TEST_MODEL`, and the media test with `CAVS_KMP_TEST_GEMMA4` when it is passed.

```sh
adb -s emulator-5554 reverse tcp:8791 tcp:8791   # or use http://10.0.2.2:8791 on an emulator
ANDROID_SERIAL=emulator-5554 ./gradlew :cav-runtime:connectedAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_SOURCE=http://127.0.0.1:8791 \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_TOKEN="$(cat <token file>)" \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_REQUIRES=signed-by+<hex key> \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_MODEL=smollm2-135m-instruct@v1
```

Results: `mesh/build/test-results/` (desktop, simulator) and
`mesh/build/outputs/androidTest-results/connected/` (device). The scenarios print what they saw
(timings, device, reused tokens) to the test output, or to logcat's `System.out` on Android.
