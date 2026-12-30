# Changelog

All notable changes to the SDK. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow the policy in [docs/VERSIONING.md](docs/VERSIONING.md). "Runtime" is the CAVS Mesh
runtime commit the prebuilt binaries come from ([docs/COMPATIBILITY.md](docs/COMPATIBILITY.md)).

## [Unreleased]

## [0.2.4] - 2026-12-30

Runtime `c7aa4f3` (0.13.0), from 0.11.0. No API change. What earlier versions installed stays
installed.

### Added

- `EnsureOptions.engineArgs` takes three more settings:
  - `draft_model`, the name of a small model of the same family that guesses a large one's words
    ahead, for one answer at a time. The answers do not change. It is for large models on a
    desktop.
  - `saved_sessions`, a folder that keeps conversations after a model is unloaded, to read them
    back instead of computing them again. Off unless asked: the files hold what was said.
  - `cache` = `bytes`, on Apple GPUs: a conversation in about half the memory.

### Changed

- Calls to one model from several coroutines are answered at the same time, up to sixteen of them.
  Before, the second waited for the first to end. Together they usually finish sooner, and each
  one is slower than alone.
- A long prompt no longer stops the answers already under way.
- Converting a model to Q2_K to Q6_K on the device takes half the time or less.
- Models made of many small parts download several times as fast from a static host.

### Fixed

- `ensure` called again right after a failed download starts over.
- A data folder closed and opened again at once could be refused as in use by another process.

## [0.2.3] - 2026-12-28

Runtime `c316309` (0.11.0), from 0.9.22. What earlier versions installed stays installed.

### Added

- `CavsMesh.decide`: typed decisions (`Question.YesNo`, `Choice`, `Score`), a probability for
  every option and no text generated.
- `ChatRequest.responseFormat`: answers held to JSON, or to a JSON Schema.
- `ToolSpec.strict`: a call's arguments held to the function's parameters, on the models that
  write their calls as JSON after a marker (Qwen, Hermes, Mistral).

### Fixed

- Removing or updating a model gives back all of its disk space. A copy of the model's file was
  left behind.

## [0.2.2] - 2026-12-28

Runtime `9af52bf` (0.9.22), as in 0.2.1. No code change: the terms of the runtime binaries are
final.

### Changed

- [LICENSE-BINARIES.md](LICENSE-BINARIES.md) is no longer a draft. You may use the binaries free of
  charge, commercially too, and ship them unmodified inside your applications. The terms also apply
  to the earlier versions that carry the draft.

### Added

- `THIRD-PARTY-NOTICES.txt`: the third-party software inside the binaries and its licences. The
  desktop jar has it in `META-INF/cav-runtime`, and the natives bundles carry it. Include it, or
  its text, with your application.

## [0.2.1] - 2026-12-28

Runtime `9af52bf` (0.9.22). The API is 0.2.0's, and so are the models: what 0.2.0 installed
stays installed.

### Changed

- The runtime's model store (CAVS DB) goes from 0.18 to 0.22, and with it the CAVS crates to
  2.3.0. Nothing changes in how models are stored or read.

## [0.2.0] - 2026-12-27

Runtime `9db8843` (0.9.21), as in 0.1.30. The API and the natives are 0.1.30's.

### Changed

