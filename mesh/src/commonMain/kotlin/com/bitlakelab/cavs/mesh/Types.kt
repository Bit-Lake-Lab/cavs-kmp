package com.bitlakelab.cavs.mesh

/**
 * How [CavsMesh.open] sets up the runtime.
 *
 * @property dataDir A directory the app owns, where the mesh keeps the models it pulls, their
 *   verification records and its offline pins. Reuse the same directory across launches: it is
 *   the model cache. Keep it out of caches the system may clear (Android: `filesDir`; iOS:
 *   Application Support, excluded from iCloud backup).
 * @property source The model source: the URL of a CAVS DB repository
 *   (`https://host/r/<repo>`, or the base URL of a single-repository server such as
 *   `http://127.0.0.1:8787`), or the path of a local repository.
 * @property token A bearer token for the source, when it asks for one.
 * @property requires Requirements every model must meet before it runs, checked on the device:
 *   `signed-by <hex public key>` accepts only models signed with that key.
 * @property catalog The URL of the backend's signed model catalog (catalog v5, CavChat's
 *   `https://cavchat-api.bitlakelab.com/v1/models/catalog`). With it, [CavsMesh.ensure] takes a
 *   catalog model's id: the model is downloaded from its publisher (Ollama, Hugging Face),
 *   checked against the digests the catalog pins, converted on the device and loaded under
 *   that id. The catalog is checked against the hub key built into the runtime; a copy is kept
 *   for offline use. `null` (the default): models come from [source] only.
 */
data class MeshConfig(
    val dataDir: String,
    val source: String,
    val token: String? = null,
    val requires: List<String> = emptyList(),
    val catalog: String? = null,
)

/** Where a model computes ([EnsureOptions.device]). */
enum class Device {
    /** The CPU. */
    Cpu,

    /** The GPU (Metal on Apple platforms, Vulkan or OpenGL ES on Android); the call fails where there is none. */
    Gpu,

    /**
     * The GPU when the device has one that is expected to be faster than its CPU (Apple GPUs,
     * discrete GPUs), else the CPU: on Android phones that is the CPU today, so ask for [Gpu]
     * to use their GPU. [EnsureEvent.Ready.device] says which was chosen.
     */
    Auto,
}

/**
 * How [CavsMesh.ensure] makes a model ready.
 *
 * @property engine The engine that runs the model: `native`, the runtime's own.
 * @property device Where it computes; [Device.Auto] by default.
 * @property threads CPU threads; `null` for the engine's default (the device's fast cores).
 * @property context The context length in positions (prompt plus answer); `null` for the model's own.
 * @property engineArgs Engine settings passed through as they are, e.g. `precision` (`fast`, the
 *   default, or `exact`) or `named_sessions` (how many chat sessions are kept, 4 by default).
 * @property update For a catalog model ([MeshConfig.catalog]): install the catalog's version
 *   when another is installed (an update; the version before is removed). Without it, a
 *   catalog model already installed is loaded at the version installed and nothing is
 *   downloaded. [CavsMesh.update] sets it.
 */
data class EnsureOptions(
    val engine: String = "native",
    val device: Device = Device.Auto,
    val threads: Int? = null,
    val context: Int? = null,
    val engineArgs: Map<String, String> = emptyMap(),
    val update: Boolean = false,
)

/** What [CavsMesh.ensure] reports while it makes a model ready: [Progress] events, then one [Ready]. */
sealed interface EnsureEvent {
    /**
     * A step of making the model ready.
     *
     * @property phase `resolve` (finding the version), `fetch` (downloading), `verify`
     *   (checking hashes and signatures), `materialize` (preparing the files the engine reads) or
     *   `load` (into memory). A catalog model ([MeshConfig.catalog]) goes through `resolve`,
     *   `download` (from its publisher), `verify` (every file against its digest), `convert`
     *   (into the device's store), `check`, `cleanup` (the download deleted) and `load`; one
     *   already here skips the download.
     * @property done Bytes while downloading and converting, steps otherwise.
     * @property total The same unit as [done]; 0 when unknown.
     */
    data class Progress(val phase: String, val done: Long, val total: Long) : EnsureEvent

