package com.bitlakelab.cavs.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.bitlakelab.cavs.mesh.CavsMesh
import com.bitlakelab.cavs.mesh.ChatEvent
import com.bitlakelab.cavs.mesh.ChatMessage
import com.bitlakelab.cavs.mesh.ChatRequest
import com.bitlakelab.cavs.mesh.ChatResponse
import com.bitlakelab.cavs.mesh.Part
import com.bitlakelab.cavs.mesh.Role
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * One message of a [ChatState] conversation, as the screen shows it.
 *
 * @property id Stable for the message's life: use it as the list item's key.
 * @property role [Role.User] or [Role.Assistant].
 * @property text The text so far; it grows while [isStreaming].
 * @property attachments Images and sounds the user sent with it.
 * @property isStreaming True while the model is still writing this answer.
 * @property response The runtime's whole response once the answer is complete: timings, tokens,
 *   tool calls, the device it ran on.
 * @property stopped True when the answer was stopped before the model finished it.
 * @property error Why the answer failed, when it did.
 */
@Immutable
data class ChatEntry(
    val id: Long,
    val role: Role,
    val text: String,
    val attachments: List<Part> = emptyList(),
    val isStreaming: Boolean = false,
    val response: ChatResponse? = null,
    val stopped: Boolean = false,
    val error: Throwable? = null,
)

/**
 * How a [ChatState] asks the model; `null` fields use the model's defaults.
 *
 * @property systemPrompt Instructions sent before the conversation.
 * @property temperature Sampling temperature (0: always the most likely token).
 * @property topK Top-k sampling.
 * @property topP Top-p sampling.
 * @property maxTokens The most tokens an answer may have.
 * @property reasoning The model's thinking mode, where it has one.
 */
@Immutable
data class ChatSettings(
    val systemPrompt: String? = null,
    val temperature: Float? = null,
    val topK: Int? = null,
    val topP: Float? = null,
    val maxTokens: Int? = null,
    val reasoning: Boolean = false,
)

/**
 * A conversation with a model, as Compose state: [messages] grows as the user sends and the
 * model answers, the answer's text streaming into its [ChatEntry].
 *
 * - The text reaches the snapshot at most every [textUpdateMs] milliseconds (the first piece at
 *   once, the rest no later than the end), so a fast model does not recompose for every token.
 * - [stop] cancels the answer: the runtime stops writing, and the entry keeps the text so far,
 *   marked [ChatEntry.stopped].
 * - A failure ends the answer with [ChatEntry.error] and sets [error]; the conversation goes on.
 * - Every request carries the same session id, so the runtime reuses what it already read of
 *   the conversation; [clear] starts a new one.
 *
 * Create one with [rememberChatState], or directly with any `chatStream`-shaped function.
 *
 * @param scope Where answers are produced; its cancellation stops them.
 * @param chatStream What answers: [CavsMesh.chatStream].
 * @param resetSession Called with the old session's id by [clear], to free what the runtime
 *   kept for it ([CavsMesh.resetSession]); optional.
 * @param textUpdateMs The least time between two updates of a streaming answer's text.
 */