- New coordinates. The SDK is now one of the CAV Runtime SDKs; the same runtime is also
  available for Python, Node.js, C and C++ in
  [cav-runtime-sdks](https://github.com/Bit-Lake-Lab/cav-runtime-sdks):

  | up to 0.1.30 | from 0.2.0 |
  |---|---|
  | `com.bitlakelab.cavs:mesh` | `com.bitlakelab:cav-runtime` |
  | `com.bitlakelab.cavs:models` | `com.bitlakelab:cav-models` |
  | `com.bitlakelab.cavs:compose` | `com.bitlakelab:cav-compose` |

  The per-target artifacts follow, for instance `cav-runtime-android` and `cav-runtime-jvm`.
  Only the coordinates change. The Kotlin packages and classes stay the same, for instance
  `com.bitlakelab.cavs.mesh.CavsMesh`. Moving to 0.2.0 means editing the build files only.
- The Gradle projects are named after the artifacts (`:cav-runtime`, `:cav-models`,
  `:cav-compose`); their folders keep their names.

### Fixed

- Getting started: the Maven Central section was headed "GitHub Packages".

## [0.1.30] - 2026-12-27

Runtime `9db8843` (0.9.21), as in 0.1.29. The API and the natives are 0.1.29's.

### Changed

- Published on Maven Central: `mavenCentral()` is enough, with no token. The coordinates do not
  change (`com.bitlakelab.cavs:<module>`). Versions up to 0.1.29 stay in GitHub Packages only.
- Artifacts are signed with Bit Lake Lab's key (`129E676353E88CEC8BBF92D875C182E6AA661F67`), and
  the POMs name Bit Lake Lab (admin@bitlakelab.com) as the developer.
- The POMs' project, SCM and issue URLs point at Bit-Lake-Lab/cavs-kmp. So does
  `scripts/fetch-natives.sh` by default.

## [0.1.29] - 2026-12-23

Runtime `9db8843` (0.9.21). The API is 0.1.28's; the natives carry the fix.

### Fixed

- Granite 3.1's and 3.2's tool calls that give their arguments before the function's name
  are read as calls.

## [0.1.28] - 2026-12-23

Runtime `9b4a729` (0.9.20). The API is 0.1.27's; the natives carry the fixes. The runtime's one
model over several nodes is for its server deployments; on a device a model runs as before.

### Added

- Granite 3's tool calls (3.0 to 3.3, dense and MoE), the small models' own tags among them.

### Fixed

- Qwen 3 Instruct 2507 (`qwen3:4b-instruct`, `qwen3:30b-instruct`) calls its tools again; its
  prompt no longer gets closed thoughts it never asked for.
- Magistral Small 2506 calls its tools, and its thoughts are `reasoning_content`.
- A call wrapped in both a code fence and a tag is read as a call.

## [0.1.27] - 2026-12-22

Runtime `0ad5d9b` (0.9.19). The API is 0.1.26's; the natives carry the fixes.

### Added

- Nemotron 3's puzzle models (`nemotron-3.5-bolt`), with their experts a layer and on a latent.

### Fixed

- Laguna XS.2 as Ollama's `laguna-xs.2` names its tensors loads, and its tool calls are read.
- LFM3-VL reads images sent as `image_url` parts.

## [0.1.26] - 2026-12-21

Runtime `8d6a175` (0.9.18). The API is 0.1.25's; the natives carry the new models.

### Added

- Laguna XS.2 (`laguna-xs-2.1`).
- DeepSeek-OCR (`deepseek-ocr`), its text and both vision towers.
- Nemotron 3 Omni's text (`nemotron3`); its vision and audio are not read.
- LFM3 (`lfm3`) and LFM3-VL's images (`lfm3-vl`).
- Muse Glimmer (`muse-glimmer`).

## [0.1.25] - 2026-12-21

Runtime `68ba758` (0.9.17). The API is 0.1.24's; the natives carry the new models.

### Added

- InternLM 2 and 2.5 as Ollama's `internlm2` serves them.
- NVIDIA's Nemotron-Mini and Minitron (`nemotron-mini`), with their tool calls.
- ChatGLM: GLM-4-9B and CodeGeeX4 (Ollama's `glm4` and `codegeex4`).
- Falcon 7B, 40B and 180B and Falcon 2 (`falcon`, `falcon2`, `alfred`).
- Qwen3-Next (`qwen3-next`); on GPUs a token is routed among up to 512 experts.

## [0.1.24] - 2026-12-21

Runtime `5c293d5` (0.9.16).

### Added

- `reasoningBudget` in `ChatRequest` (`reasoning_budget`, llama.cpp's name): the most tokens a
  thinking model thinks before the runtime ends its thoughts for it and it answers. -1 is no
  limit, 0 no thoughts. Left `null` it is the catalog entry's (its `sampling`); else, for a
  request with `maxTokens`, a quarter of them (256 to 1024) is kept for the answer.
- Command R7B's tool calls (Cohere 2's actions), and a model's own template for a
  conversation with tools where its file carries one.
- Tools for Ollama's `functiongemma`, with FunctionGemma's published chat template.
- Qwen2.5-VL as Ollama ships it (`qwen2.5vl`), its text and its images.
- Images for Ollama's own Gemma 3 files (`translategemma`, `medgemma`, `medgemma1.5`).

### Fixed

- Ollama's own Gemma 3 files are computed with Gemma 3's rotations and norms; the runtime
  had taken other defaults for the ones those files leave out.

## [0.1.23] - 2026-12-21

Runtime `04cd0f4` (0.9.15).

### Added

- Penalties on repetition in `ChatRequest`, under the runtime's names, as llama.cpp
  applies them:
  - `repetitionPenalty` (`repetition_penalty`) divides the logits of the tokens in the
    window, or multiplies them when negative. 1 does not penalize.
  - `presencePenalty` (`presence_penalty`) subtracts from each such token once.
  - `frequencyPenalty` (`frequency_penalty`) subtracts from a token each time it appears.
  - `repeatLastN` (`repeat_last_n`) is how many of the last tokens the penalties look at,
    the prompt's among them: 64 when unset, 0 none, -1 the whole context.

  Left `null`, each one is the catalog entry's (its `sampling`), else none; a set one wins
  over the entry's.
- OLMo 3 and 3.1 as Ollama ships them, with their thoughts and tool calls.
- GLM-OCR: GLM-4's text and its vision tower.
- Qwen3-VL (2B to 30B-A3B), its text and its images.
- NVIDIA's Nemotron-H (Mamba 2 layers beside attention) and Nemotron-H-MoE (Nemotron 3
  Nano 30B). On Apple GPUs, Mamba 2's scan has its own Metal kernel.
- GLM-4.7-Flash, as ggml-org's GGUF and as Ollama's (`glm4moelite`). GLM's XML tool calls
  are read.

### Fixed

- A model that goes on thinking after it closed its thoughts no longer puts its later
  thoughts in the answer.

## [0.1.22] - 2026-12-21

Runtime `1fe75bf` (0.9.14), as 0.1.21's.

### Fixed

- `mesh-android` 0.1.21 is not in GitHub Packages: its publication was cut short and its
  version left empty. 0.1.22 is 0.1.21 published again, every module, with nothing else
  changed.

## [0.1.21] - 2026-12-21

Runtime `1fe75bf` (0.9.14).

### Added

- DeepSeek 2 (DeepSeek-V2-Lite, DeepSeek-Coder-V2-Lite; Ollama's `deepseek-coder-v2` and
  `deepseek-v2`, 16B) on the CPU and the GPU, with latent attention: a layer caches 576
  values a token. On Apple GPUs a prompt runs on M5's matrix units, and on simdgroup
  matrices on M1–M4 and iPhones.
- LG's EXAONE 3.5 and EXAONE Deep, whose thoughts (between `<thought>` and `</thought>`)
  come back as reasoning when asked for.

### Known

- DeepSeek 2 at depth 0 on an M5 Pro runs at about 74 % of llama.cpp's prompt speed and 71 %
  of its generation speed. At a depth of 4096 the prompt is at 80 % and generation is
  ahead (runtime 0.9.14's CHANGELOG has the numbers).

## [0.1.20] - 2026-12-21

Runtime `8738dab` (0.9.13).

### Added

- Liquid's LFM2 and LFM2.5 (`lfm2`) and LFM2-MoE (`lfm2moe`) run on the CPU and the GPU, from
  their GGUF files, Ollama's included (`lfm2.5-thinking`, `lfm2.5`, `lfm2`).
- LFM2's tool calls, a Python list of calls, come back as tool calls, streamed, and
  `tool_choice` forces them.

## [0.1.19] - 2026-12-21

Runtime `7c146ad` (0.9.12). It carries everything in 0.1.18, which was not published under
its own number.

### Added

- `CatalogModel.reconvertBytes`: with `reconvert`, what converting the model again
  downloads. It is `0` for a GGUF kept as it is (converted again on the device); otherwise
  it is its version's files. Ask before `ensure` when it is not `0`.

### Fixed

- Chat templates see a request's tools, and a call's arguments, with their keys in the order
  the app wrote them, as `transformers` shows them, not sorted. Mistral's templates (Mistral
  Small 3.1 and 3.2, Ministral 3, Devstral Small 2) write their tools in the order the
  models were trained on.
- Ollama's per-tensor models (`convert: keep`) made by an older importer are converted again
  from their files, downloaded again: `ensure` no longer tries the device's copy first.

## [0.1.18] - 2026-12-21

Runtime `b25ce0a` (0.9.11). Not published as 0.1.18: its build went out to GitHub Packages
as `0.9.11` by mistake, and that version is withdrawn. Use 0.1.19.

### Added

- The runtime's gpt-oss (Ollama's `gpt-oss:20b` and `gpt-oss:120b`): MXFP4 experts, attention
  sinks (on the CPU, Metal and Vulkan) and Harmony's chat format. Its thoughts come apart
  from its answer, its tool calls are calls, and its effort is `low`, `medium` or `high`.
  When thoughts are not asked for, it runs at `low` and its thoughts are not handed on. The
  catalog gives it Hugging Face's chat template.
