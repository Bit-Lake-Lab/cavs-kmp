package com.bitlakelab.cavs.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The models an app offers: one [CatalogEntry] per model a user can pick, and the CAVS DB
 * repository ([source]) they are pulled from. An app ships one and may refresh it from a URL
 * ([CatalogClient]).
 *
 * @property schema The catalog format's version ([SCHEMA]).
 * @property source The model source the entries are pulled from (`MeshConfig.source`); empty
 *   when the app sets it elsewhere.
 * @property models The entries, in the order to show them.
 */
@Serializable
data class ModelCatalog(
    val schema: Int = 1,
    val source: String = "",
    val models: List<CatalogEntry> = emptyList(),
) {
    /** The entry with this [CatalogEntry.id], if there is one. */
    fun entry(id: String): CatalogEntry? = models.firstOrNull { it.id == id }

    /** The entries that serve a task ([Tasks]), in catalog order. */
    fun forTask(task: String): List<CatalogEntry> = models.filter { task in it.tasks }

    /** This catalog as JSON. */
    fun encode(): String = Catalogs.json.encodeToString(serializer(), this)

    /** Reading catalogs. */
    companion object {
        /** The catalog schema this SDK reads; [CatalogClient] refuses catalogs of a higher one. */
        const val SCHEMA = 1

        /** A catalog from its JSON; unknown fields are ignored. */
        fun parse(text: String): ModelCatalog = Catalogs.json.decodeFromString(serializer(), text)
    }
}

/**
 * A model a user can pick.
 *
 * @property id The entry's id in the catalog, stable across versions of the model.
 * @property displayName The name to show.
 * @property description What the model is good for, to show.
 * @property defaults The settings a chat with it starts from.
 * @property license Its licence, when the catalog says.
 * @property origin Where its weights came from, when the catalog says.
 */
@Serializable
data class CatalogEntry(
    val id: String,
    val displayName: String = id,
    val description: String = "",
    /** The CAVS DB reference the mesh ensures: `gemma-4-e4b-it` (the newest version) or `name@v3`. */
    val model: String,
    /** The download size, 0 when unknown. */
    val bytes: Long = 0,
    /** The least RAM, in GB, the model runs well in; `null` when the catalog does not say. */
    val minRamGb: Double? = null,
    /** Google AI Edge Gallery task ids ([Tasks]). */
    val tasks: List<String> = emptyList(),
    /** What the model takes and does ([Capabilities]). */
    val capabilities: List<String> = emptyList(),
    val defaults: ModelDefaults = ModelDefaults(),
    val license: License? = null,
    val origin: Origin? = null,
) {
    /** Whether the model has [capability] (one of [Capabilities]). */
    fun can(capability: String): Boolean = capability in capabilities
}

/**
 * Settings a chat with the model starts from; `null` when the catalog does not say.
 *
 * @property topK Top-k sampling.
 * @property topP Top-p (nucleus) sampling.
 * @property temperature Sampling temperature.
 * @property maxTokens The most tokens an answer may have.
 * @property maxContext The longest context the model should be given, in tokens.
 */
@Serializable
data class ModelDefaults(
    val topK: Int? = null,
    val topP: Double? = null,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val maxContext: Int? = null,
    /** Preferred devices, best first: `gpu`, `cpu`. */
    val devices: List<String> = emptyList(),
)

/**
 * The model's licence.
 *
 * @property id A short identifier (`gemma`, `apache-2.0`…).
 * @property url Where its terms are.
 */
@Serializable
data class License(
    val id: String,
    val url: String = "",
    /** The user must accept the license before the model is downloaded. */
    val mustAccept: Boolean = false,
)

/**
 * Where the weights came from.
 *
 * @property repo A Hugging Face repository (`google/gemma-3-270m-it`).
 * @property revision The revision (a commit) the weights were taken from.
 */
@Serializable
data class Origin(
    val repo: String,
    val revision: String? = null,
)

/** Google AI Edge Gallery's task ids, so features map one to one. */
object Tasks {
    /** Chat. */
    const val LLM_CHAT = "llm_chat"

    /** Single prompts with templates. */
    const val LLM_PROMPT_LAB = "llm_prompt_lab"

    /** Chat with tools (an agent). */
    const val LLM_AGENT_CHAT = "llm_agent_chat"

    /** Questions about an image. */
    const val LLM_ASK_IMAGE = "llm_ask_image"

    /** Questions about a sound. */
    const val LLM_ASK_AUDIO = "llm_ask_audio"

    /** Gallery's Tiny Garden game (function calling). */
    const val LLM_TINY_GARDEN = "llm_tiny_garden"

    /** Phone actions from requests (function calling). */
    const val LLM_MOBILE_ACTIONS = "llm_mobile_actions"

    /** Photo search by content (embeddings). */
    const val SMART_ALBUM = "smart_album"

    /** Finding moments in a video. */
    const val VIDEO_MOMENT_FINDER = "video_moment_finder"

    /** Gallery's Decision Lab. */
    const val DECISION_LAB = "decision_lab"

    /** Cut-outs from photos (segmentation). */
    const val MP_SCRAPBOOK = "mp_scrapbook"

    /** Text to speech. */
    const val TTS = "tts"

    /** Speech to text. */
    const val ASR = "asr"

    /** Every task id above. */
    val ALL = listOf(
        LLM_CHAT, LLM_PROMPT_LAB, LLM_AGENT_CHAT, LLM_ASK_IMAGE, LLM_ASK_AUDIO, LLM_TINY_GARDEN,
        LLM_MOBILE_ACTIONS, SMART_ALBUM, VIDEO_MOMENT_FINDER, DECISION_LAB, MP_SCRAPBOOK, TTS, ASR,
    )
}

/** What a model takes and does ([CatalogEntry.capabilities]). */
object Capabilities {
    /** Reads and writes text. */
    const val TEXT = "text"

    /** Takes images. */
    const val IMAGE = "image"

    /** Takes sounds. */
    const val AUDIO = "audio"

    /** Calls tools. */
    const val TOOLS = "tools"

    /** Has a thinking mode. */
    const val THINKING = "thinking"

    /** Makes embeddings. */
    const val EMBEDDING = "embedding"

    /** Speaks (text to speech). */
    const val SPEECH = "speech"

    /** Transcribes (speech to text). */
    const val TRANSCRIPTION = "transcription"

    /** Segments images. */
    const val SEGMENTATION = "segmentation"
}

internal object Catalogs {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = false
    }
}