@Stable
class ChatState(
    private val scope: CoroutineScope,
    private val chatStream: (model: String, request: ChatRequest) -> Flow<ChatEvent>,
    private val resetSession: (suspend (session: String) -> Unit)? = null,
    private val textUpdateMs: Long = DEFAULT_TEXT_UPDATE_MS,
) {
    private val entries = mutableStateListOf<ChatEntry>()

    /** The conversation, oldest first. */
    val messages: List<ChatEntry> get() = entries

    /** True while an answer is being written. */
    var isStreaming: Boolean by mutableStateOf(false)
        private set

    /** The last answer's failure, until the next [send] or [clear]. */
    var error: Throwable? by mutableStateOf(null)
        private set

    /** How the model is asked; takes effect at the next [send]. */
    var settings: ChatSettings by mutableStateOf(ChatSettings())

    /** The runtime session this conversation uses ([ChatRequest.session]). */
    var session: String = newSession()
        private set

    private var nextId = 0L
    private var job: Job? = null

    /** Which answer is current: one that was stopped or cleared must not touch the state after. */
    private var generation = 0

    /**
     * Send [text] (with [attachments], for models that take images or sounds) to [model] and
     * stream its answer into [messages]. [model] is the reference the model was made ready
     * with ([ModelState.Ready.reference]).
     *
     * @return false, and nothing is sent, while another answer is being written or when there
     *   is nothing to send.
     */
    fun send(model: String, text: String, attachments: List<Part> = emptyList()): Boolean {
        if (isStreaming || (text.isBlank() && attachments.isEmpty())) return false
        error = null
        entries += ChatEntry(nextId++, Role.User, text, attachments)
        val request = request()
        val answer = ChatEntry(nextId++, Role.Assistant, "", isStreaming = true)
        entries += answer
        isStreaming = true
        val current = ++generation
        job = scope.launch {
            val clock = TimeSource.Monotonic
            val sb = StringBuilder()
            var shown = 0
            var last: TimeSource.Monotonic.ValueTimeMark? = null
            fun show(final: ChatEntry.() -> ChatEntry = { this }) {
                update(answer.id) { copy(text = sb.toString()).final() }
                shown = sb.length
                last = clock.markNow()
            }
            try {
                chatStream(model, request).collect { e ->
                    when (e) {
                        is ChatEvent.Delta -> {
                            sb.append(e.text)
                            val at = last
                            if (at == null || at.elapsedNow().inWholeMilliseconds >= textUpdateMs) show()
                        }
                        is ChatEvent.Done -> {
                            if (sb.isEmpty()) sb.append(e.response.text)
                            show { copy(isStreaming = false, response = e.response) }
                        }
                    }
                }
                // A stream that ended without Done: keep what came.
                update(answer.id) { if (isStreaming) copy(text = sb.toString(), isStreaming = false) else this }
            } catch (e: CancellationException) {
                update(answer.id) { copy(text = sb.toString(), isStreaming = false, stopped = true) }
                throw e
            } catch (e: Throwable) {
                update(answer.id) { copy(text = sb.toString(), isStreaming = false, error = e) }
                if (generation == current) error = e
            } finally {
                if (shown < sb.length) update(answer.id) { copy(text = sb.toString()) }
                if (generation == current) isStreaming = false
            }
        }
        return true
    }

    /** Stop the answer being written; it keeps the text so far. */
    fun stop() {
        job?.cancel()
    }

    /** Stop any answer, forget the conversation, and start a new runtime session. */
    fun clear() {
        job?.cancel()
        job = null
        generation++
        entries.clear()
        error = null
        isStreaming = false
        val old = session
        session = newSession()
        resetSession?.let { reset -> scope.launch { runCatching { reset(old) } } }
    }

    /** The request for the conversation so far, the newest user message last. */
    private fun request(): ChatRequest {
        val s = settings
        val history = buildList {
            s.systemPrompt?.takeIf { it.isNotBlank() }?.let { add(ChatMessage.system(it)) }
            entries.forEach { m ->
                when {
                    m.role == Role.User -> add(ChatMessage(Role.User, m.attachments + listOfNotNull(m.text.takeIf { it.isNotEmpty() }?.let { Part.Text(it) })))
                    m.role == Role.Assistant && m.error == null && (m.text.isNotEmpty() || m.response?.toolCalls?.isNotEmpty() == true) ->
                        add(ChatMessage(Role.Assistant, listOf(Part.Text(m.text)), toolCalls = m.response?.toolCalls.orEmpty()))
                }
            }
        }
        return ChatRequest(
            messages = history,
            temperature = s.temperature,
            topK = s.topK,
            topP = s.topP,
            maxTokens = s.maxTokens,
            reasoning = s.reasoning,
            session = session,
        )
    }

    private inline fun update(id: Long, change: ChatEntry.() -> ChatEntry) {
        val i = entries.indexOfLast { it.id == id }
        if (i >= 0) entries[i] = entries[i].change()
    }

    /** Defaults. */
    companion object {
        /** About 30 text updates a second, whatever the model's speed. */
        const val DEFAULT_TEXT_UPDATE_MS: Long = 33

        private fun newSession(): String = "chat-" + Random.nextLong().toULong().toString(16)
    }
}

/**
 * A [ChatState] over [mesh], for as long as this call stays in the composition. Leaving it
 * stops the answer being written.
 */
@Composable
fun rememberChatState(mesh: CavsMesh): ChatState {
    val scope = rememberCoroutineScope()
    return remember(mesh, scope) { ChatState(scope, mesh::chatStream, mesh::resetSession) }
}
