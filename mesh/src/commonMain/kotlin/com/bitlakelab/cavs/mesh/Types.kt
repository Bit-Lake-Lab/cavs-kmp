package com.bitlakelab.cavs.mesh

/**
 * Where the mesh keeps its models ([dataDir]: the app's CAVS DB cache and pins) and the
 * CAVS DB repository they come from ([source]: `https://host/r/<repo>` or a path).
 * [requires] are checked on every model before it runs (`signed-by <hex public key>`).
 */
data class MeshConfig(
    val dataDir: String,
    val source: String,
    val token: String? = null,
    val requires: List<String> = emptyList(),
)

enum class Device { Cpu, Gpu, Auto }

/**
 * How a model is made ready: the engine (`native`, the mesh's own), the device it computes
 * on, its threads and context (positions), and engine arguments passed as they are.
 */
data class EnsureOptions(
    val engine: String = "native",
    val device: Device = Device.Auto,
    val threads: Int? = null,
    val context: Int? = null,
    val engineArgs: Map<String, String> = emptyMap(),
)

sealed interface EnsureEvent {
    /**
     * [phase] is `resolve`, `fetch`, `verify`, `materialize` or `load`; [done] and [total] are
     * bytes while fetching and steps otherwise ([total] 0: unknown).
     */
    data class Progress(val phase: String, val done: Long, val total: Long) : EnsureEvent

    /** The model is ready: [model] is `name@vN`, [manifestId] exactly which weights. */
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
    val minP: Float? = null,
)

data class ChatMessage(
    val role: Role,
    val parts: List<Part>,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
) {
    companion object {
        fun system(text: String) = ChatMessage(Role.System, listOf(Part.Text(text)))
        fun user(text: String) = ChatMessage(Role.User, listOf(Part.Text(text)))
        fun assistant(text: String) = ChatMessage(Role.Assistant, listOf(Part.Text(text)))

        /** A tool's answer to the call [toolCallId]. */
        fun tool(toolCallId: String, result: String) =
            ChatMessage(Role.Tool, listOf(Part.Text(result)), toolCallId = toolCallId)
    }
}

enum class Role { System, User, Assistant, Tool }

sealed interface Part {
    data class Text(val text: String) : Part

    /**
     * PNG, JPEG or WebP bytes; [mime] as `image/png`, `image/jpeg`, `image/webp`. [detail]:
     * how many tokens the model spends on it (OpenAI's `detail`).
     */
    class Image(val bytes: ByteArray, val mime: String, val detail: ImageDetail = ImageDetail.Auto) : Part

    /** A WAV file's bytes (any rate, mono or stereo). */
    class Audio(val wav: ByteArray) : Part
}

/**
 * How finely a model looks at an image: Gemma 4 spends 70 tokens on it at [Low], 560 at
 * [High], 280 at [Auto].
 */
enum class ImageDetail { Auto, Low, High }

/** An OpenAI function tool; [parametersJson] is its JSON Schema. */
data class ToolSpec(val name: String, val description: String, val parametersJson: String)

/** A call the model made; [argumentsJson] is a JSON object as text. */
data class ToolCall(val id: String, val name: String, val argumentsJson: String)

sealed interface ChatEvent {
    data class Delta(val text: String) : ChatEvent
    data class Done(val response: ChatResponse) : ChatEvent
}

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

/** A failure of the runtime; [code] is `MESH-E-…` (`MESH-E-CANCELLED`, `MESH-E-UNSUPPORTED`…). */
class CavsMeshException(val code: String, message: String) : RuntimeException(message)

/**
 * What was said: the text, its sentences ([segments]) and, when asked for with `timestamps`,
 * its [words], each with its times.
 */
data class Transcript(val text: String, val segments: List<Segment>, val words: List<Segment> = emptyList())

data class Segment(val startMs: Long, val endMs: Long, val text: String)

/** A WAV file's bytes, its sample rate, and the voices the model has. */
class Speech(val wav: ByteArray, val sampleRate: Int, val voices: List<String>)

/** A point on an image, normalized to 0..1 from the top left. */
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

/** A stroke drawn over an image: its points, normalized, in the order drawn. */
data class Stroke(val points: List<Point>, val brush: Brush = Brush.Positive)

/**
 * One byte a pixel, row by row, 0..255 (the model's probability that the pixel is the
 * object's); [coverage] is the share of pixels above one half.
 */
class Mask(val width: Int, val height: Int, val alpha: ByteArray, val coverage: Float = 0f)

/** A model the source offers. */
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

/** A model on the device. */
data class InstalledModel(
    /** `name@vN`. */
    val model: String,
    val manifestId: String,
    val bytesOnDisk: Long,
    val loaded: Boolean,
)

data class DeviceInfo(
    val version: String,
    val engines: List<String>,
    val cpu: CpuInfo,
    val gpus: List<GpuInfo>,
    val memory: MemoryInfo,
    val rawJson: String,
)

data class CpuInfo(val arch: String, val cores: Int, val features: List<String>)

/** [backend] is `metal`, `vulkan`, `dx12`, `gl`…; [memory] in bytes, 0 when unknown. */
data class GpuInfo(val name: String, val backend: String, val memory: Long)

/** Bytes; 0 when unknown. */
data class MemoryInfo(val total: Long, val available: Long)