- The runtime's Command R and Command R7B (Ollama's `aya`, `aya-expanse`, `command-r`,
  `command-r7b`, `command-r7b-arabic`).

### Fixed

- Chat templates that use `{% break %}` or `{% continue %}` (Command R7B's) render, rather
  than falling back to a plain `user:`/`assistant:` prompt.

## [0.1.17] - 2026-12-21

Runtime `f1c87ae` (0.9.10).

### Fixed

- Tools on Mistral's models whose templates check a call's id (Mistral Small 3.1 and 3.2,
  Ministral 3, Devstral Small 2): every request with a tool failed (`chat template: … Tool
  call must have an id of 9 characters or numbers`). Their calls now get ids of nine
  letters and digits, and the ids an app hands back in a conversation are mapped to that
  shape, the same for a call and its answer.

## [0.1.16] - 2026-12-21

Runtime `57a7854` (0.9.8).

### Added

- The runtime's StarCoder and StarCoder 2 (Ollama's `starcoder`, `sqlcoder`, `granite-code`
  20B and 34B, `starcoder2`).

### Fixed

- `ensure` of a catalog version kept from Ollama's NVFP4 layers (molmo3, the `qwen3.5`
  nvfp4 tags) failed with `invalid_reference` ("tensor … is U32"); it now converts them in
  their own precision.
