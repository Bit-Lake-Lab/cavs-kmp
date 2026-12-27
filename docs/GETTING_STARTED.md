# Getting started

This page adds CAVS KMP to an app: where the artifacts come from, the Gradle lines for each
kind of project, and what each platform needs. For what the SDK does once it is in, see
[How it works](HOW_IT_WORKS.md); for a running app, the
[Compose chat sample](../samples/compose-chat).

## The artifacts

| Artifact | What | Depends on |
| --- | --- | --- |
| `com.bitlakelab:cav-runtime` | the runtime: models pulled, verified and run on the device | `kotlinx-coroutines-core` |
| `com.bitlakelab:cav-models` | the model catalog an app offers, and whether a model fits the device | Ktor client, `kotlinx-serialization-json` |
| `com.bitlakelab:cav-compose` | Compose Multiplatform state holders and a chat list | `cav-runtime`, Compose runtime, foundation, UI |

They are Kotlin Multiplatform libraries: in `commonMain`, Gradle's module metadata picks the
Android, desktop JVM or iOS variant for each target. The per-target artifacts exist too
(`cav-runtime-android`, `cav-runtime-jvm`, `cav-runtime-iosarm64`, `cav-runtime-iossimulatorarm64`, and the same for the
others) for builds that are not Kotlin Multiplatform. Each version pins one build of the runtime;
see [Compatibility](COMPATIBILITY.md).

The examples use `0.2.0`; use the newest version in the [changelog](../CHANGELOG.md).

### Before 0.2.0

Up to 0.1.30 the same libraries were `com.bitlakelab.cavs:mesh`, `com.bitlakelab.cavs:models` and
`com.bitlakelab.cavs:compose`. 0.2.0 renames the artifacts only: the Kotlin packages and classes
(`com.bitlakelab.cavs.mesh.CavsMesh`...) do not change, so moving to 0.2.0 is a change of
coordinates in the build files.

## Where the artifacts come from

### Maven Central

Every release from 0.1.30 is on Maven Central, signed by Bit Lake Lab (key
`129E676353E88CEC8BBF92D875C182E6AA661F67`). `mavenCentral()` is enough; no token is needed:

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

### GitHub Packages

Versions up to 0.1.29 (`com.bitlakelab.cavs:*`) are only in this repository's GitHub Packages,
which asks for a token even
to read: a personal access token with `read:packages`. `gh auth token` prints one when `gh` is
logged in with that scope; `gh auth refresh -s read:packages` adds the scope.

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://maven.pkg.github.com/Bit-Lake-Lab/cavs-kmp") {
            content { includeGroup("com.bitlakelab.cavs") }
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR")).get()
                password = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN")).get()
            }
        }
    }
}
```

Put the user and token in `~/.gradle/gradle.properties`, never in the project:

```properties
gpr.user=<your GitHub user>
gpr.key=<a token with read:packages>
```

### mavenLocal

To use a version built from this repository (a change not yet released, or a fork):

```sh
scripts/fetch-natives.sh          # the runtime's binaries, once (see CONTRIBUTING.md)
./gradlew publishToMavenLocal     # ~/.m2/repository/com/bitlakelab/cavs/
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

A version published without the binaries compiles but cannot run the runtime, and an iOS app
that uses it does not link. `scripts/fetch-natives.sh` checks that the binaries match the
version.

## Gradle

### Kotlin Multiplatform (shared code for Android, iOS and desktop)

```kotlin
// shared/build.gradle.kts
kotlin {
    androidTarget()
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation("com.bitlakelab:cav-runtime:0.2.0")
            implementation("com.bitlakelab:cav-models:0.2.0")     // if the app offers a catalog
            implementation("com.bitlakelab:cav-compose:0.2.0")    // if the UI is Compose Multiplatform
        }
    }
}
```

Only these targets are built: `iosX64` (the simulator on Intel Macs), JavaScript, WebAssembly,
watchOS and tvOS are not. A project that declares them can keep the SDK in a source set they do
not share (for example `appleMobileMain` over `iosArm64` and `iosSimulatorArm64`).

### Android only

```kotlin
// app/build.gradle.kts
android {
    defaultConfig {
        minSdk = 24
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }   // the runtime's ABIs
    }
}

dependencies {
    implementation("com.bitlakelab:cav-runtime:0.2.0")
}
```

The `abiFilters` line is optional: without it the app also installs on 32-bit devices, where
the runtime cannot load (`CavsMesh.open` throws). With the `compose` module, the app compiles
against API 37.1 (Compose Multiplatform 1.13 asks for it):

```kotlin
android {
    compileSdk { version = release(37) { minorApiLevel = 1 } }
}
```

### Desktop JVM only

```kotlin
// build.gradle.kts
plugins { kotlin("jvm") version "2.4.21" }

dependencies {
    implementation("com.bitlakelab:cav-runtime:0.2.0")
}
```

