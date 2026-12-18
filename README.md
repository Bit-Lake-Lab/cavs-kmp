# cavs-kmp

Kotlin Multiplatform SDK for BitLake Lab's on-device AI stack — Android, iOS and desktop JVM:

- `com.bitlakelab.cavs:mesh` — the CAVS Mesh runtime: models pulled from a CAVS DB repository,
  verified, and run on the device by the mesh's own engine (CPU; GPU through Metal or Vulkan).
- `com.bitlakelab.cavs:models` — the model catalog an app offers, and whether each model fits
  the device.

The contract between the runtime, this SDK and the apps is [docs/API.md](docs/API.md).

## Using it in an app

Coordinates: `com.bitlakelab.cavs:mesh:0.1.7` and `com.bitlakelab.cavs:models:0.1.7` (Gradle
module metadata picks the Android, JVM or iOS variant; the per-target artifacts are
`mesh-android`, `mesh-jvm`, `mesh-iosarm64`, `mesh-iossimulatorarm64`, and the same for
`models`).

### From GitHub Packages

The packages are in this repository's GitHub Packages. The repository is private, so reading
them needs a token that can see it, with `read:packages` (`gh auth token` works when `gh` is
logged in with that scope; `gh auth refresh -s read:packages` adds it).

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://maven.pkg.github.com/orelvis15/cavs-kmp")
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).get()
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).get()
            }
            content { includeGroup("com.bitlakelab.cavs") }
        }
    }
}

// shared/build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.bitlakelab.cavs:mesh:0.1.7")
            implementation("com.bitlakelab.cavs:models:0.1.7")
        }
    }
}
```

`gpr.user` / `gpr.key` go in `~/.gradle/gradle.properties`, or pass them per build:
`GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) ./gradlew build`. Keep the token out of the
project's files.

### From mavenLocal

To try a change before it is published, publish this repository to `~/.m2` and put
`mavenLocal()` first in the app's repositories (same dependencies as above):

```sh
scripts/build-natives.sh            # the runtime's binaries; see below
./gradlew publishToMavenLocal       # ~/.m2/repository/com/bitlakelab/cavs/{mesh,models}*/0.1.7
```

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenLocal { content { includeGroup("com.bitlakelab.cavs") } }
        google()
        mavenCentral()
    }
}
```

A version published from a checkout without the binaries compiles but cannot run the runtime,
so build them first.

### Usage

```kotlin
val mesh = CavsMesh.open(MeshConfig(dataDir = filesDir, source = "https://models.example/r/gallery"))
mesh.ensure("gemma-4-e4b-it@latest", EnsureOptions(device = Device.Gpu)).collect { e ->
    when (e) {
        is EnsureEvent.Progress -> showProgress(e.phase, e.done, e.total)
        is EnsureEvent.Ready -> ready(e.model)
    }
}
mesh.chatStream("gemma-4-e4b-it@latest", ChatRequest(listOf(ChatMessage.user("Hi")), session = "chat-1"))
    .collect { e -> if (e is ChatEvent.Delta) append(e.text) }
```

Images and sound go in a message as parts, to a model imported with its towers (Gemma 4):

```kotlin
val look = ChatMessage(Role.User, listOf(
    Part.Image(jpegBytes, "image/jpeg", ImageDetail.Low),     // Low 70 tokens, Auto 280, High 560
    Part.Text("What is in this picture?"),
))
val listen = ChatMessage(Role.User, listOf(Part.Audio(wavBytes), Part.Text("Transcribe this.")))
val r = mesh.chat("gemma-4-e2b-it@latest", ChatRequest(listOf(look), session = "photo"))
r.timings.imageMs   // decoding and encoding the image
```

Cancelling the collector of `ensure` or `chatStream` (or the coroutine of `chat`) stops the
native work. Calls run on `Dispatchers.IO`; one `CavsMesh` serves the whole app.

### Per platform

