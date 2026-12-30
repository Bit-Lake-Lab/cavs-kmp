# Compatibility

Each SDK version ships one build of the CAVS Mesh runtime, pinned by commit in
[natives/MESH_COMMIT](../natives/MESH_COMMIT). `CavsMesh.runtimeVersion` reports the runtime's
version at run time; `SDK_VERSION` the SDK's.

## SDK and runtime

| SDK | runtime commit | runtime version | published | notes |
|---|---|---|---|---|
| 0.1.27 | `0ad5d9b` | 0.9.19 | yes | Laguna XS.2 under Ollama's names and with tool calls, LFM3-VL images through serve, Nemotron 3 puzzle models |
| 0.1.28 | `9b4a729` | 0.9.20 | yes | Granite 3 tool calls; Qwen 3 Instruct 2507, Magistral Small 2506 and fenced-and-tagged calls fixed |
| 0.2.1 | `9af52bf` | 0.9.22 | yes | The model store on CAVS DB 0.22 |
| 0.2.4 | `c7aa4f3` | 0.13.0 | yes | Calls to one model answered together, a small model guessing ahead, conversations kept on disk |
| 0.2.3 | `c316309` | 0.11.0 | yes | Typed decisions, answers held to JSON, strict functions |
| 0.2.2 | `9af52bf` | 0.9.22 | yes | Same runtime; the final terms of the binaries |
| 0.1.30, 0.2.0 | `9db8843` | 0.9.21 | yes | On Maven Central; 0.2.0 renames the artifacts to `cav-*` |
| 0.1.29 | `9db8843` | 0.9.21 | yes | Granite 3.1 and 3.2 bare JSON calls with their arguments first |
| 0.1.26 | `8d6a175` | 0.9.18 | yes | Laguna XS.2, DeepSeek-OCR, Nemotron 3 Omni (text), LFM3, LFM3-VL, Muse Glimmer |
| 0.1.25 | `68ba758` | 0.9.17 | yes | InternLM 2, Nemotron-Mini, ChatGLM (GLM-4-9B, CodeGeeX4), Falcon, Qwen3-Next |
| 0.1.24 | `5c293d5` | 0.9.16 | yes | `reasoningBudget` in `ChatRequest`; Command R7B's tool calls, FunctionGemma's tools, Qwen2.5-VL, Ollama's own Gemma 3 files |
| 0.1.23 | `04cd0f4` | 0.9.15 | yes | Penalties on repetition in `ChatRequest`; OLMo 3, GLM-OCR, Qwen3-VL, Nemotron-H and Nemotron-H-MoE, GLM-4.7-Flash |
| 0.1.22 | `1fe75bf` | 0.9.14 | yes | 0.1.21 published again (its `mesh-android` is empty) |
| 0.1.21 | `1fe75bf` | 0.9.14 | yes, but `mesh-android` is empty | DeepSeek 2 (latent attention); EXAONE 3.5 and EXAONE Deep |
| 0.1.20 | `8738dab` | 0.9.13 | yes | LFM2, LFM2.5 and LFM2-MoE; LFM2's Python tool calls |
| 0.1.19 | `7c146ad` | 0.9.12 | yes | `CatalogModel.reconvertBytes`; tools in the app's key order (Mistral's templates); everything of 0.1.18 |
| 0.1.18 | `b25ce0a` | 0.9.11 | no (went out as `0.9.11` by mistake; withdrawn) | gpt-oss (MXFP4, attention sinks, Harmony), Command R, Command R7B; templates' `break`/`continue` |
| 0.1.17 | `f1c87ae` | 0.9.10 | yes | Tools on Mistral's models (call ids of nine characters) |
| 0.1.16 | `57a7854` | 0.9.8 | yes | StarCoder, StarCoder 2; Ollama's NVFP4 versions kept install; Qwen 3.5 MXFP8 fixed |
| 0.1.15 | `02bc8c3` | 0.9.7 | yes | `CatalogModel.reconvert`, `InstalledModel.importer`; importer 2 (NVFP4 kept); Mistral 3, Molmo 3, granite3.2-vision; Inkling 2 tools |
| 0.1.14 | `44fbf04` | 0.9.5 | yes | `DeviceInfo.features`, `CatalogModel.missingFeatures`; Ollama's per-tensor and MLX models; LLaVA images |
| 0.1.13 | `3175978` | 0.9.3 | yes | `updateBytes`; `ensure` keeps the version installed; concurrent installs; Gemma 3n images; Gemma tokenizer |
| 0.1.12 | `bf99476` | 0.9.1 | yes | updates with no copy of the model file; projectors only with a claim; Gemma 3's images; tool calls of Llama 3, Mistral, DeepSeek, Qwen 2.5 |
| 0.1.11 | `bb5af19` | 0.8.1 | yes | `update(id)`; `ensure` keeps the version installed; catalog ids in `installed()` |
| 0.1.10 | `8777fcd` | 0.8.0 | yes | models from the backend's catalog v5, from their publishers |
| 0.1.9 | `cf1ce56` | 0.7.0 | yes | `readFile`, static exports, the GPU in packaged desktop apps |
| 0.1.8 | `838b588` | 0.6.0 | yes | the `compose` module, the sample, documentation |
| 0.1.7 | `838b588` | 0.6.0 | yes | Android GPU failures fail the call instead of aborting |
| 0.1.6 | `2ffd0bd` | 0.6.0 | yes | lower memory on Apple GPUs |
| 0.1.5 | `119545f` | 0.6.0 | yes | Pocket TTS, Phonon |
| 0.1.4 | `e42fb4c` | 0.6.0 | no | Gemma 3n |
| 0.1.3 | `ede93fa` | 0.6.0 | yes | includes 0.1.2 |
| 0.1.2 | `858e517` | 0.6.0 | no | speech, segmentation |
| 0.1.1 | `b193f57` | 0.6.0 | yes | images and sound in chat |
| 0.1.0 | `650b48c` | 0.6.0 | yes | first version |

