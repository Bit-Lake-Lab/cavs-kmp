# CAVS KMP SDK — API contract

This document is the contract between three pieces of work that move in parallel:

- **The CAVS Mesh runtime** (closed source, shipped to this SDK as prebuilt binaries): its C
  ABI, header `cavs_mesh.h`, grows the *apps API* below.
- **cavs-kmp** (this repo): Kotlin Multiplatform SDK over that C ABI for Android, iOS and
  desktop JVM, plus the model catalog.
- **IA Gallery**: BitLake Lab's Compose Multiplatform app, built only on this SDK.

Change this file first (in a PR) when the contract has to change.

## 1. C ABI (`cavs_mesh.h`), JSON at the boundary

Everything already in `cavs_mesh.h` stays as it is. Every new function follows the same
rules: UTF-8 JSON in and out, `NULL` plus a JSON error in `*err` on failure, every returned
string freed with `cavs_mesh_free_string`.

```c
/* Events while a model is made ready, and anything else long-running.
 * json: {"model": "...", "phase": "resolve"|"fetch"|"verify"|"materialize"|"load",
 *        "done": N, "total": N}       (bytes for fetch, steps otherwise; total 0 = unknown)
 * Return 0 to cancel: the call then fails with code MESH-E-CANCELLED. */
typedef int (*cavs_mesh_on_event)(const char *json, void *user);

/* cavs_mesh_ensure_with plus events. options as for cavs_mesh_ensure_with, plus
 * "device": "cpu"|"gpu"|"auto", "threads": N, "context": N (positions), and
 * "update": true to bring a catalog model to the catalog's version (runtime 0.8.1). */
char *cavs_mesh_ensure_progress(CavsMesh *mesh, const char *model, const char *options,
                                cavs_mesh_on_event on_event, void *user, char **err);

/* What the source offers.
 * -> {"models": [{"name": "gemma-4-e4b-it", "version": "v1", "manifest_id": "...",
 *                 "bytes": N, "format": "gguf"|"hf"|"onnx"|"other", "labels": {...}}]} */
char *cavs_mesh_catalog(CavsMesh *mesh, char **err);

/* What is on the device.
 * -> {"models": [{"model": "name@vN", "manifest_id": "...", "bytes_on_disk": N,
 *                 "loaded": bool}]} */
char *cavs_mesh_installed(CavsMesh *mesh, char **err);

/* Unload and delete the local copy (what no other installed model uses).
 * -> {"removed": bool, "bytes_freed": N} */
char *cavs_mesh_remove(CavsMesh *mesh, const char *model, char **err);

/* Free the engine's memory; files stay. -> {"unloaded": bool} */
char *cavs_mesh_unload(CavsMesh *mesh, const char *model, char **err);

/* An OpenAI embeddings request ({"input": "..." | ["...", ...]}) -> an OpenAI
 * embeddings response, plus "mesh". */
char *cavs_mesh_embed(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Forget the context a chat session cached. -> {"reset": bool} */
char *cavs_mesh_session_reset(CavsMesh *mesh, const char *session, char **err);

/* -> {"version": "...", "engines": ["native", "onnx", ...],
 *     "cpu": {"arch": "...", "cores": N, "features": [...]},
 *     "gpus": [{"name": "...", "backend": "metal"|"vulkan"|..., "memory": N}],
 *     "memory": {"total": N, "available": N}} */
char *cavs_mesh_device_info(CavsMesh *mesh, char **err);
```

### Speech, segmentation and image embeddings

