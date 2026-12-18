# Troubleshooting

## The runtime does not load

| Symptom | Cause | Fix |
| --- | --- | --- |
| `UnsatisfiedLinkError` on Android | a 32-bit device, or the APK built without the runtime's ABI | the runtime supports `arm64-v8a` and `x86_64`; set `abiFilters` to those |
| `UnsatisfiedLinkError` on the desktop | no library for this OS and architecture in the jar | see the supported list in [Compatibility](../COMPATIBILITY.md); `-Dcavs.mesh.library=<file>` loads another build |
| an iOS app does not link: undefined `_cavs_mesh_*` symbols | the SDK was published without the runtime (a local build) | use a released version, or run `scripts/fetch-natives.sh` before `publishToMavenLocal` |
| in this repository, the tests that need the runtime are skipped | no binaries in the checkout | `scripts/fetch-natives.sh` |

## Downloading

| Symptom | Cause | Fix |
| --- | --- | --- |
| `MESH-E-UNAUTHORIZED` | the source wants a token, or the token is wrong or expired | set `MeshConfig.token` |
| `MESH-E-FORBIDDEN` | the token may not read that repository | a token with access |
| `MESH-E-NOT-FOUND` on `ensure` | the source has no such model or version (and the device has none) | check `mesh.catalog()`; names are case-sensitive |
| `MESH-E-CAVS` mentioning a signature | `requires` asks for a signature the model does not have | sign the model with that key on the source, or fix the key |
| `MESH-E-INTEGRITY` | what arrived does not match the source's record | retry; if it persists, the source is serving damaged data |
| Android: `CLEARTEXT communication … not permitted` from `CatalogClient` | a catalog over plain HTTP (model downloads are not affected: the runtime has its own network code) | HTTPS, or a network security configuration for that host |
| iOS: `CatalogClient` fails at once with an App Transport Security error | the same, on iOS | HTTPS, or an ATS exception in `Info.plist` |
| iOS: nothing downloads from a server on the local network | the user declined local network access, or `NSLocalNetworkUsageDescription` is missing | add the key; Settings › Privacy › Local Network |
| the emulator cannot reach `127.0.0.1` | that is the emulator itself | `http://10.0.2.2:<port>`, or `adb reverse` |
| downloads start over | a different `dataDir` each launch (a cache or temporary directory) | a stable directory under the app's own data |

## Running

| Symptom | Cause | Fix |
| --- | --- | --- |
| `MESH-E-NOT-FOUND` "is not ready here; ensure() it first" on `chat` | the model was not ensured, or is named differently than in `ensure` | call `chat` with the exact reference passed to `ensure` |
| `ensure` with `Device.Gpu` fails | no usable GPU, or the driver cannot run the model | catch it and ensure again with `Device.Cpu` |
| `MESH-E-ENGINE` while chatting | the engine failed (often the GPU); the model was unloaded | `ensure` again, perhaps on the CPU |
| `MESH-E-UNSUPPORTED` | an image or sound to a model without that tower, an embedding of an image with a text-only embedder | offer the feature only for models with the capability |
| the app is killed while loading a large model | not enough memory | a smaller model (see `DeviceFit`), a smaller `context`; on iOS the increased-memory-limit entitlement |
| answers are slow on Android | `Auto` runs on the CPU on phones | try `Device.Gpu`; leave `threads` at the default |
| the answer cuts off | `maxTokens`, or the context is full | raise `maxTokens`; start a new session for long conversations |
| a follow-up is as slow as the first message | no `session`, or the session was dropped (more conversations than `named_sessions`) | set `session`; raise `named_sessions` |

## Compose

| Symptom | Cause | Fix |
| --- | --- | --- |
| the chat list jumps or flickers while streaming | items without stable keys, item animations, or text updated on every piece | `ChatMessageList`, or stable keys and `ChatState`'s throttled text |
| the list keeps scrolling down while the user reads above | the list follows unconditionally | `rememberFollowBottom` stops following when the user scrolls back |
| Android build: "requires … compile against version 37.1" | Compose 1.13's AAR metadata | `compileSdk { version = release(37) { minorApiLevel = 1 } }` |

## Reporting a problem

Open an issue with the SDK version (`SDK_VERSION`), `CavsMesh.runtimeVersion`, the platform and
device, the error's code and message, and `mesh.deviceInfo().rawJson`. Security problems go
through [SECURITY.md](../../SECURITY.md), not issues.