The runtime's binaries for a version are attached to its GitHub Release from 0.1.7 on
(`scripts/fetch-natives.sh --version <version>`); the published artifacts of every version carry
them inside.

## Platforms

Every version so far supports the same platforms:

| platform | Kotlin target | runtime binary | accelerators |
|---|---|---|---|
| Android `arm64-v8a` | `androidTarget` | `libmesh_ffi.so` in the AAR | CPU, GPU (Vulkan or OpenGL ES) |
| Android `x86_64` (emulators on Intel hosts) | `androidTarget` | `libmesh_ffi.so` in the AAR | CPU, GPU (Vulkan or OpenGL ES) |
| iOS devices | `iosArm64` | static library in the klib | CPU, GPU (Metal) |
| iOS simulator on Apple silicon | `iosSimulatorArm64` | static library in the klib | CPU, GPU (Metal) |
| macOS on Apple silicon | `jvm` | `natives/darwin-aarch64/` in the jar | CPU, GPU (Metal) |
| Linux x86-64 (glibc 2.28 or later) | `jvm` | `natives/linux-x86_64/` in the jar | CPU; GPU built in, not yet tested |
| Windows x86-64 | `jvm` | `natives/windows-x86_64/` in the jar | CPU; GPU built in, not yet tested |

The Linux and Windows libraries are built by cross-compilation and are tested less than the
others. Not supported: 32-bit Android ABIs, Intel Macs (`darwin-x86_64`), Linux on ARM
(`linux-aarch64`), the iOS simulator on Intel Macs, watchOS, tvOS, JavaScript and WebAssembly.
`scripts/build-natives.sh` places `darwin-x86_64` and `linux-aarch64` libraries when the
runtime's build produces them, but no release carries them yet.

## Toolchain

| | SDK 0.1.x |
|---|---|
| Kotlin (to consume the SDK) | 2.4 or later |
| Android `minSdk` | 24 |
| Android `compileSdk` the SDK is built with | 37 (`compose`: 37.1) |
| JVM bytecode | Java 11 |
| JDK to run the desktop runtime | 11 or later |
| iOS deployment target | the Kotlin/Native default for the Kotlin version you use |
| Gradle (to build this repository) | the wrapper's version |
| JDK (to build this repository) | 21 |

Apps use the same `kotlinx-coroutines` major version (1.x). The `models` module brings Ktor 3
and `kotlinx-serialization` 1.x. The `compose` module (from 0.1.8) is built against Compose
Multiplatform 1.13 and needs that version or later in the app; on Android, Compose 1.13 asks the
app to compile against API 37.1 (`compileSdk { version = release(37) { minorApiLevel = 1 } }`).