- Ollama's Qwen 3.5 MXFP8 tags converted to a model that answered gibberish on runtime
  0.9.7.

## [0.1.15] - 2026-12-21

Runtime `02bc8c3` (0.9.7).

### Added

- `CatalogModel.reconvert`: the installed version was converted by an importer older than
  the entry's `importerMin`. `ensure` converts it again from its source, at the same version
  and with the events of an install, before it loads; show it as an update ("Convert
  again"). `InstalledModel.importer` is the importer that converted a model (`0` when it was
  not converted on the device).
- The runtime's models: Mistral 3's text (Ollama's ministral-3, mistral-small3.1), Molmo 3
  with images, granite3.2-vision's images. Inkling 2 calls tools and thinks when asked.

### Changed

- Importer 2 (`DeviceInfo.importer`). Ollama's NVFP4 models are kept in NVFP4 (Molmo 3 4B:
  4.49 GB instead of 5.28 GB, same quality), with the same bytes on every device. Ollama's
  MLX Qwen 3.5 tags convert correctly.
- Every chat template's `tojson` writes JSON as `transformers` does (`, ` and `: `, nothing
  HTML-escaped), so tool prompts change for every model; Qwen's now match `transformers`.

### Fixed

- On the GPU, models whose feed-forward has biases (granite-code) answer correctly.