```c
/* Speech to text (Parakeet TDT v3, 25 European languages). request: {"audio": {"data":
 * "<base64 WAV, any rate, mono or stereo>"}, "language": "en" (optional: the model tells
 * languages apart itself), "timestamps": bool}
 * -> {"text": "...", "segments": [{"start_ms": N, "end_ms": N, "text": "..."}] (sentences),
 *     "words": [{"start_ms", "end_ms", "text"}] (with timestamps),
 *     "mesh": {..., "timings": {"load_ms", "audio_duration_ms", "compute_ms", "rtf"}}} */
char *cavs_mesh_transcribe(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Text to speech (Kokoro 82M: 54 voices, speed; Pocket TTS: one model per language, 7
 * languages, its voices; Phonon 31M: "default"; the last two refuse a speed other than 1).
 * request: {"input": "...", "voice": "...", "speed": 1.0}
 * -> {"audio": {"data": "<base64 WAV>", "sample_rate": N}, "voices": [...], "mesh": {...}} */
char *cavs_mesh_speak(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Interactive segmentation (Gallery's Magic touch, MediaPipe's interactive segmenter).
 * request: {"image": {"data": "<base64 PNG/JPEG/WebP or a data URL>"},
 *           "points": [{"x": 0.5, "y": 0.5}]}   (normalized from the top left: positive taps)
 *       or "strokes": [{"brush": "positive" | "negative" | "lasso", "points": [{"x", "y"}, ...]}]
 *       and "mask_format": "png" for a PNG mask instead of raw bytes
 * -> {"mask": {"width": N, "height": N, "format": "raw", "data": "<base64, one byte a pixel,
 *     0..255>"}, "coverage": share above 1/2, "timings": {"load_ms", "image_ms", "decode_ms"},
 *     "mesh": {...}}
 * The engine keeps the last image's encoding: more strokes on it cost only the decoder. */
char *cavs_mesh_segment(CavsMesh *mesh, const char *model, const char *request, char **err);
```

`cavs_mesh_embed` also takes images and sounds for models that embed them (EmbeddingGemma 2):
each input is a string, a part, or a list of parts embedded together into one vector:
`{"input": [{"type": "text", "text": "..."}, {"type": "image_url", "image_url": {"url":
"data:...", "detail": "low"}}, {"type": "input_audio", "input_audio": {"data": "<base64 WAV>",
"format": "wav"}}, [{"type": "text", "text": "a caption"}, {"type": "image_url", ...}]]}`.
`detail` as in chat (`low` 70 soft tokens, `high` 560, 280 by default), or `max_soft_tokens`
(70, 140, 280, 560, 1120). A model that embeds text alone answers `MESH-E-UNSUPPORTED`; so does
an `http(s)` URL (the engine fetches nothing).

### Chat requests (`cavs_mesh_chat`, `cavs_mesh_chat_stream`)

OpenAI chat completions, with these parts honoured by the native engine:

| field | meaning |
|---|---|
| `messages[].content` | a string, or an array of parts: `{"type": "text", "text"}`, `{"type": "image_url", "image_url": {"url": "data:image/jpeg;base64,...", "detail": "auto"}}` (`data:` URIs of PNG/JPEG/WebP only, no `http` URLs; `detail`: `low` 70 image tokens on Gemma 4, `high` 560, anything else 280), `{"type": "input_audio", "input_audio": {"data": "<base64 WAV>", "format": "wav"}}` (WAV only, any rate, mono or stereo; resampled to what the model wants). A model without the tower a part needs refuses it. `mesh.timings.image_ms` / `audio_ms` include decoding; a session's next turn reuses the cache past the image |
| `tools`, `tool_choice` | OpenAI function tools; rendered with the model's own template (Gemma 4, FunctionGemma) |
| `messages[].tool_calls`, `role: "tool"` + `tool_call_id` | the conversation around a call |
| `temperature`, `top_p`, `top_k`, `min_p`, `seed`, `max_tokens`, `stop` | sampling; `temperature: 0` is greedy |
| `session` | an app-chosen id: the engine keeps that conversation's keys and values and reuses the longest shared prefix on the next call |
| `reasoning` | `true` turns on a model's thinking mode where its template has one; the thoughts come back in `message.reasoning_content` |

The response is an OpenAI `chat.completion`: `choices[0].message.content`,
`choices[0].message.tool_calls` (each `{"id", "type": "function", "function": {"name",
"arguments": "<json string>"}}`), `choices[0].finish_reason` (`stop`|`length`|`tool_calls`|
`cancelled`), `usage` (`prompt_tokens`, `completion_tokens`), and:

```json
"mesh": {"model": "gemma-4-e4b-it@v1", "manifest_id": "...", "engine": "native",
         "device": "cpu"|"metal"|"vulkan"|...,
         "timings": {"load_ms": 0, "prefill_ms": 0, "ttft_ms": 0, "decode_ms": 0,
                     "prefill_tps": 0.0, "decode_tps": 0.0, "reused_tokens": 0,
                     "image_ms": 0, "audio_ms": 0}}
```

Streaming hands text pieces to `on_text` (return 0 to stop: `finish_reason: "cancelled"`);
the call's result is the whole response, tool calls included.

## 2. Kotlin API (`com.bitlakelab.cavs.mesh`)

