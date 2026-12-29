# CAVS KMP

On-device AI for Kotlin Multiplatform apps: download a model once, verify it, and run it on
the phone or computer — chat with streaming, images and sound, embeddings, speech to text, text
to speech and segmentation — on Android, iOS and the desktop, from one Kotlin API.

```kotlin
val mesh = CavsMesh.open(MeshConfig(
    dataDir = dataDir,                    // the model cache
    source = "$dataDir/source",           // no models of your own: they come from the catalog
    catalog = "https://cavchat-api.bitlakelab.com/v1/models/catalog",
))
mesh.ensure("gemma-3-1b-it").collect { }                    // downloads only what is missing
mesh.chatStream("gemma-3-1b-it", ChatRequest(listOf(ChatMessage.user("Hi!"))))
    .collect { if (it is ChatEvent.Delta) print(it.text) }
```

This is the Kotlin SDK of the **CAV Runtime**. The same runtime is available from Python,
Node.js, Swift, Go, .NET, C and C++: see [Other languages](#other-languages).

| Module | Artifact | What |
| --- | --- | --- |
| `mesh` | `com.bitlakelab:cav-runtime` | the CAV Runtime: models downloaded, verified, cached and run on the device's CPU or GPU |
| `models` | `com.bitlakelab:cav-models` | the model catalog an app offers, and whether each model fits the device |
| `compose` | `com.bitlakelab:cav-compose` | Compose Multiplatform state for downloads and streaming chat, and a chat list that does not jump |

The Kotlin code in this repository is Apache-2.0. The runtime it ships is a closed-source,
prebuilt native library under [its own terms](LICENSE-BINARIES.md).

## Platforms

| Platform | Kotlin target | Accelerators |
| --- | --- | --- |
| Android 7.0+ (`arm64-v8a`; `x86_64` emulators) | `androidTarget` | CPU, GPU (Vulkan or OpenGL ES) |
| iOS devices and the simulator on Apple silicon | `iosArm64`, `iosSimulatorArm64` | CPU, GPU (Metal) |
| macOS on Apple silicon (JVM) | `jvm` | CPU, GPU (Metal) |
| Linux x86-64, Windows x86-64 (JVM) | `jvm` | CPU; GPU built in, not yet tested |

Details, versions and what is not supported: [Compatibility](docs/COMPATIBILITY.md).

## Quick start

1. **Where models come from.** Set `catalog` to Bit Lake Lab's signed model catalog
   (`https://cavchat-api.bitlakelab.com/v1/models/catalog`, the one CavChat uses). A model is then named by its catalog id (`smollm-135m`,
   `gemma-3-1b-it`, `qwen3-4b`...). For each one, the runtime:
   - downloads the weights from their publisher (Ollama or Hugging Face);
   - checks them against the catalog;
   - converts them on the device and caches them.

   `mesh.sourcesCatalog()` lists the models, with what each one can do, its size and its licence.

   `source` is still required. With the catalog alone, any path will do: nothing needs to be
   there. To serve your own models, point `source` at a CAVS DB repository instead
   ([Where models come from](docs/HOW_IT_WORKS.md#where-models-come-from)).

   Each model has its publisher's licence: read it (`mesh.licenseText(id)`) before you ship an
   app that uses it.

2. **The repository.** The artifacts are on Maven Central, so `mavenCentral()` is enough and
   no token is needed:

   ```kotlin
   // settings.gradle.kts
   dependencyResolutionManagement {
       repositories {
           google()
           mavenCentral()
       }
   }
   ```

   Before 0.2.0 the artifacts were `com.bitlakelab.cavs:mesh`, `:models` and `:compose` (0.1.30
   on Maven Central, earlier versions only in GitHub Packages); see
   [Getting started](docs/GETTING_STARTED.md#before-020).

3. **The dependency.**

   ```kotlin
   // shared/build.gradle.kts
   kotlin {
       sourceSets {
           commonMain.dependencies {
               implementation("com.bitlakelab:cav-runtime:0.2.3")
           }
       }
   }
   ```

   Android apps also need `<uses-permission android:name="android.permission.INTERNET" />`.

4. **Use it.** Open one mesh for the app, make a model ready, chat:

   ```kotlin
   val dataDir = filesDir.path              // Android; Application Support on iOS, see below
   val mesh = CavsMesh.open(MeshConfig(
       dataDir = dataDir,
       source = "$dataDir/source",
       catalog = "https://cavchat-api.bitlakelab.com/v1/models/catalog",
   ))

   mesh.ensure("smollm-135m").collect { e ->  // about 100 MB; try gemma-3-1b-it next
       if (e is EnsureEvent.Progress) println("${e.phase}: ${e.done} of ${e.total}")
   }

   val request = ChatRequest(listOf(ChatMessage.user("Write a haiku about rain.")), maxTokens = 64)
   mesh.chatStream("smollm-135m", request)
       .collect { e -> if (e is ChatEvent.Delta) print(e.text) }
   ```

   `dataDir` is the model cache: a directory the app keeps (`filesDir` on Android, Application
   Support on iOS, the user's data folder on the desktop). Use the same model id in `ensure` and
   `chat`. The first `ensure` downloads; later ones load from the cache, offline too.

5. **Or start from the sample**: [samples/compose-chat](samples/compose-chat), a Compose
   Multiplatform chat app for Android, iOS and the desktop.

More, platform by platform (desktop JVM only, Android only, iOS frameworks, R8, `Info.plist`):
[Getting started](docs/GETTING_STARTED.md).

## Documentation

- [Getting started](docs/GETTING_STARTED.md): adding the SDK to an app, per platform.
- [How it works](docs/HOW_IT_WORKS.md): models, downloads, verification, the cache and offline
  use, CPU and GPU, memory, threads, errors.
- [Guides](docs/guides/): [chat and streaming](docs/guides/chat-and-streaming.md),
  [images and sound](docs/guides/multimodal.md), [embeddings](docs/guides/embeddings.md),
  [speech](docs/guides/speech.md), [segmentation](docs/guides/segmentation.md),
  [catalog and device fit](docs/guides/catalog-and-device-fit.md),
  [model management](docs/guides/model-management.md),
  [configuration](docs/guides/configuration.md), [Compose](docs/guides/compose.md),
  [testing](docs/guides/testing.md), [troubleshooting](docs/guides/troubleshooting.md),
  [FAQ](docs/guides/faq.md).
- API reference: KDoc on every public declaration; `./gradlew dokkaGenerate` writes the HTML
  to `build/dokka/html`.
- [API contract](docs/API.md): the Kotlin API and the runtime's C interface in one page.
- [Compatibility](docs/COMPATIBILITY.md), [Versioning](docs/VERSIONING.md),
  [Changelog](CHANGELOG.md), [Roadmap](docs/ROADMAP.md).

## Other languages

The CAV Runtime has SDKs for other languages in
[Bit-Lake-Lab/cav-runtime-sdks](https://github.com/Bit-Lake-Lab/cav-runtime-sdks). They use the
same runtime, the same catalog and the same model cache layout:

| Language | Install |
| --- | --- |
| Python 3.9+ | `pip install cav-runtime` |
| Node.js 20+ | `npm install @bitlakelab/cav-runtime` |
| Swift (macOS 13+, iOS 15+) | Swift Package `https://github.com/Bit-Lake-Lab/cav-runtime-sdks` |
| Go 1.25+ | `go get github.com/Bit-Lake-Lab/cav-runtime-sdks/go` |
| .NET 8+ | `dotnet add package BitLakeLab.Cav.Runtime` |
| C, C++17 | archives on the [releases](https://github.com/Bit-Lake-Lab/cav-runtime-sdks/releases) |

## Working on this repository

```sh
scripts/fetch-natives.sh                      # the runtime's binaries for this version, verified
./gradlew :cav-models:jvmTest :cav-runtime:jvmTest :cav-compose:jvmTest
./gradlew publishToMavenLocal                 # to try a change in an app
```

Without the binaries everything compiles and the tests that need the runtime are skipped.

### The runtime's binaries

The runtime is pinned by commit in [natives/MESH_COMMIT](natives/MESH_COMMIT) and kept out of
git. Each release of this repository carries them, prebuilt and checksummed, as GitHub Release
assets:

```sh
scripts/fetch-natives.sh                   # every platform, for VERSION_NAME in gradle.properties
scripts/fetch-natives.sh --platform jvm    # only the desktop libraries (also: android, ios)
scripts/fetch-natives.sh --version 0.1.7   # another release's (from 0.1.7 on)
```

It checks each archive against the release's `SHA256SUMS`, each file against the archive's own
sums, and that the archive was built from `natives/MESH_COMMIT`. The binaries land in:

| Platform | Path |
| --- | --- |
| Android | `mesh/src/androidMain/jniLibs/{arm64-v8a,x86_64}/libmesh_ffi.so` |
| desktop | `mesh/src/jvmMain/resources/natives/<os>-<arch>/` |
| iOS | `mesh/natives/{ios-arm64,ios-simulator-arm64}/libmesh_ffi.a` |
| header | `mesh/src/nativeInterop/cinterop/cavs_mesh.h` (with `cavs_mesh.def` beside it) |

Maintainers with access to the runtime's source build them instead:

```sh
CAVS_MESH_DIR=<runtime checkout at that commit> scripts/build-natives.sh
CAVS_MESH_REPO=<runtime git URL> scripts/build-natives.sh   # clones into .natives/ (gitignored)
scripts/build-natives.sh --no-build                         # place what the checkout already built
scripts/package-natives.sh                                  # the release archives, from what is placed
```

To move to a new runtime build: `scripts/bump-natives.sh <runtime ref> [new SDK version]`
writes `natives/MESH_COMMIT` (and `VERSION_NAME`) and builds and places the binaries; update
`cavs_mesh.def` if the library's link needs changed, and `docs/API.md` and the mapping in
`mesh/src/commonMain` if the C interface did; run the tests against a model source
([Testing](docs/guides/testing.md)); then release ([Publishing](docs/PUBLISHING.md)).

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to propose changes, and
[SECURITY.md](SECURITY.md) to report a vulnerability.

## Licence

The Kotlin code, scripts and documentation: [Apache-2.0](LICENSE) ([NOTICE](NOTICE)). The runtime
binaries: [LICENSE-BINARIES.md](LICENSE-BINARIES.md). You may use them free of charge, commercially
too, and ship them unmodified inside your applications, with the
[third-party notices](THIRD-PARTY-NOTICES.txt). Each model has its publisher's licence.