## [0.1.14] - 2026-12-20

Runtime `44fbf04` (0.9.5).

### Added

- `DeviceInfo.features` and `DeviceInfo.importer`: what the runtime does (`sources`,
  `range-install`, `ollama-tensors`, `ollama-quant`) and its importer version, as `serve`'s
  `/v1/status` says them. `SourcesCatalog.features` gives the same list beside the catalog.
- `CatalogModel.requires` and `CatalogModel.missingFeatures`: the runtime features a
  version needs, and what of them this runtime lacks. `CatalogModel.installable` is true
  when nothing is missing and the model is not retired. `ensure` of a model with missing
  features fails with `MESH-E-ENGINE-TOO-OLD`; show an update of the app in its place.
- Models that Ollama keeps as one file per tensor install (`ollama-tensors`), and Ollama's
  MLX models, with matrices in `int4`, `int8`, `mxfp4`, `mxfp8` or `nvfp4`, convert on the
  device (`ollama-quant`).
- LLaVA, bakllava and moondream read images from Ollama's projector files. Gemma 3n hears
  sounds, and Gemma 4 12B sees images and hears sounds, from theirs.

### Fixed

- Removing a model no longer deletes a file that an install of another model is using.
- MedGemma 1.5 thinks before it answers, unprompted: its thoughts come in
  `ChatResponse.reasoning`, no longer as the answer's text.

## [0.1.13] - 2026-12-20

Runtime `3175978` (0.9.3).

### Added

- `CatalogModel.updateBytes`: for a model with an update, what the update would download on
  this device. It is found without downloading the model: by range from the version's index,
  that is the tensors the device lacks and the other files; otherwise every file. Show it in
  place of `sizeBytes` ("Update · downloads 683 MB"). `null` without an update, or offline
  before the runtime found it out.

### Fixed

- `ensure(id)` no longer installs a catalog model's next version. When the next version kept
  the same model file and added a projector the catalog now claims, `ensure` downloaded the
  projector and moved the model to that version. The version installed is now loaded as it
  is, as text when it has no projector, until `update(id)`.
- Two `ensure`/`update` calls of one model at once no longer fail with `No such file or
  directory` (`MESH-E-INTERNAL`). The second waits for the first, gets its progress events,
  and then finds the model here.
- Two models that share a file, such as a licence, can be installed at once. The second
  waits, reported as `resolve`, until the first is done with that file.
- After an update, the version before leaves the GPU before the new one loads. The new
  version no longer falls back to the CPU for lack of room.
- Gemma 3n reads images from Ollama's projector file (`gemma3n:e2b`, `e4b`). Mistral Small 3
  calls its tools.
- Gemma's prompts from Ollama's files (Gemma 3, Gemma 3n, Gemma 1) are tokenized as
  `transformers` tokenizes them.
- During an update, `download` progress counts every byte fetched against one total, which
  equals `updateBytes`.

## [0.1.12] - 2026-12-20

Runtime `bf99476` (0.9.1). The API is 0.1.11's.

### Changed

- `update(id)` with the catalog's tensor index puts the model in the store as its tensors
  arrive, with no copy of the model file. The tensors the device has are read from the store,
  and each other one is downloaded, checked and imported on its own. The room it needs is what
  it downloads plus its largest tensor, where 0.1.11 needed the file and its import.
- A model's projector (vision or audio tower) is installed and loaded only when the catalog's
  version claims vision or audio. A version that claims neither installs and runs as text, its
  projector not downloaded, where a projector the runtime does not read failed the model whole.
  A projector stored by an earlier version is no longer loaded unless the catalog claims it.
  A version that claims vision with a projector the runtime does not read fails `ensure` with
  `MESH-E-UNSUPPORTED`.