    /**
     * The model is ready to use.
     *
     * @property model The exact version made ready, `name@vN`.
     * @property manifestId Exactly which weights: the identifier of the version's manifest.
     * @property bytesFetched What this call downloaded (0 when everything was already here).
     * @property offline True when the source could not be reached and the last version verified
     *   on this device was used instead.
     * @property engine The engine that runs it (`native`).
     */
    data class Ready(
        val model: String,
        val manifestId: String,
        val bytesFetched: Long,
        val offline: Boolean,
        val engine: String,
        /** What it computes on (`cpu`, `metal`, `vulkan`…), when the engine says. */
        val device: String = "",
        /** How long the engine took to load the model, in milliseconds. */
        val loadMs: Long = 0,
    ) : EnsureEvent
}

/**
 * A chat request: the conversation so far, the tools the model may call, and how to sample.
 * Fields left `null` use the model's or the engine's defaults.
 *
 * @property messages The conversation, oldest first; a [Role.System] message first if any.
 * @property tools Functions the model may call ([ChatResponse.toolCalls]).
 * @property temperature Sampling temperature; 0 is greedy (always the most likely token).
 * @property topP Nucleus sampling: keep the most likely tokens up to this probability mass.
 * @property topK Keep only the [topK] most likely tokens.
 * @property maxTokens The most tokens the answer may have.
 * @property seed A seed for reproducible sampling.
 * @property stop Strings that end the answer when the model writes them.
 * @property repetitionPenalty Divide the logits of the tokens among the last [repeatLastN]
 *   (multiply the negative ones); 1 does not penalize (llama.cpp's `repeat_penalty`).
 * @property presencePenalty Take this much from the logit of each token among the last
 *   [repeatLastN], once.
 * @property frequencyPenalty Take this much from the logit of each token among the last
 *   [repeatLastN], each time it is there.
 * @property repeatLastN How many of the last tokens, the prompt's among them, the penalties look
 *   at: 64 when unset, 0 none, -1 the whole context.
 * @property reasoningBudget The most tokens a thinking model thinks before the engine ends its
 *   thoughts for it and it answers (llama.cpp's `reasoning_budget`): -1 no limit, 0 no
 *   thoughts. Unset, the catalog entry's; else, with [maxTokens], what leaves a quarter of
 *   them (256 to 1024) for the answer; else none.
 * @property responseFormat Holds the answer to JSON ([ResponseFormat]); `null` leaves it free.
 *
 * The penalties left `null` are the catalog entry's (its `sampling`), else none.
 */
data class ChatRequest(
    val messages: List<ChatMessage>,
    val tools: List<ToolSpec> = emptyList(),
    val temperature: Float? = null,
    val topP: Float? = null,
    val topK: Int? = null,
    val maxTokens: Int? = null,
    val seed: Long? = null,
    val stop: List<String> = emptyList(),
    /** An app-chosen id: the engine keeps this conversation's context for the next call. */
    val session: String? = null,
    /** The model's thinking mode, where it has one; thoughts come back in [ChatResponse.reasoning]. */
    val reasoning: Boolean = false,
    /** Min-p sampling: drop tokens less likely than this share of the most likely one's probability. */
    val minP: Float? = null,
    val repetitionPenalty: Float? = null,
    val presencePenalty: Float? = null,
    val frequencyPenalty: Float? = null,
    val repeatLastN: Int? = null,
    val reasoningBudget: Int? = null,
    val responseFormat: ResponseFormat? = null,
)

/**
 * What an answer is held to, a token at a time ([ChatRequest.responseFormat]): it is whole JSON
 * unless [ChatRequest.maxTokens] or the context ends first. Needs a runtime with the
 * `structured-output` feature.
 */
sealed interface ResponseFormat {
    /** Any JSON object. */
    data object JsonObject : ResponseFormat

    /**
     * What a JSON Schema describes.
     *
     * @property schemaJson The schema, as text; the answer's keys come in its order.
     * @property strict Refuse a schema with a keyword that cannot be held (`pattern`…), instead
     *   of leaving that keyword to the model.
     * @property name A name for the schema.
     */
    data class JsonSchema(
        val schemaJson: String,
        val strict: Boolean = true,
        val name: String = "answer",
    ) : ResponseFormat
}

/**
 * One message of a conversation.
 *
 * @property role Who wrote it.
 * @property parts What it holds: text, images ([Part.Image]) and sounds ([Part.Audio]).
 * @property toolCalls The calls an [Role.Assistant] message made (from [ChatResponse.toolCalls]).
 * @property toolCallId For a [Role.Tool] message: the [ToolCall.id] it answers.
 */