### iOS

The `mesh` klib carries the runtime as a static library and tells the linker what it needs, so
the app's Kotlin framework links it with no extra step:

```kotlin
kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true                        // dynamic works as well
            export("com.bitlakelab:cav-runtime:0.2.0") // only if Swift calls the SDK directly
        }
    }
}
```

`export` makes the SDK's classes visible to Swift under their own names; without it Swift sees
only the app's own Kotlin API, which is usually what you want. The deployment target is the
Kotlin/Native default for the Kotlin version you use; the sample targets iOS 17, and earlier
versions are not tested. An Xcode project links the framework as usual (`embedAndSignAppleFrameworkForXcode`, or
CocoaPods / SwiftPM export from the Kotlin plugin).

## What each platform needs

### Android

- `minSdk` 24 or later; devices with `arm64-v8a`, and `x86_64` emulators.
- The `INTERNET` permission, to pull models:

  ```xml
  <uses-permission android:name="android.permission.INTERNET" />
  ```

  The runtime downloads with its own network code, so Android's cleartext-traffic policy does
  not apply to model downloads; it does apply to the app's own HTTP calls, such as the `models`
  module's `CatalogClient` reading a catalog over plain HTTP. Production sources should use
  HTTPS either way.
- **R8 / ProGuard**: nothing to add. The AAR carries consumer rules that keep the classes the
  native library calls by name.
- The data directory: `context.filesDir` (or a directory under it). Do not use the cache
  directory: the system may clear it, and the models would be downloaded again.
- The runtime library (about 55 MB per ABI before compression) goes into the APK or App Bundle.
  Play's App Bundles deliver only the device's ABI.

### iOS

- Devices (`arm64`) and the simulator on Apple silicon.
- The data directory: under Application Support, excluded from iCloud backup:

  ```swift
  var dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
      .appendingPathComponent("cavs")
  try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
  var values = URLResourceValues(); values.isExcludedFromBackup = true
  try dir.setResourceValues(values)
  ```

- `Info.plist`: a model source on the local network needs `NSLocalNetworkUsageDescription`
  (iOS asks the user before any local network traffic). The runtime downloads with its own
  network code, so App Transport Security does not apply to model downloads; it applies to the
  app's own HTTP calls, such as `CatalogClient` reading a catalog over plain HTTP.
- Microphone and camera: the SDK never records or takes pictures. An app that records the sound
  it transcribes, or photographs what it asks about, adds `NSMicrophoneUsageDescription` and
  `NSCameraUsageDescription` (and `NSPhotoLibraryUsageDescription` to read photos) as usual.
- The runtime adds about 160 MB of static library per target to the link; the linker keeps only
  what the app uses.

### Desktop JVM

- JDK 11 or later at run time (the samples use 17+).
- The jar carries the runtime for each operating system it was built for, under
  `natives/<os>-<arch>/`, and unpacks the one for the running machine to
  `<java.io.tmpdir>/cavs-kmp-natives/` the first time:

  | OS | Architecture | Accelerators |
  | --- | --- | --- |
  | macOS | Apple silicon (`darwin-aarch64`) | CPU, GPU (Metal) |
  | Linux | `x86_64`, glibc 2.28 or later | CPU; GPU built in, not yet tested |
  | Windows | `x86_64` | CPU; GPU built in, not yet tested |

  The Linux and Windows libraries are cross-compiled and tested less than the others; see
  [Compatibility](COMPATIBILITY.md).

  `-Dcavs.mesh.library=<file>` loads another build of the library instead.
- The data directory: anywhere the user can write, for example `~/.local/share/<app>` on Linux,
  `~/Library/Application Support/<app>` on macOS, `%LOCALAPPDATA%\<app>` on Windows.
- A packaged app (`jpackage`, Compose's `packageDmg`…) keeps the jar as it is; nothing to add.

## A first call

```kotlin
val mesh = CavsMesh.open(MeshConfig(
    dataDir = dataDir,
    source = "$dataDir/source",
    catalog = "https://cavchat-api.bitlakelab.com/v1/models/catalog",
))

mesh.ensure("smollm-135m").collect { e ->
    if (e is EnsureEvent.Progress) println("${e.phase} ${e.done}/${e.total}")
}
val answer = mesh.chat("smollm-135m", ChatRequest(listOf(ChatMessage.user("Hello!")), maxTokens = 64))
println(answer.text)
mesh.close()
```

`catalog` is Bit Lake Lab's signed model catalog, the one CavChat uses. With it, a model is
named by its catalog id and downloaded from its publisher (Ollama or Hugging Face). `source`
must still name a model source; with the catalog alone, any path will do (nothing needs to be
there). To serve your own models, `source` names a CAVS DB repository
([Where models come from](HOW_IT_WORKS.md#where-models-come-from)). Next:
[How it works](HOW_IT_WORKS.md), then the [guides](guides/).