Targets: `androidTarget` (JNI, `libmesh_ffi.so` for arm64-v8a and x86_64), `jvm` desktop (JNI,
the library for the host is unpacked from the jar: darwin-aarch64 at least, linux-x86_64 and
windows-x86_64 when built), `iosArm64`, `iosSimulatorArm64` (cinterop over `cavs_mesh.h`, the
static library linked in). Android and JVM share one JNI source set.

```kotlin
class CavsMesh : AutoCloseable {
    companion object {
        fun open(config: MeshConfig): CavsMesh
        val runtimeVersion: String
    }
    suspend fun catalog(): List<RemoteModel>
    suspend fun sourcesCatalog(): SourcesCatalog     // the backend's catalog v5 (MeshConfig.catalog)
    suspend fun licenseText(id: String): String?     // a catalog model's licence, as its publisher ships it
    suspend fun readFile(key: String): ByteArray     // a file object of the source, read now
    suspend fun readTextFile(key: String): String     // the same, as UTF-8
    fun ensure(model: String, options: EnsureOptions = EnsureOptions()): Flow<EnsureEvent>
    fun update(model: String, options: EnsureOptions = EnsureOptions()): Flow<EnsureEvent>  // a catalog model to the catalog's version
    suspend fun installed(): List<InstalledModel>
    suspend fun remove(model: String): Long           // bytes freed
    suspend fun unload(model: String)
    suspend fun chat(model: String, request: ChatRequest): ChatResponse
    fun chatStream(model: String, request: ChatRequest): Flow<ChatEvent>
    suspend fun embed(model: String, inputs: List<String>): List<FloatArray>
    suspend fun embedParts(model: String, inputs: List<Part>): List<FloatArray>   // text, image or sound
    suspend fun transcribe(model: String, wav: ByteArray, language: String? = null,
                           timestamps: Boolean = false): Transcript
    suspend fun speak(model: String, text: String, voice: String? = null,
                      speed: Float = 1f): Speech
    suspend fun segment(model: String, image: Part.Image, points: List<Point>): Mask
    suspend fun segment(model: String, image: Part.Image, strokes: List<Stroke>): Mask   // JVM name segmentStrokes
    suspend fun decide(model: String, state: String, questions: Map<String, Question>,
                       images: List<Part.Image> = emptyList()): Decision   // a probability for every option
    suspend fun resetSession(session: String)
    suspend fun deviceInfo(): DeviceInfo
    override fun close()
}

data class MeshConfig(val dataDir: String, val source: String, val token: String? = null,
                      val requires: List<String> = emptyList(),
                      val catalog: String? = null)   // a catalog v5's URL: ensure() takes its ids
data class SourcesCatalog(val serial: Long, val offline: Boolean, val importer: Int,
                          val models: List<CatalogModel>, val json: String)
data class CatalogModel(val id: String, val name: String, val kind: String, val version: Long,
                        val installed: Boolean, val installedVersion: Long?,
                        val updateAvailable: Boolean, val retired: Boolean,
                        val publisher: String,   // ollama | hf | cavsdb
                        val sizeBytes: Long, val importerMin: Int, val license: String?,
                        val json: String)        // the entry as the catalog has it
data class EnsureOptions(val engine: String = "native", val device: Device = Device.Auto,
                         val threads: Int? = null, val context: Int? = null,
                         val engineArgs: Map<String, String> = emptyMap(),
                         val update: Boolean = false)   // a catalog model: install the catalog's version
sealed interface EnsureEvent {
    data class Progress(val phase: String, val done: Long, val total: Long) : EnsureEvent
    data class Ready(val model: String, val manifestId: String, val bytesFetched: Long,
                     val offline: Boolean, val engine: String,
                     val device: String = "", val loadMs: Long = 0) : EnsureEvent
}
data class ChatRequest(val messages: List<ChatMessage>, val tools: List<ToolSpec> = emptyList(),
                       val temperature: Float? = null, val topP: Float? = null,
                       val topK: Int? = null, val maxTokens: Int? = null, val seed: Long? = null,
                       val stop: List<String> = emptyList(), val session: String? = null,
                       val reasoning: Boolean = false, val minP: Float? = null)
data class ChatMessage(val role: Role, val parts: List<Part>,
                       val toolCalls: List<ToolCall> = emptyList(), val toolCallId: String? = null)
enum class Role { System, User, Assistant, Tool }
sealed interface Part {
    data class Text(val text: String) : Part
    class Image(val bytes: ByteArray, val mime: String,            // PNG/JPEG/WebP
                val detail: ImageDetail = ImageDetail.Auto) : Part  // → image_url.detail
    class Audio(val wav: ByteArray) : Part                         // a WAV file's bytes
}
enum class ImageDetail { Auto, Low, High }                           // "auto" | "low" | "high"
data class ToolSpec(val name: String, val description: String, val parametersJson: String)
data class ToolCall(val id: String, val name: String, val argumentsJson: String)
sealed interface ChatEvent {
    data class Delta(val text: String) : ChatEvent
    data class Done(val response: ChatResponse) : ChatEvent
}
data class ChatResponse(val text: String, val reasoning: String?, val toolCalls: List<ToolCall>,
                        val finishReason: String, val promptTokens: Int, val completionTokens: Int,
                        val timings: Timings, val engine: String, val device: String,
                        val rawJson: String)
data class Timings(val loadMs: Long, val prefillMs: Long, val ttftMs: Long, val decodeMs: Long,
                   val prefillTps: Double, val decodeTps: Double, val reusedTokens: Int,
                   val imageMs: Long = 0, val audioMs: Long = 0)
class CavsMeshException(val code: String, message: String) : RuntimeException(message)
object MeshErrorCode {   // the codes above, as constants
    INVALID, NOT_FOUND, UNAUTHORIZED, FORBIDDEN, UNAVAILABLE, ENGINE, CAVS, INTEGRITY,
    INTERNAL, CANCELLED, UNSUPPORTED                                 // "MESH-E-INVALID", …
}
data class Transcript(val text: String, val segments: List<Segment>,
                      val words: List<Segment> = emptyList())   // words with timestamps
data class Segment(val startMs: Long, val endMs: Long, val text: String)
class Speech(val wav: ByteArray, val sampleRate: Int, val voices: List<String>)
data class Point(val x: Float, val y: Float)                       // normalized 0..1
enum class Brush { Positive, Negative, Lasso }
data class Stroke(val points: List<Point>, val brush: Brush = Brush.Positive)
class Mask(val width: Int, val height: Int, val alpha: ByteArray,  // one byte a pixel
           val coverage: Float = 0f)                               // share above 1/2
data class RemoteModel(val name: String, val version: String, val manifestId: String,
                       val bytes: Long, val format: String,
                       val labels: Map<String, String> = emptyMap()) {
    val reference: String   // "name@vN"
}
data class InstalledModel(val model: String,    // a catalog model's id, else name@vN
                          val manifestId: String, val bytesOnDisk: Long, val loaded: Boolean,
                          val catalogVersion: Long? = null,   // a catalog model's version installed
                          val reference: String? = null)      // a catalog model's name@vN in the store
data class DeviceInfo(val version: String, val engines: List<String>, val cpu: CpuInfo,
                      val gpus: List<GpuInfo>, val memory: MemoryInfo, val rawJson: String)
data class CpuInfo(val arch: String, val cores: Int, val features: List<String>)
data class GpuInfo(val name: String, val backend: String, val memory: Long)
data class MemoryInfo(val total: Long, val available: Long)
const val SDK_VERSION: String                                       // "0.1.9"
```