data class ChatMessage(
    val role: Role,
    val parts: List<Part>,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
) {
    /** Shorthands for text messages. */
    companion object {
        /** Instructions for the model, before the conversation. */
        fun system(text: String) = ChatMessage(Role.System, listOf(Part.Text(text)))

        /** What the user said. */
        fun user(text: String) = ChatMessage(Role.User, listOf(Part.Text(text)))

        /** What the model answered earlier. */
        fun assistant(text: String) = ChatMessage(Role.Assistant, listOf(Part.Text(text)))

        /** A tool's answer to the call [toolCallId]. */
        fun tool(toolCallId: String, result: String) =
            ChatMessage(Role.Tool, listOf(Part.Text(result)), toolCallId = toolCallId)
    }
}

/** Who wrote a [ChatMessage]. */
enum class Role {
    /** Instructions for the model. */
    System,

    /** The person using the app. */
    User,

    /** The model. */
    Assistant,

    /** A tool's result, answering a [ToolCall]. */
    Tool,
}

/** A piece of a [ChatMessage], or an input to [CavsMesh.embedParts]. */
sealed interface Part {
    /** Text: [text]. */
    data class Text(
        /** The text. */
        val text: String,
    ) : Part

    /** An image, for models that take images. */
    class Image(
        /** The PNG, JPEG or WebP file's bytes. */
        val bytes: ByteArray,
        /** Its type: `image/png`, `image/jpeg` or `image/webp`. */
        val mime: String,
        /** How many tokens the model spends on it (OpenAI's `detail`). */
        val detail: ImageDetail = ImageDetail.Auto,
    ) : Part

    /** A sound, for models that take sounds. */
    class Audio(
        /** A WAV file's bytes (any rate, mono or stereo). */
        val wav: ByteArray,
    ) : Part
}

/**
 * How finely a model looks at an image: Gemma 4 spends 70 tokens on it at [Low], 560 at
 * [High], 280 at [Auto].
 */
enum class ImageDetail {
    /** The model's default (280 tokens on Gemma 4). */
    Auto,

    /** Fewer tokens: faster, less detail (70 on Gemma 4). */
    Low,

    /** More tokens: slower, more detail (560 on Gemma 4). */
    High,
}

/**
 * An OpenAI function tool the model may call.
 *
 * @property name The function's name, as the model will call it.
 * @property description What it does, for the model.
 * @property parametersJson Its parameters as a JSON Schema object, as text.
 * @property strict Hold the arguments of a call to [parametersJson], on the models that write
 *   their calls as JSON after a marker (Qwen, Hermes, Mistral); the others are not held.
 */
data class ToolSpec(
    val name: String,
    val description: String,
    val parametersJson: String,
    val strict: Boolean = false,
)

/**
 * A call the model made.
 *
 * @property id The call's id; a [Role.Tool] message answers it with [ChatMessage.toolCallId].
 * @property name The [ToolSpec.name] called.
 * @property argumentsJson Its arguments, a JSON object as text.
 */
data class ToolCall(val id: String, val name: String, val argumentsJson: String)

/** What [CavsMesh.chatStream] emits: [Delta]s as the answer is written, then one [Done]. */
sealed interface ChatEvent {
    /** The next piece of the answer's text (not its thoughts or tool calls). */
    data class Delta(
        /** The piece: a few characters, the text that follows what came before. */
        val text: String,
    ) : ChatEvent

    /** The end of the answer. */
    data class Done(
        /** The whole response, its text, tool calls and timings included. */
        val response: ChatResponse,
    ) : ChatEvent
}

/**
 * A model's answer.
 *
 * @property text The answer.
 * @property reasoning Its thoughts, when [ChatRequest.reasoning] asked for them and the model has a thinking mode.
 * @property toolCalls The tools it called; answer them with [ChatMessage.tool] and ask again.
 * @property promptTokens Tokens in the prompt.
 * @property completionTokens Tokens in the answer.
 * @property timings How long each step took.
 * @property engine The engine that answered (`native`).
 * @property device What it computed on (`cpu`, `metal`, `vulkan`…).
 */
data class ChatResponse(
    val text: String,
    val reasoning: String?,
    val toolCalls: List<ToolCall>,
    /** `stop`, `length`, `tool_calls` or `cancelled`. */
    val finishReason: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val timings: Timings,
    val engine: String,
    val device: String,
    /** The runtime's whole answer (an OpenAI `chat.completion` with `mesh`). */
    val rawJson: String,
)

