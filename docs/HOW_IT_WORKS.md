# How it works

What the SDK does on the device, described by what an app sees through the API. The runtime's
own design is not part of this repository and is not described here.

## The pieces

```text
 your app ──► cavs-kmp (this repository, Apache-2.0)
                 mesh     : Kotlin API over the runtime's C interface
                 models   : the app's model catalog, device fit
                 compose  : Compose state holders
                    │
                    ▼
              CAVS Mesh runtime (prebuilt binary, closed source)
                 pulls, verifies, caches and runs models on the device
                    │ HTTPS (or a local path)
                    ▼
              model source: a CAVS DB repository
```

- **cavs-kmp** is the Kotlin code in this repository. It turns Kotlin calls into the runtime's
  JSON calls and back, runs them off the main thread, and maps cancellation and errors.
- **The runtime** is a native library shipped inside the artifacts (`.so` in the AAR, `.dylib`,
  `.so` or `.dll` in the jar, a static library in the iOS klib). Each SDK version pins one build
  of it.
- **The model source** is where models come from: a CAVS DB repository, reached by URL or, on
  desktops, by a local path.

## Where models come from

`MeshConfig.source` names the model source:

- the base URL of a CAVS DB server that serves one repository (`http://127.0.0.1:8787` for a
  server on the same machine);
- `https://host/r/<repo>` for one repository on a server that hosts several;
- the URL of a static export of a repository (`cavsdb export-static`: plain files on any web host
  or object store, from 0.1.9), read as a server is — the same pull of only what is missing, the
  same checks;
- a directory holding a repository (desktop).

`CavsMesh.readFile(key)` reads a file the source publishes beside its models (an app's own
catalog, for instance), from the source each time.

`MeshConfig.token` is sent as a bearer token when the source asks for one.

**There is no public model source yet.** BitLake Lab plans hosted distribution of the models its
apps use; until it is live, an app needs a source of its own: a CAVS DB server with the models
imported into it. Setting one up is not part of this SDK.

[IA Gallery](https://bitlakelab.com), BitLake Lab's app built on this SDK, works this way: its
builds carry the URL of a CAVS DB server (a "hub") that holds the models in its catalog, and its
settings let the user point it at another one. Development builds point at a server on the
developer's machine (`http://127.0.0.1:8787`, or `http://10.0.2.2:8787` from the Android
emulator). Nothing in the SDK is tied to a particular server.

### Models from a catalog (from 0.1.10)

`MeshConfig.catalog` names a signed model catalog (catalog v5): the list of models an app
offers, and for each one where its publisher (Ollama, Hugging Face) serves its files, pinned by
digest. The source then hosts no weights. The runtime checks the catalog against the hub key
built into it and refuses one whose serial goes back; it keeps a copy, so the list and what is
installed work offline.

With a catalog, `ensure(id)` takes a catalog model's id. The runtime then:

1. downloads the files from the publisher (a download stopped part way resumes);
2. checks each file against its digest;
3. converts the files into the device's store, the same format as a source's models;
4. deletes the download;
5. loads the model under the id.

The phases are `resolve`, `download`, `verify`, `convert`, `check`, `cleanup` and `load`. A model
already here downloads nothing.

From 0.1.11, a model installed is loaded at the version installed, even when the catalog has a
newer one. `update(id)` installs the newer one and removes the one before. When the catalog has
the version's tensor index, only the tensors that changed are downloaded; the others are copied
from the version installed. `installed()` lists a catalog model by its id, with
`catalogVersion`. A model installed from a source as `<id>@v1` counts as version 1 of the
catalog model `<id>`.

From 0.1.12 (runtime 0.9.1), such an update goes into the store as its tensors arrive, with no
copy of the model file: it needs the room of what it downloads plus its largest tensor, not of
the file twice. A model's projector (its vision or audio tower) is installed and loaded only
when the catalog's version claims vision or audio; a version that claims neither installs and
runs as text.

From 0.1.13 (runtime 0.9.3), `CatalogModel.updateBytes` says what a model's update would
download on this device. The runtime finds it from the version's index and the tensors here,
fetching the index once. Calls to `ensure` and `update` of one model run one after another,
and a second call gets the first's progress events. `ensure` installs nothing for a model
already installed, even when the next version only adds a file.

From 0.1.14 (runtime 0.9.5), the SDK says what the runtime does. `deviceInfo().features` is
the list `serve`'s `/v1/status` gives (`sources`, `range-install`, `ollama-tensors`,
`ollama-quant`), and `deviceInfo().importer` the importer version. Each `CatalogModel` has
its version's `requires` and `missingFeatures`, what of them this runtime lacks. Offer an
install only for a model that is `installable`; for one with `missingFeatures`, `ensure`
fails with `MESH-E-ENGINE-TOO-OLD`, so show an update of the app in its place.

