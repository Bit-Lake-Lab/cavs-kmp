# cavs-kmp

Kotlin Multiplatform SDK for BitLake Lab's on-device AI stack — Android, iOS and desktop JVM:

- `com.bitlakelab.cavs:mesh` — the CAVS Mesh runtime: models pulled from a CAVS DB repository,
  verified, and run on the device by the mesh's own engine (CPU; GPU through Metal or Vulkan).
- `com.bitlakelab.cavs:models` — the model catalog an app offers, and whether each model fits
  the device.

The contract between the runtime, this SDK and the apps is [docs/API.md](docs/API.md).

## Using it in an app

The packages are in this repository's GitHub Packages (private: a token with `read:packages`
that can see the repository is needed).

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
        }
        mavenLocal() // after ./gradlew publishToMavenLocal here
    }
}

// shared/build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("com.bitlakelab.cavs:mesh:0.1.0")
            implementation("com.bitlakelab.cavs:models:0.1.0")
        }
    }
}
```

`gpr.user` / `gpr.key` go in `~/.gradle/gradle.properties` (the key: `gh auth token`, or a
personal access token with `read:packages`).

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
  step. The klib asks the linker for the system frameworks the runtime uses: Foundation,
  CoreFoundation, Security, SystemConfiguration, Metal, QuartzCore, CoreGraphics, plus
  `libiconv` and `libc++`. An Xcode project that links the Kotlin framework needs nothing more.
  Models are large: keep `dataDir` under Application Support (not Caches) and exclude it from
  iCloud backup.

## The runtime's binaries

They are built from cavs-mesh (`orelvis15/cavs-mesh`) at the commit in
[natives/MESH_COMMIT](natives/MESH_COMMIT) and are not kept in git:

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

## Building, testing, publishing

```sh
./gradlew :models:check                 # the catalog, on every target
./gradlew :mesh:jvmTest                 # JSON mapping; the runtime scenarios when configured
./gradlew :mesh:iosSimulatorArm64Test   # on the simulator named by cavs.ios.simulator
ANDROID_SERIAL=emulator-5554 ./gradlew :mesh:connectedAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_SOURCE=http://10.0.2.2:8787/r/gallery \
  -Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_MODEL=smollm2-135m-instruct@v1
./gradlew publishToMavenLocal
GITHUB_ACTOR=… GITHUB_TOKEN=$(gh auth token) ./gradlew publishAllPublicationsToGitHubPackagesRepository
```

The runtime scenarios (`mesh/src/commonTest/.../MeshScenarios.kt`) run against a CAVS DB
repository named by the environment (desktop and simulator) or by instrumentation arguments
(Android), and are skipped without it:

| variable | what |
|---|---|
| `CAVS_KMP_TEST_SOURCE` | the repository: `http://127.0.0.1:8787/r/<repo>` (`cavsdb serve`) or a path |
| `CAVS_KMP_TEST_TOKEN`, `CAVS_KMP_TEST_REQUIRES` | its token; a requirement (`signed-by <hex>`) |
| `CAVS_KMP_TEST_MODEL` | a small chat model (`smollm2-135m-instruct@v1`) |
| `CAVS_KMP_TEST_GEMMA3` | Gemma 3 270M, chatted with as well |
| `CAVS_KMP_TEST_FUNCTIONGEMMA` | FunctionGemma 270M, for tool calls |
| `CAVS_KMP_TEST_EMBED` | a model to embed with (the chat model when unset) |

The iOS simulator shares the Mac's network (`127.0.0.1` reaches the Mac); the Android emulator
reaches it at `10.0.2.2`, or at `127.0.0.1` after `adb -s emulator-5554 reverse tcp:8787 tcp:8787`.