- Gemma 3 reads images from its projector (`gemma3:4b`, `12b`, `27b` from Ollama).
- `ChatResponse.toolCalls` holds the tool calls of more models, in the syntaxes they write:
  Llama 3 (JSON, also after `<|python_tag|>`), Mistral (`[TOOL_CALLS]`), DeepSeek R1 and V3,
  Qwen 2.5 (its calls in doubled braces) and Qwen 2.5 Coder. A request with tools to
  Mistral 7B v0.3 or Nemo is rendered as Mistral's own tokenizers write it.

## [0.1.11] - 2026-12-20

Runtime `bb5af19` (0.8.1).

### Added

- `CavsMesh.update(id)`, also `EnsureOptions(update = true)`: brings a catalog model to the
  catalog's version.
  - When another version is installed, it installs the catalog's and removes the one before.
  - When the catalog has an index for the version, only the tensors the device does not have
    are downloaded; the rest are copied from the version installed.
  - When the version installed is already the catalog's, nothing is downloaded.
  - The phases are those of `ensure`.
- `InstalledModel.catalogVersion` and `InstalledModel.reference`: a catalog model is listed by
  its id (`model`), with the catalog version installed and the store's `name@vN`.
- A model installed from a source as `<id>@v1`, before the app named models by their catalog
  id, counts as version 1 of the catalog model `<id>`:
  - it is listed as installed;
  - `ensure(id)` loads it with nothing downloaded;
  - `update(id)` replaces it.

  A source model with another name is not matched to a catalog id.

### Changed

- `ensure(id)` loads a catalog model at the version installed, downloading nothing, even when
  the catalog has a later one (`CatalogModel.updateAvailable`). Before, it downloaded the update
  without being asked. A model that is not on the device is installed as before. Apps that
  offered updates through `ensure` call `update`.