From 0.1.15 (runtime 0.9.7), a model converted on the device records its importer
(`InstalledModel.importer`). When the catalog's entry asks for a newer one (`importerMin`
above it), its `CatalogModel` has `reconvert`. `ensure` then converts it again from its
source, at the version installed and with an install's events, before it loads; show it as
an update. Only a conversion's output changes; the weights stay what the version names.
`CatalogModel.reconvertBytes` says what that downloads. It is `0` for a GGUF kept as it is,
which is converted again from what the device holds. A quantized version, or a directory, is
downloaded again; ask the user before `ensure` when it is not `0`.

`sourcesCatalog()` lists the models with what is installed and the updates; `licenseText(id)` gives a model's licence before it is installed. Models the catalog
does not list still come from `source`.

### Naming a model

A model is named by a reference:

| Reference | Means |
| --- | --- |
| `gemma-3-1b-it` | the newest version the source has |
| `gemma-3-1b-it@v2` | exactly version 2 |

`mesh.catalog()` lists what the source offers, each model at its newest version
(`RemoteModel.reference` is its `name@vN`). An app that shows models to people usually keeps its
own list instead, with names, descriptions, tasks and defaults: that is the `models` module's
[catalog](guides/catalog-and-device-fit.md).

Models have their own licences (the Gemma terms, Apache-2.0…), separate from this SDK's. An
app that offers a model shows and honours its licence; the `models` catalog records it
(`License`, with `mustAccept` for licences the user must accept before the download).

Call `chat`, `embed` and the others with **the reference you passed to `ensure`**: the runtime
finds a loaded model by that reference, not by the `name@vN` that `EnsureEvent.Ready.model`
reports.

## Making a model ready

`mesh.ensure(reference, options)` is a cold `Flow`: collecting it makes the model ready and
emits progress on the way:

| Phase (`EnsureEvent.Progress.phase`) | What happens | `done` / `total` |
| --- | --- | --- |
| `resolve` | the reference is resolved to a version | steps |
| `fetch` | what is missing on the device is downloaded | bytes |
| `verify` | what was downloaded is checked | steps |
| `materialize` | the files the engine reads are prepared | bytes |
| `load` | the model is loaded into memory | steps |

A `total` of 0 means unknown. The last event is `EnsureEvent.Ready`, with the exact version
(`model`), how much this call downloaded (`bytesFetched`), whether the source was unreachable
(`offline`), the device it runs on and how long loading took.

A model on the device takes about its download size on disk, once: `installed()` reports it as
`bytesOnDisk`.

### Only what is missing is downloaded

- The first `ensure` of a model downloads it. Later ones download nothing (`bytesFetched` 0).
- A new version of a model, or a model that shares weights with one already on the device,
  downloads only what the device does not have yet.
- An interrupted download (the app killed, the network gone, the collector cancelled) resumes
  where it stopped the next time.

### Verification

Everything downloaded is checked against what the source's record of that version promises
before it is used; a mismatch fails with `MESH-E-INTEGRITY` and nothing of it runs.

`MeshConfig.requires` adds requirements that every model must meet on the device. Today:
`signed-by <hex public key>`, which accepts only versions signed with that key. With it, a
source that serves an unsigned or differently signed model cannot get it run, even if the
source itself is compromised. Apps that ship to users should set it.

```kotlin
MeshConfig(dataDir, source, requires = listOf("signed-by 3b6a27bc…"))
```

### Cache and offline use

`MeshConfig.dataDir` is the model cache: the models, the records of what was verified, and which
version each reference resolved to last. Keep the same directory across launches, and keep it
out of directories the system may clear (see [Getting started](GETTING_STARTED.md)).

When the source cannot be reached, `ensure` serves the version last verified on this device for
that reference, and `Ready.offline` is `true`. With nothing on the device, it fails. A model
named by an exact version (`name@v2`) never changes under the app; a bare name moves to a new
version when the source has one and the device is online.

`mesh.installed()` lists what is on the device (`bytesOnDisk`, `loaded`). `mesh.unload(ref)`
frees a model's memory and keeps its files; `mesh.remove(ref)` deletes it too and returns the
bytes freed (files another installed model still uses stay). See
[Model management](guides/model-management.md).

## Running a model

### CPU or GPU

`EnsureOptions.device` chooses where the model computes:

