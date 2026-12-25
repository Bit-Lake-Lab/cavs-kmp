# CAVS KMP

On-device AI for Kotlin Multiplatform apps: download a model once, verify it, and run it on
the phone or computer — chat with streaming, images and sound, embeddings, speech to text, text
to speech and segmentation — on Android, iOS and the desktop, from one Kotlin API.

```kotlin
val mesh = CavsMesh.open(MeshConfig(dataDir = dataDir, source = modelSource))
mesh.ensure("gemma-3-1b-it").collect { }                    // downloads only what is missing
mesh.chatStream("gemma-3-1b-it", ChatRequest(listOf(ChatMessage.user("Hi!"))))
    .collect { if (it is ChatEvent.Delta) print(it.text) }
```

| Module | Artifact | What |
| --- | --- | --- |
| `mesh` | `com.bitlakelab.cavs:mesh` | the CAVS Mesh runtime: models pulled from a model source, verified, cached and run on the device's CPU or GPU |
| `models` | `com.bitlakelab.cavs:models` | the model catalog an app offers, and whether each model fits the device |
| `compose` | `com.bitlakelab.cavs:compose` | Compose Multiplatform state for downloads and streaming chat, and a chat list that does not jump |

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

1. **A model source.** Models come from a CAVS DB repository, by URL. There is no public one
   yet, so you need access to one; see
   [Where models come from](docs/HOW_IT_WORKS.md#where-models-come-from).

2. **The repository.** The artifacts are in this repository's GitHub Packages, which needs a
   token with `read:packages` even to read. In `~/.gradle/gradle.properties`:

   ```properties
   gpr.user=<your GitHub user>
   gpr.key=<a token with read:packages>
   ```

   ```kotlin
   // settings.gradle.kts
   dependencyResolutionManagement {
       repositories {
           google()
           mavenCentral()
           maven("https://maven.pkg.github.com/Bit-Lake-Lab/cavs-kmp") {
               content { includeGroup("com.bitlakelab.cavs") }
               credentials {
                   username = providers.gradleProperty("gpr.user").get()
                   password = providers.gradleProperty("gpr.key").get()
               }
           }
       }
   }
   ```

3. **The dependency.**

   ```kotlin
   // shared/build.gradle.kts
   kotlin {
       sourceSets {
           commonMain.dependencies {
               implementation("com.bitlakelab.cavs:mesh:0.1.29")
           }
       }
   }
   ```

   Android apps also need `<uses-permission android:name="android.permission.INTERNET" />`.

4. **Use it.** Open one mesh for the app, make a model ready, chat:

   ```kotlin
   val mesh = CavsMesh.open(MeshConfig(dataDir = filesDir.path, source = "https://models.example.com"))

   mesh.ensure("gemma-3-1b-it").collect { e ->
       if (e is EnsureEvent.Progress) println("${e.phase}: ${e.done} of ${e.total}")
   }

   mesh.chatStream("gemma-3-1b-it", ChatRequest(listOf(ChatMessage.user("Write a haiku about rain."))))
       .collect { e -> if (e is ChatEvent.Delta) print(e.text) }
   ```

   `dataDir` is the model cache: a directory the app keeps (`filesDir` on Android, Application
   Support on iOS). Use the same model reference in `ensure` and `chat`.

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

## Working on this repository

```sh
scripts/fetch-natives.sh                      # the runtime's binaries for this version, verified
./gradlew :models:jvmTest :mesh:jvmTest :compose:jvmTest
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

The Kotlin code, scripts and documentation: [Apache-2.0](LICENSE) ([NOTICE](NOTICE)). The CAVS
Mesh runtime binaries: [LICENSE-BINARIES.md](LICENSE-BINARIES.md).