Additions in the SDK beyond the lines above, all with defaults so code written against
them compiles: `EnsureEvent.Ready.device`/`loadMs`, `ChatRequest.minP`,
`Timings.imageMs`/`audioMs`, and `ChatMessage.system/user/assistant(text)` and
`ChatMessage.tool(toolCallId, result)`. `ChatResponse.device` and `Ready.device` are short
(`cpu`, `metal`, `vulkan`…). A call after `close()` fails with `MESH-E-INVALID`; an entry
point the runtime library lacks fails with `MESH-E-UNSUPPORTED`.

Blocking native calls run on `Dispatchers.IO`. Cancelling the collector of `ensure` or
`chatStream` cancels the native work (the callback returns 0). `CavsMesh` is safe to share
between coroutines.

## 3. Compose layer (`com.bitlakelab.cavs.compose`)

Lean helpers for Compose Multiplatform apps, over the API above (no new C ABI):

```kotlin
@Composable fun rememberCavsMesh(config: MeshConfig): CavsMesh      // closed when it leaves the composition
val LocalCavsMesh: ProvidableCompositionLocal<CavsMesh>

sealed interface ModelState {                                          // what a ModelStateHolder shows
    data object Idle
    data class Downloading(val bytesDone: Long, val bytesTotal: Long) { val fraction: Float? }
    data class Loading(val phase: String, val done: Long = 0, val total: Long = 0) { val fraction: Float? }
    data class Ready(val reference: String, val ready: EnsureEvent.Ready) { val model: String }
    data class Failed(val error: Throwable) { val code: String? }
}
class ModelStateHolder(scope: CoroutineScope, ensure: (String, EnsureOptions) -> Flow<EnsureEvent>) {
    val state: ModelState; val requested: String?
    fun load(model: String, options: EnsureOptions = EnsureOptions()); fun cancel()
}
@Composable fun rememberModelState(mesh: CavsMesh): ModelStateHolder

data class ChatEntry(val id: Long, val role: Role, val text: String, val attachments: List<Part> = emptyList(),
                     val isStreaming: Boolean = false, val response: ChatResponse? = null,
                     val stopped: Boolean = false, val error: Throwable? = null)
data class ChatSettings(val systemPrompt: String? = null, val temperature: Float? = null, val topK: Int? = null,
                        val topP: Float? = null, val maxTokens: Int? = null, val reasoning: Boolean = false)
class ChatState(scope: CoroutineScope, chatStream: (String, ChatRequest) -> Flow<ChatEvent>,
                resetSession: (suspend (String) -> Unit)? = null, textUpdateMs: Long = 33) {
    val messages: List<ChatEntry>; val isStreaming: Boolean; val error: Throwable?
    var settings: ChatSettings; val session: String
    fun send(model: String, text: String, attachments: List<Part> = emptyList()): Boolean
    fun stop(); fun clear()
}
@Composable fun rememberChatState(mesh: CavsMesh): ChatState

@Composable fun ChatMessageList(messages: List<ChatEntry>, modifier: Modifier = Modifier, listState: LazyListState = …,
                                contentPadding: PaddingValues = …, verticalArrangement: Arrangement.Vertical = …,
                                scrollToBottom: @Composable BoxScope.(onClick: () -> Unit) -> Unit = {},
                                message: @Composable LazyItemScope.(ChatEntry) -> Unit)
class FollowBottomState { var following: Boolean }
@Composable fun rememberFollowBottom(listState: LazyListState, newestUserMessage: Any? = null): FollowBottomState
fun Modifier.followBottom(state: FollowBottomState): Modifier
suspend fun LazyListState.scrollToEnd(stillWanted: () -> Boolean = { true })
```