/**
 * How long a chat call took, as the runtime measured it. Times in milliseconds.
 *
 * @property loadMs Loading the model, when this call loaded it.
 * @property prefillMs Reading the prompt.
 * @property ttftMs Until the first token of the answer.
 * @property decodeMs Writing the answer.
 * @property prefillTps Prompt tokens read per second.
 * @property decodeTps Answer tokens written per second.
 * @property reusedTokens Prompt tokens a [ChatRequest.session] let the engine skip.
 * @property imageMs Reading the images.
 * @property audioMs Reading the sounds.
 */
data class Timings(
    val loadMs: Long,
    val prefillMs: Long,
    val ttftMs: Long,
    val decodeMs: Long,
    val prefillTps: Double,
    val decodeTps: Double,
    val reusedTokens: Int,
    val imageMs: Long = 0,
    val audioMs: Long = 0,
)

/**
 * A failure of the runtime. [code] is stable and is what to branch on ([MeshErrorCode]); the
 * message is for people.
 */
class CavsMeshException(
    /** What failed: one of [MeshErrorCode] (`MESH-E-…`). */
    val code: String,
    message: String,
) : RuntimeException(message)

/** The [CavsMeshException.code]s the runtime uses. */
object MeshErrorCode {
    /** A malformed request, or one that asks for something impossible; also a call after [CavsMesh.close]. */
    const val INVALID = "MESH-E-INVALID"

    /** No such model or version in the source, and none on the device. */
    const val NOT_FOUND = "MESH-E-NOT-FOUND"

    /** The source asks for a token, or refused the one given ([MeshConfig.token]). */
    const val UNAUTHORIZED = "MESH-E-UNAUTHORIZED"

    /** The token may not read this. */
    const val FORBIDDEN = "MESH-E-FORBIDDEN"

    /** What was asked for is not available right now. */
    const val UNAVAILABLE = "MESH-E-UNAVAILABLE"

    /** The engine failed while running the model (a GPU failure, for example); the model is unloaded. */
    const val ENGINE = "MESH-E-ENGINE"

    /** The model source (CAVS DB) refused or failed: a download, a signature check, a record. */
    const val CAVS = "MESH-E-CAVS"

    /** What was downloaded does not match what the source promised. */
    const val INTEGRITY = "MESH-E-INTEGRITY"

    /** A bug in the runtime or the SDK. */
    const val INTERNAL = "MESH-E-INTERNAL"

    /** The work was stopped: its collector or coroutine was cancelled. */
    const val CANCELLED = "MESH-E-CANCELLED"

    /** This build, engine or model does not do what was asked (an image to a text-only model, for example). */
    const val UNSUPPORTED = "MESH-E-UNSUPPORTED"
}

/**
 * What was said ([CavsMesh.transcribe]).
 *
 * @property text All of it.
 * @property segments Its sentences, in order (timed when `timestamps` was asked for).
 * @property words Its words with their times, when `timestamps` was asked for; else empty.
 */
data class Transcript(val text: String, val segments: List<Segment>, val words: List<Segment> = emptyList())

/**
 * A stretch of a [Transcript]: a sentence or a word.
 *
 * @property startMs When it starts, in milliseconds from the start of the sound.
 * @property endMs When it ends.
 * @property text What was said.
 */
data class Segment(val startMs: Long, val endMs: Long, val text: String)

/**
 * Speech from [CavsMesh.speak].
 *
 * @property wav A WAV file's bytes.
 * @property sampleRate Its sample rate, in Hz.
 * @property voices The voices the model has, for the `voice` argument.
 */
class Speech(val wav: ByteArray, val sampleRate: Int, val voices: List<String>)

/**
 * A point on an image, normalized from the top left.
 *
 * @property x From 0 (left edge) to 1 (right edge).
 * @property y From 0 (top edge) to 1 (bottom edge).
 */
data class Point(val x: Float, val y: Float)

/** What a [Stroke] says about the pixels it covers (Gallery's Magic touch brushes). */
enum class Brush {
    /** Part of the object. */
    Positive,

    /** Not part of it. */
    Negative,

    /** Drawn around the object. */
    Lasso,
}

/**
 * A stroke drawn over an image.
 *
 * @property points Its points, normalized, in the order drawn.
 * @property brush What it marks.
 */
data class Stroke(val points: List<Point>, val brush: Brush = Brush.Positive)

/**
 * An object's mask from [CavsMesh.segment], the size of the image.
 *
 * @property width The image's width, in pixels.
 * @property height Its height.
 * @property alpha One byte a pixel, row by row from the top left, 0..255: the model's
 *   probability that the pixel is the object's.
 * @property coverage The share of pixels above one half.
 */
class Mask(val width: Int, val height: Int, val alpha: ByteArray, val coverage: Float = 0f)