- **Android**: the AAR carries `libmesh_ffi.so` for `arm64-v8a` and `x86_64` (the emulator on an
  Intel host). Its consumer ProGuard rules keep the JNI entry points. The app needs the
  `INTERNET` permission to pull models; `minSdk` 24.
- **Desktop JVM**: the jar carries the library for each platform it was built for under
  `natives/<os>-<arch>/` (`darwin-aarch64`; `linux-x86_64` and `windows-x86_64` when built) and
  unpacks it to `<java.io.tmpdir>/cavs-kmp-natives/` on first use. `-Dcavs.mesh.library=<file>`
  loads another build; with no library in the jar, `java.library.path` is searched.
- **iOS** (`iosArm64`, `iosSimulatorArm64`): the static library is inside the `mesh` klib, so the
  app's framework (`binaries.framework { isStatic = true }` or dynamic) links it with no extra
  step. The klib asks the linker for what the runtime uses (what `rustc` reports for the static
  library): Foundation, CoreFoundation, QuartzCore, Metal, CoreGraphics, `libobjc` and
  `libiconv`. An Xcode project that links the Kotlin framework needs nothing more. The library
  is about 160 MB per iOS target before the app's linker strips it.
  Models are large: keep `dataDir` under Application Support (not Caches) and exclude it from
  iCloud backup.

A pulled model takes about its own size in `dataDir` (Gemma 4 E2B: 2.7 GB): the engine's tensor
files are the only copy, checked against the repository's hashes as they are written; an
interrupted pull resumes where it stopped. `installed()` reports each model's `bytesOnDisk`.
On Metal the GPU reads the weights from those files rather than from a copy, so a loaded model
adds little to the app's memory footprint; the vision and audio towers are made ready with the
first image or sound.

## The runtime's binaries

They are built from cavs-mesh (`orelvis15/cavs-mesh`) at the commit in
[natives/MESH_COMMIT](natives/MESH_COMMIT) and are not kept in git. For SDK 0.1.7 that is
`838b588`: main after the 0.6.0 release, so the runtime still reports 0.6.0, with images and
sound in chat (0.1.1 pinned `b193f57` for them), speech, segmentation and media embeddings
(0.1.2, `858e517`), Gemma 4's vision tower on the GPU and a pulled model kept once on the
device (0.1.3, `ede93fa`), Gemma 3n E2B and E4B (text; 0.1.4, `e42fb4c`), and two more voices
for `speak`: Kyutai's Pocket TTS (seven languages) and Gradium's Phonon 31M (0.1.5,
`119545f`); then the GPU reading its weights from the model's files on Metal instead of copying
them, the towers made ready with the first image or sound, Gemma 4 E4B's output matrix split
past the GPU's largest buffer (it runs on the iOS simulator's GPU), and a faster warm load
(0.1.6, `2ffd0bd`); then Android GPUs: a GPU that fails under a model fails the call with
`MESH-E-ENGINE` ("the GPU failed: …") and unloads the model instead of aborting the app, no
panic crosses the C or JNI boundary (`MESH-E-INTERNAL`; on Android the panic and the runtime's
log go to logcat, tag `cavs-mesh`), and a Pixel 10 Pro's PowerVR GPU runs Gemma 4.

```sh
scripts/build-natives.sh                 # clone/update .natives/cavs-mesh at that commit, build, place
CAVS_MESH_DIR=~/src/cavs-mesh scripts/build-natives.sh   # an existing checkout at that commit
scripts/build-natives.sh --no-build      # place what cavs-mesh's out/sdk/ already holds
scripts/bump-natives.sh origin/main 0.2.0   # pin another commit, rebuild, set the version
```

cavs-mesh's `scripts/build-sdk.sh` builds the C ABI library (`mesh-ffi`) with the native engine
and its GPU path (wgpu: Metal on Apple, Vulkan on Android), without llama.cpp or Candle. It
needs Rust (`rustup`, with the Android and iOS targets), the Android NDK and Xcode.
They land in:

