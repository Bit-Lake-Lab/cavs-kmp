package com.bitlakelab.cavs.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The models an app offers: one [CatalogEntry] per model a user can pick, and the CAVS DB
 * repository ([source]) they are pulled from. An app ships one and may refresh it from a URL
 * ([CatalogClient]).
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

    fun encode(): String = Catalogs.json.encodeToString(serializer(), this)

    companion object {
        const val SCHEMA = 1

        /** A catalog from its JSON; unknown fields are ignored. */
        fun parse(text: String): ModelCatalog = Catalogs.json.decodeFromString(serializer(), text)
    }
}

@Serializable
data class CatalogEntry(
    val id: String,
    val displayName: String = id,
    val description: String = "",
    /** The CAVS DB reference the mesh ensures (`gemma-4-e4b-it@latest`, `name@v3`, …). */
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
    fun can(capability: String): Boolean = capability in capabilities
}

/** Settings a chat with the model starts from. */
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

@Serializable
data class License(
    val id: String,
    val url: String = "",
    /** The user must accept the license before the model is downloaded. */
    val mustAccept: Boolean = false,
)

/** Where the weights came from: a Hugging Face repository and revision. */
@Serializable
data class Origin(
    val repo: String,
    val revision: String? = null,
)

/** Google AI Edge Gallery's task ids, so features map one to one. */
object Tasks {
    const val LLM_CHAT = "llm_chat"
    const val LLM_PROMPT_LAB = "llm_prompt_lab"
    const val LLM_AGENT_CHAT = "llm_agent_chat"
    const val LLM_ASK_IMAGE = "llm_ask_image"
    const val LLM_ASK_AUDIO = "llm_ask_audio"
    const val LLM_TINY_GARDEN = "llm_tiny_garden"
    const val LLM_MOBILE_ACTIONS = "llm_mobile_actions"
    const val SMART_ALBUM = "smart_album"
    const val VIDEO_MOMENT_FINDER = "video_moment_finder"
    const val DECISION_LAB = "decision_lab"
    const val MP_SCRAPBOOK = "mp_scrapbook"
    const val TTS = "tts"
    const val ASR = "asr"

    val ALL = listOf(
        LLM_CHAT, LLM_PROMPT_LAB, LLM_AGENT_CHAT, LLM_ASK_IMAGE, LLM_ASK_AUDIO, LLM_TINY_GARDEN,
        LLM_MOBILE_ACTIONS, SMART_ALBUM, VIDEO_MOMENT_FINDER, DECISION_LAB, MP_SCRAPBOOK, TTS, ASR,
    )
}

object Capabilities {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val AUDIO = "audio"
    const val TOOLS = "tools"
    const val THINKING = "thinking"
    const val EMBEDDING = "embedding"
    const val SPEECH = "speech"
    const val TRANSCRIPTION = "transcription"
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