/**
 * A typed question for [CavsMesh.decide]: the model gives every option a probability and writes
 * no text.
 */
sealed interface Question {
    /** What to look at, beside the options; `null` when they say it all. */
    val instructions: String?

    /** A question answered yes or no. */
    data class YesNo(override val instructions: String? = null) : Question

    /**
     * One of several options.
     *
     * @property options Each option, and what it means (`null`: its name says it).
     * @property multiple Any number of them, for the decision models that answer so.
     */
    data class Choice(
        val options: Map<String, String?>,
        override val instructions: String? = null,
        val multiple: Boolean = false,
    ) : Question {
        constructor(vararg options: String) : this(options.associateWith { null })
    }

    /**
     * A place on a scale.
     *
     * @property levels The scale's levels, the lowest first.
     */
    data class Score(val levels: List<String>, override val instructions: String? = null) : Question
}

/** The answer to a [Question]. */
sealed interface Answer {
    /** @property probability That the answer is yes, 0 to 1. */
    data class YesNo(val probability: Float) : Answer

    /**
     * @property choices The options chosen: one, but for [Question.Choice.multiple].
     * @property probabilities Every option's.
     * @property confidence How sure the model is, 0 to 1.
     */
    data class Choice(
        val choices: List<String>,
        val probabilities: Map<String, Float>,
        val confidence: Float,
    ) : Answer {
        /** The option chosen; `null` when none was. */
        val choice: String? get() = choices.firstOrNull()
    }

    /**
     * @property score The place on the scale, from 0 (its lowest level), between levels too.
     * @property probabilities Every level's, by its number.
     * @property confidence How sure the model is, 0 to 1.
     */
    data class Score(
        val score: Float,
        val probabilities: Map<String, Float>,
        val confidence: Float,
    ) : Answer
}

/**
 * What [CavsMesh.decide] answers.
 *
 * @property answers One [Answer] for each question, by the question's id.
 * @property json The answer as the runtime returned it.
 */
data class Decision(val answers: Map<String, Answer>, val json: String)

/**
 * The backend's model catalog ([CavsMesh.sourcesCatalog]), verified, with what is on this
 * device.
 *
 * @property serial The catalog's serial: a catalog with a lower one is refused.
 * @property offline True when the catalog could not be fetched now (or what was served was
 *   refused) and the copy kept on the device is shown.
 * @property importer The runtime's importer version: a model whose `importerMin` is higher
 *   needs a newer app.
 * @property json The catalog as the runtime returned it: every field of the contract
 *   (cavchat-cloud `docs/SOURCES.md`), for an app that reads more than [models] holds.
 * @property features What the runtime does (`sources`, `range-install`, `ollama-tensors`,
 *   `ollama-quant`…): what a model's [CatalogModel.requires] is checked against.
 */
data class SourcesCatalog(
    val serial: Long,
    val offline: Boolean,
    val importer: Int,
    val models: List<CatalogModel>,
    val json: String,
    val features: List<String> = emptyList(),
)

/**
 * A model of the backend's catalog.
 *
 * @property id What [CavsMesh.ensure] takes, and what the other calls name it by.
 * @property version The catalog's current version of it.
 * @property installedVersion The version on this device, if any.
 * @property updateAvailable A newer version than the one installed: [CavsMesh.update] installs
 *   it ([CavsMesh.ensure] loads the version installed).
 * @property retired It can be removed, not installed.
 * @property publisher Where its bytes come from: `ollama`, `hf` or `cavsdb`.
 * @property sizeBytes Its size on the device once installed.
 * @property importerMin The oldest importer whose conversion this version accepts.
 * @property json The entry as the catalog has it (capabilities, licence, sampling…).
 * @property updateBytes With an update: what it would download on this device (by range from
 *   the version's index, the tensors this device lacks and the other files; else every file),
 *   to show in place of [sizeBytes] ("Update · downloads 683 MB"). `null` when the runtime
 *   could not tell (offline before it found out) or there is no update.
 * @property requires The runtime features this version needs.
 * @property missingFeatures What of [requires] this runtime lacks: empty when it installs.
 *   Otherwise [CavsMesh.ensure] fails with `MESH-E-ENGINE-TOO-OLD`, and the app shows an
 *   update of the app in place of the install.
 * @property reconvert The installed version was converted by an importer older than
 *   [importerMin]: [CavsMesh.ensure] converts it again from its source (downloads and
 *   `convert` progress, as an install) before it loads, at the same version. Show it as an
 *   update ("Convert again"), not as a new install.
 * @property reconvertBytes With [reconvert]: what converting it again downloads on this
 *   device. `0` when it is converted again from what the device holds (a GGUF kept as it
 *   is); otherwise its version's files, less what is already downloaded (a quantized
 *   version, a directory). Ask the user before [CavsMesh.ensure] when it is not `0`.
 *   `null` without [reconvert].
 */