| platform | path |
|---|---|
| Android | `mesh/src/androidMain/jniLibs/{arm64-v8a,x86_64}/libmesh_ffi.so` |
| desktop | `mesh/src/jvmMain/resources/natives/<os>-<arch>/` |
| iOS | `mesh/natives/{ios-arm64,ios-simulator-arm64}/libmesh_ffi.a` |
| header | `mesh/src/nativeInterop/cinterop/cavs_mesh.h` (the cinterop definition is `cavs_mesh.def` beside it) |

Without them everything compiles; the desktop and device tests that need the runtime are
skipped, and linking an iOS executable fails.

### Bumping the runtime

1. `scripts/bump-natives.sh <cavs-mesh ref> [new SDK version]`: resolves the ref, writes
   `natives/MESH_COMMIT`, sets `VERSION_NAME` in `gradle.properties` when a version is given,
   then builds and places the binaries. `CAVS_MESH_DIR=<checkout> scripts/bump-natives.sh <ref>
   <version> --no-build` reuses a checkout whose `out/sdk/` was already built at that commit.
2. Update `mesh/src/nativeInterop/cinterop/cavs_mesh.def` if the C ABI's link needs changed
   (cavs-mesh writes them to `out/sdk/ios-*/link.txt`), and `docs/API.md` and the mapping in
   `mesh/src/commonMain` if the C ABI did.
3. Run every test below against `cavsdb serve`, then open a PR with the new `MESH_COMMIT` (and
   version); publish from `main` after it merges.

## Building, testing, publishing

```sh
./gradlew :models:check                 # the catalog: JVM, Android unit, iOS simulator, lint
./gradlew :mesh:jvmTest                 # JSON mapping; the runtime scenarios when configured
./gradlew :mesh:iosSimulatorArm64Test   # on the simulator named by cavs.ios.simulator
ANDROID_SERIAL=emulator-5554 ./gradlew :mesh:connectedAndroidTest   # arguments below
./gradlew publishToMavenLocal
GITHUB_ACTOR=<user> GITHUB_TOKEN=$(gh auth token) ./gradlew publishAllPublicationsToGitHubPackagesRepository
```

The iOS tests run on a booted simulator named by `cavs.ios.simulator` in `gradle.properties`
(`-Pcavs.ios.simulator=<name>` for another).

### Against `cavsdb serve`

The runtime scenarios (`mesh/src/commonTest/.../MeshScenarios.kt`: catalog, ensure and its
cancellation, chat, streaming and its cancellation, session reuse, tool calls, embeddings, the
unsupported calls, remove; an image and a sound on Gemma 4) run against a CAVS DB repository named by the environment (desktop
and simulator) or by instrumentation arguments (Android), and are skipped without it:

| variable | what |
|---|---|
| `CAVS_KMP_TEST_SOURCE` | the repository: the URL `cavsdb serve` listens on (`http://127.0.0.1:8791`, or `…/r/<repo>` on a multi-repository server), or a local path |
| `CAVS_KMP_TEST_TOKEN` | a token that can read it |
| `CAVS_KMP_TEST_REQUIRES` | a requirement on what is pulled: `signed-by <hex key>` |
| `CAVS_KMP_TEST_MODEL` | a small chat model (`smollm2-135m-instruct@v1`) |
| `CAVS_KMP_TEST_GEMMA3` | Gemma 3 270M (`gemma-3-270m-it@v1`), chatted with as well |
| `CAVS_KMP_TEST_FUNCTIONGEMMA` | FunctionGemma 270M (`functiongemma-270m-it@v1`), for tool calls |
| `CAVS_KMP_TEST_EMBED` | a model to embed with (the chat model when unset) |
| `CAVS_KMP_TEST_GEMMA4` | Gemma 4 E2B imported with its towers (`gemma-4-e2b-it@v1`), for the `media` tests: a red circle (PNG) and a spoken request (WAV); they print the process's memory as the model loads and reads them (physical footprint on macOS and iOS, PSS on Android) |
| `CAVS_KMP_TEST_IMAGE`, `CAVS_KMP_TEST_AUDIO` | other files for them (default: `mesh/src/commonTest/resources/media`, which the Android test APK carries as assets) |
| `CAVS_KMP_TEST_SEGMENT` | an interactive segmenter (`magic-touch@v1`), for `segment` with taps and strokes |
| `CAVS_KMP_TEST_EMBED_MEDIA` | a model that embeds images and sounds (`embeddinggemma-2@v1`), for `embedParts` |
| `CAVS_KMP_TEST_TRANSCRIBE` | speech to text (`parakeet-tdt-0.6b-v3@v1`) |
| `CAVS_KMP_TEST_SPEAK` | text to speech (`kokoro-82m@v1`, `pocket-tts-english@v1` or `phonon-31m-en@v1`); read back with the transcriber when both are set |