A streaming answer reaches the snapshot at most every `textUpdateMs`; the list follows the end
at the next frame, without animation, never inside a layout pass.

## 4. Model catalog (`com.bitlakelab.cavs.models`)

Pure Kotlin (kotlinx.serialization, Ktor client). An app ships a catalog and may refresh it from
a URL. One entry per model a user can pick:

```json
{
  "schema": 1,
  "source": "https://models.example/r/gallery",
  "models": [{
    "id": "gemma-4-e4b-it",
    "displayName": "Gemma 4 E4B",
    "description": "...",
    "model": "gemma-4-e4b-it",
    "bytes": 0,
    "minRamGb": 12,
    "tasks": ["llm_chat", "llm_prompt_lab", "llm_agent_chat", "llm_ask_image", "llm_ask_audio"],
    "capabilities": ["text", "image", "audio", "tools", "thinking"],
    "defaults": {"topK": 64, "topP": 0.95, "temperature": 1.0, "maxTokens": 4000,
                 "maxContext": 32000, "devices": ["gpu", "cpu"]},
    "license": {"id": "gemma", "url": "https://ai.google.dev/gemma/terms", "mustAccept": true},
    "origin": {"repo": "google/gemma-4-E4B-it", "revision": "..."}
  }]
}
```

Task ids are Google AI Edge Gallery's (`llm_chat`, `llm_prompt_lab`, `llm_agent_chat`,
`llm_ask_image`, `llm_ask_audio`, `llm_tiny_garden`, `llm_mobile_actions`, `smart_album`,
`video_moment_finder`, `decision_lab`, `mp_scrapbook`, `tts`, `asr`), so features map one to one.

`DeviceFit.check(entry, deviceRamBytes)` says whether an entry fits a device and why not.