- `installed()` lists a catalog model by its catalog id instead of the store's `name@vN`.
- Runtime 0.8.1 (`bb5af19`): Gemma 4 and Qwen 3.5 read the projector files Ollama serves
  (llama.cpp's `mmproj`).

## [0.1.10] - 2026-12-20

Runtime `8777fcd` (0.8.0).

### Added

- Models from the backend's catalog, downloaded from their publishers. `MeshConfig.catalog` is the
  URL of the signed catalog v5 (cavchat-cloud `docs/SOURCES.md`). With it, `ensure(id)` takes a
  catalog model's id:
  - the runtime downloads the model from Ollama or Hugging Face, checks every file against the
    digest the catalog pins, converts it on the device and deletes the download;
  - the phases are `resolve`, `download`, `verify`, `convert`, `check`, `cleanup` and `load`;
  - it loads the model under the id, and the other calls use that id;
  - a model already here downloads nothing, and a newer catalog version is an update that
    removes the version before;
  - with no network, what is installed loads.

  The catalog is checked against the hub key built into the runtime, and a catalog with an older
  serial is refused. The copy kept on the device serves offline.
- `CavsMesh.sourcesCatalog()`: the verified catalog (`SourcesCatalog`, `CatalogModel`) with what
  is installed, the version installed, `updateAvailable`, `retired`, the publisher, and the
  entry's JSON for every other field.
- `CavsMesh.licenseText(id)`: a catalog model's licence as its publisher ships it, to show
  before installing.
- Failures carry the contract's codes in `CavsMeshException.code`: `MESH-E-NO-SPACE`,
  `MESH-E-DIGEST`, `MESH-E-SOURCE-GONE`, `MESH-E-SOURCE-UNREACHABLE`, `MESH-E-UNSUPPORTED`,
  `MESH-E-ENGINE-TOO-OLD`, `MESH-E-CONVERT-MISMATCH`, `MESH-E-FORMAT-NEWER`,
  `MESH-E-CATALOG-SIGNATURE`, `MESH-E-CATALOG-ROLLBACK`.
- Tests: `CAVS_KMP_TEST_CATALOG` and `CAVS_KMP_TEST_CATALOG_MODEL` run a catalog model through
  install, chat, removal and reinstall on the JVM, the iOS simulator and Android.

### Fixed

- A model removed installs again, and an update keeps serving the tensors it shares with the
  version before once that version is removed.

## [0.1.9] - 2026-12-19

Runtime `cf1ce56` (0.7.0).

### Added

- `CavsMesh.readFile(key)` and `readTextFile(key)`: a file object of the source (a file published
  beside the models, such as an app's own catalog), read from the source now — a server, a static
  export or a path. Nothing is kept, so it fails with no network.
- A model source may be the URL of a static export of a repository (`cavsdb export-static`, plain
  files on any web host or object store), read as a server is: the same pull of only what is
  missing, the same checks and requirements.
- Tests: `CAVS_KMP_TEST_FILE` names a file object for the scenarios to read.

### Fixed

- The GPU on macOS in a packaged desktop app: a JVM launcher built with an SDK older than Metal 4's
  made every GPU call fail (`Failed to generate the backend-specific code`); the runtime now leaves
  out only the kernels that need Metal 4 there.
- Two models that share tensors pulled at the same time into one data directory no longer fail,
  and a removal no longer takes what a pull under way has fetched.
- Gemma 4's tool calls written without their opening marker are read as calls.
- Tests: the scenarios pull a separate text embedder (`CAVS_KMP_TEST_EMBED`) before embedding with it.

## [0.1.8] - 2026-12-18

Runtime `838b588` (unchanged from 0.1.7).

### Added

- `com.bitlakelab.cavs:compose`, Compose Multiplatform helpers (Android, iOS, desktop):
  `rememberCavsMesh` and `LocalCavsMesh`; `ModelStateHolder` / `rememberModelState` (download,
  load, ready and failure as Compose state); `ChatState` / `rememberChatState` (a conversation
  whose answer streams into snapshot state, throttled to about 30 updates a second, with stop,
  errors and one runtime session per conversation); `ChatMessageList`, `rememberFollowBottom`,
  `Modifier.followBottom` and `LazyListState.scrollToEnd` (a chat list that keeps the newest text
  in view without jumping, and lets the user scroll back).
- `samples/compose-chat`: a Compose Multiplatform app (Android, iOS, desktop) that connects to a
  model source, downloads and loads a model with progress, and streams a chat, with a desktop UI
  test and an end-to-end test against a real source.
- Documentation: `docs/GETTING_STARTED.md` (adding the SDK per platform), `docs/HOW_IT_WORKS.md`
  (downloads, verification, the cache and offline use, CPU and GPU, memory, threads, errors),
  twelve guides under `docs/guides/`, and `docs/ROADMAP.md`; the README is now an overview with
  a quick start.
- `LICENSE` (Apache-2.0) and `NOTICE` for the SDK's source; `LICENSE-BINARIES.md` (draft) for the
  prebuilt runtime binaries.
- `CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`, issue and pull request templates, and
  `docs/OPEN_SOURCE_CHECKLIST.md`.
- `scripts/fetch-natives.sh`: downloads the runtime's prebuilt binaries for a release from this
  repository's GitHub Releases and verifies their SHA-256 sums, so the SDK builds and its tests
  run without access to the runtime's source. `scripts/package-natives.sh` makes those bundles.
- KDoc on every public declaration, `MeshErrorCode` (the runtime's error codes as constants), and
  an API reference generated by Dokka (`./gradlew dokkaGenerate`).
- Maven Central readiness: complete POM metadata, javadoc jars, signing when a key is given (none
  is kept in the repository), and `./gradlew centralBundle`. Nothing is published to Central yet
  (`docs/PUBLISHING.md`).

### Changed

- `scripts/build-natives.sh` (maintainers) no longer has a default runtime repository: set
  `CAVS_MESH_DIR` or `CAVS_MESH_REPO`.
- The KDoc of `CavsMesh.ensure` says that later calls name the model by the reference it was
  ensured with (not the `name@vN` in `EnsureEvent.Ready`), and uses bare names instead of
  `name@latest` in its examples.

## [0.1.7] - 2026-12-18

Runtime `838b588`.

### Fixed

- Android: a GPU that fails while running a model no longer aborts the app. The call fails with
  `MESH-E-ENGINE` ("the GPU failed: …") and the model is unloaded.
- No runtime panic crosses into Kotlin: it surfaces as `CavsMeshException` with code
  `MESH-E-INTERNAL`.

### Added

- Android: the runtime's log goes to logcat under the tag `cavs-mesh`.

## [0.1.6] - 2026-12-18

Runtime `2ffd0bd`.

### Changed

- Lower memory use on Apple GPUs (Metal) while a model is loaded.
- The vision and audio parts of a multimodal model are made ready with the first image or sound,
  not when the model loads: a text-only chat loads faster and uses less memory.
- Gemma 4 E4B runs on the GPU of the iOS simulator; warm loads are faster.

### Added

- The media test scenario reports the process's memory as the model loads and reads an image and
  a sound.

## [0.1.5] - 2026-12-18

Runtime `119545f`.

### Added

- Two more text-to-speech models behind `speak`: Kyutai's Pocket TTS (one model per language,
  seven languages) and Gradium's Phonon 31M. Both refuse a `speed` other than 1.

## [0.1.4] - 2026-12-18 (not published)

Runtime `e42fb4c`. Merged and superseded by 0.1.5 before it was published.

### Added

- Gemma 3n E2B and E4B (text) on the native engine.

## [0.1.3] - 2026-12-18

Runtime `ede93fa`. Includes 0.1.2, which was not published on its own.

### Changed

- A pulled model takes about its own size on the device (no second copy); `installed()` reports
  it in `bytesOnDisk`.
- Gemma 4's vision part runs on the GPU.

### Fixed

- A rebuilt runtime library with an unchanged header now rebuilds the iOS klibs.

## [0.1.2] - 2026-12-18 (not published)

Runtime `858e517`.

### Added

- `transcribe` (Parakeet TDT v3) with optional word timestamps (`Transcript.words`).
- `speak` (Kokoro 82M).
- `segment` with taps (`Point`) or strokes (`Stroke`, `Brush`: positive, negative, lasso);
  `Mask.coverage`.
- `embedParts` takes sounds as well as images (EmbeddingGemma 2).
- Speech and segmentation test scenarios on the desktop, the iOS simulator and Android.

## [0.1.1] - 2026-12-18

Runtime `b193f57`.

### Added

- Images and sound in chat: `Part.Image` (PNG, JPEG, WebP; `ImageDetail` Auto, Low, High) and
  `Part.Audio` (WAV), for models that take them (Gemma 4); `Timings.imageMs` and `audioMs`.
- A media test scenario on every platform.

## [0.1.0] - 2026-12-18

Runtime `650b48c` (runtime version 0.6.0).

### Added

- `com.bitlakelab.cavs:mesh`: `CavsMesh` for Android (arm64-v8a, x86_64), iOS (arm64, simulator
  arm64) and the desktop JVM (macOS arm64, Linux x86-64, Windows x86-64): `catalog`, `ensure` with
  progress, `installed`, `remove`, `unload`, `chat`, `chatStream`, tool calls, sessions, `embed`,
  `embedParts`, `resetSession`, `deviceInfo`.
- `com.bitlakelab.cavs:models`: `ModelCatalog`, `CatalogClient`, `DeviceFit`.
- Published to GitHub Packages and `mavenLocal`.

[Unreleased]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/v0.1.9...HEAD
[0.1.9]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/v0.1.8...v0.1.9
[0.1.8]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/v0.1.7...v0.1.8
[0.1.7]: https://github.com/Bit-Lake-Lab/cavs-kmp/releases/tag/v0.1.7
[0.1.6]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/da62433...432d615
[0.1.5]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/8b198e5...da62433
[0.1.4]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/c300e2d...8b198e5
[0.1.3]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/8f55580...c300e2d
[0.1.2]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/6810cba...8f55580
[0.1.1]: https://github.com/Bit-Lake-Lab/cavs-kmp/compare/6d78724...6810cba
[0.1.0]: https://github.com/Bit-Lake-Lab/cavs-kmp/commits/6d78724