Gemma 4 keeps its vision and audio towers when cavs-mesh (at the pinned commit or later)
imports it from its Hugging Face directory:
`cavs-mesh import <gemma-4-E2B-it dir> --type Q4_K_M --tensor-type per_layer_token_embd=Q2_K --tensor-type token_embd=Q4_K --into <repo> --name gemma-4-e2b-it`,
then `cavsdb model sign <repo> gemma-4-e2b-it --key <key>`.

The speech, segmentation and media embedding scenarios (`SpeechScenarios.kt`, the
`speechAndSegmentation` test on every platform) need the repository and any of the last four
(or `CAVS_KMP_TEST_EMBED`, for a text embedder such as `embeddinggemma-300m@v1`, which must
refuse an image); they need no chat model. Their inputs are made for the tests (`TestMedia.kt`: a PNG of a disc
and a rectangle, a WAV of macOS `say`). The models go into the repository with `cavs-mesh
import` (`cavs-mesh import interactive_segmentation.task --into <repo> --name magic-touch`;
`cavs-mesh import <hf dir> --type Q8_0 --into <repo> --name embeddinggemma-2` or
`--name parakeet-tdt-0.6b-v3`).

Desktop and simulator (the simulator shares the Mac's network, and the Gradle task passes these
variables to it):

```sh
export CAVS_KMP_TEST_SOURCE=http://127.0.0.1:8791
export CAVS_KMP_TEST_TOKEN="$(cat <token file>)"   # read it where it is used; do not echo it
export CAVS_KMP_TEST_REQUIRES="signed-by <hex key>"
export CAVS_KMP_TEST_MODEL=smollm2-135m-instruct@v1
export CAVS_KMP_TEST_GEMMA3=gemma-3-270m-it@v1
export CAVS_KMP_TEST_FUNCTIONGEMMA=functiongemma-270m-it@v1
export CAVS_KMP_TEST_GEMMA4=gemma-4-e2b-it@v1
./gradlew :mesh:jvmTest :mesh:iosSimulatorArm64Test
```

Android: forward the port, then pass the same names as instrumentation arguments. `am
instrument` splits arguments at spaces, so write the requirement as `signed-by+<hex key>`
(the test turns `+` back into a space). The device test runs the core path with
`CAVS_KMP_TEST_MODEL`, and the media test with `CAVS_KMP_TEST_GEMMA4` when it is passed.

```sh
adb -s emulator-5554 reverse tcp:8791 tcp:8791   # or use http://10.0.2.2:8791 on an emulator
ANDROID_SERIAL=emulator-5554 ./gradlew :mesh:connectedAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_SOURCE=http://127.0.0.1:8791 \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_TOKEN="$(cat <token file>)" \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_REQUIRES=signed-by+<hex key> \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_MODEL=smollm2-135m-instruct@v1
```

Results: `mesh/build/test-results/` (desktop, simulator) and
`mesh/build/outputs/androidTest-results/connected/` (device); the scenarios print what they saw
(timings, device, reused tokens) to the test output, or to logcat's `System.out` on Android.