| `Device` | Behaviour |
| --- | --- |
| `Cpu` | the CPU |
| `Gpu` | the GPU: Metal on Apple platforms, Vulkan (or OpenGL ES) on Android, the platform's GPU interface on Linux and Windows (built in, not yet tested); fails where there is none |
| `Auto` (default) | the GPU when it is expected to be faster than the CPU (Apple GPUs, discrete GPUs), else the CPU |

On Android phones `Auto` means the CPU today: mobile GPUs are not always faster for these
models, so ask for `Gpu` explicitly to use them. `Ready.device` and `ChatResponse.device` say what
was used (`cpu`, `metal`, `vulkan`…).

There is no silent fallback from `Gpu` to the CPU: if the GPU cannot run the model, `ensure`
fails, and if it fails while running, the call fails with `MESH-E-ENGINE` and the model is
unloaded. An app that wants a fallback catches the error and ensures the model again with
`Device.Cpu`.

### Threads

`EnsureOptions.threads` sets how many CPU threads compute; by default the runtime uses the
device's fast cores (on phones with big and little cores, the big ones). More threads than fast
cores usually makes it slower.

### Memory

A loaded model takes about its download size in memory, plus what its context needs (the
context grows with `EnsureOptions.context` and with each kept chat session). The `models`
module's `DeviceFit` estimates whether a model fits before it is downloaded. To use less:

- a smaller context (`EnsureOptions(context = 4096)`);
- fewer kept sessions (`engineArgs = mapOf("named_sessions" to "1")`);
- `unload` models the app is not using; several can be loaded at once if memory allows.

On iOS, an app may use less memory than the device has; apps that load models of several GB
add the `com.apple.developer.kernel.increased-memory-limit` entitlement.

### Sessions

`ChatRequest.session` is an id the app chooses for a conversation. The runtime keeps the
conversation's computed context and, on the next request with the same id, reuses the part
that did not change, so a follow-up does not re-read the whole conversation
(`Timings.reusedTokens` says how much was reused). `mesh.resetSession(id)` drops it. A
request without a session computes everything each time.

## Threads, coroutines and cancellation

- Every call is `suspend` or returns a cold `Flow`; the blocking native work runs on
  `Dispatchers.IO`, so calling from the main thread is fine.
- One `CavsMesh` serves the whole app and is safe to use from several coroutines. Open it once
  (opening does not touch the network) and close it when the app no longer needs it; `close`
  waits for the calls in flight. A call after `close` fails with `MESH-E-INVALID`.
- Cancelling the coroutine of a call, or the collector of `ensure` or `chatStream`, stops the
  native work promptly; the caller sees a normal `CancellationException`. A cancelled `ensure`
  keeps what it had downloaded.

## Errors

Calls fail with `CavsMeshException`; its `code` is one of `MeshErrorCode`:

| Code | Means | What an app usually does |
| --- | --- | --- |
| `MESH-E-INVALID` | a malformed request, or a call after `close` | fix the call |
| `MESH-E-NOT-FOUND` | no such model or version in the source, and none on the device; or a call names a model that was not ensured | check the reference; `ensure` first |
| `MESH-E-UNAUTHORIZED` | the source wants a token, or refused the one given | ask for or refresh the token |
| `MESH-E-FORBIDDEN` | the token may not read this | — |
| `MESH-E-UNAVAILABLE` | what was asked for is not available right now | retry later |
| `MESH-E-ENGINE` | the engine failed while running (a GPU failure, for example); the model was unloaded | `ensure` again, perhaps on the CPU |
| `MESH-E-CAVS` | the source refused or failed: a download, a signature check, a record | show it; check `requires` and the source |
| `MESH-E-INTEGRITY` | what was downloaded does not match what the source promised | retry; report it if it persists |
| `MESH-E-INTERNAL` | a bug in the runtime or the SDK | report it |
| `MESH-E-CANCELLED` | the work was stopped | nothing (it reaches Kotlin as a `CancellationException`) |
| `MESH-E-UNSUPPORTED` | this build, engine or model does not do that (an image to a text-only model) | offer the feature only where the model can |

The `models` module throws `CatalogException` when a catalog cannot be fetched or read.

## Versions

- `SDK_VERSION` is this SDK's version; `CavsMesh.runtimeVersion` the runtime's.
- Each SDK version is built and tested with one runtime build, recorded in
  [`natives/MESH_COMMIT`](../natives/MESH_COMMIT) and in [Compatibility](COMPATIBILITY.md).
- What may change between versions: [Versioning](VERSIONING.md).