data class CatalogModel(
    val id: String,
    val name: String,
    val kind: String,
    val version: Long,
    val installed: Boolean,
    val installedVersion: Long?,
    val updateAvailable: Boolean,
    val retired: Boolean,
    val publisher: String,
    val sizeBytes: Long,
    val importerMin: Int,
    val license: String?,
    val json: String,
    val updateBytes: Long? = null,
    val requires: List<String> = emptyList(),
    val missingFeatures: List<String> = emptyList(),
    val reconvert: Boolean = false,
    val reconvertBytes: Long? = null,
) {
    /** This runtime installs it: nothing of [requires] is missing and it is not retired. */
    val installable: Boolean get() = missingFeatures.isEmpty() && !retired
}

/**
 * A model the source offers ([CavsMesh.catalog]), at its latest version.
 *
 * @property name The model's name in the source.
 * @property manifestId Exactly which weights the version is.
 * @property bytes Its download size.
 * @property labels What the source says about it (`family`, `quantization`…).
 */
data class RemoteModel(
    val name: String,
    /** `vN`. */
    val version: String,
    val manifestId: String,
    val bytes: Long,
    /** `gguf`, `hf`, `onnx` or `other`. */
    val format: String,
    val labels: Map<String, String> = emptyMap(),
) {
    /** `name@vN`: what [CavsMesh.ensure] takes for exactly this version. */
    val reference: String get() = "$name@$version"
}

/**
 * A model on the device ([CavsMesh.installed]).
 *
 * @property model A catalog model's id ([MeshConfig.catalog]); else `name@vN`.
 * @property manifestId Exactly which weights.
 * @property bytesOnDisk What it takes in [MeshConfig.dataDir].
 * @property loaded Whether it is in memory now.
 * @property catalogVersion The catalog version installed, for a catalog model (one installed
 *   from a hub as `id@v1` counts as version 1); `null` otherwise.
 * @property reference The store's `name@vN` of a catalog model; `null` otherwise.
 * @property importer The importer that converted it (`0`: not converted on the device, or
 *   a runtime before 0.9.7 did not say).
 */
data class InstalledModel(
    val model: String,
    val manifestId: String,
    val bytesOnDisk: Long,
    val loaded: Boolean,
    val catalogVersion: Long? = null,
    val reference: String? = null,
    val importer: Int = 0,
)

/**
 * What the runtime sees on this device ([CavsMesh.deviceInfo]).
 *
 * @property version The runtime's version.
 * @property importer The runtime's importer version (`0` from a runtime before 0.9.5).
 * @property features What the runtime does (`sources`, `range-install`, `ollama-tensors`,
 *   `ollama-quant`…), as `serve`'s `/v1/status` says it: what a catalog model's
 *   [CatalogModel.requires] is checked against. Empty from a runtime before 0.9.5.
 * @property engines The engines this build has (`native`, …).
 * @property cpu The CPU.
 * @property gpus The GPUs it can use; empty when none.
 * @property memory The device's memory.
 * @property rawJson The runtime's whole answer.
 */
data class DeviceInfo(
    val version: String,
    val engines: List<String>,
    val cpu: CpuInfo,
    val gpus: List<GpuInfo>,
    val memory: MemoryInfo,
    val rawJson: String,
    val importer: Int = 0,
    val features: List<String> = emptyList(),
)

/**
 * The CPU.
 *
 * @property arch Its architecture (`aarch64`, `x86_64`).
 * @property cores Its cores.
 * @property features The instruction set extensions the runtime found, as it names them.
 */
data class CpuInfo(val arch: String, val cores: Int, val features: List<String>)

/**
 * A GPU.
 *
 * @property name Its name, as the system reports it.
 * @property backend How the runtime reaches it: `metal`, `vulkan`, `dx12`, `gl`…
 * @property memory Its memory in bytes; 0 when unknown.
 */
data class GpuInfo(val name: String, val backend: String, val memory: Long)

/**
 * The device's memory.
 *
 * @property total All of it, in bytes; 0 when unknown.
 * @property available What is free now, in bytes; 0 when unknown.
 */
data class MemoryInfo(val total: Long, val available: Long)
