package com.bitlakelab.cavs.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.bitlakelab.cavs.mesh.ChatEvent
import com.bitlakelab.cavs.mesh.ChatRequest
import com.bitlakelab.cavs.mesh.Role
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.map
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The chat list on the desktop: while an answer streams it keeps the newest line in view; once
 * the user scrolls back it stays where they put it; the scroll-to-bottom control and a new
 * message follow again. Streaming never scrolls inside a layout pass (Compose would throw).
 */
@OptIn(ExperimentalTestApi::class)
class ChatMessageListTest {
    private fun SemanticsNodeInteraction.range() = fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
    private fun SemanticsNodeInteraction.atEnd() = range().let { it.value() >= it.maxValue() - 1f }

    @Test
    fun followsTheAnswerUntilTheUserScrollsUp() = runComposeUiTest {
        val user = ChatEntry(1, Role.User, "Tell me a long story")
        var answer by mutableStateOf("")
        setContent {
            ChatMessageList(
                listOf(user, ChatEntry(2, Role.Assistant, answer, isStreaming = true)),
                modifier = Modifier.width(400.dp).height(300.dp),
                scrollToBottom = { onClick ->
                    Box(Modifier.align(Alignment.BottomCenter).size(40.dp).testTag("to-bottom").clickable(onClick = onClick))
                },
            ) { entry -> BasicText(entry.text, Modifier.fillMaxWidth()) }
        }
        val list = onNodeWithTag(ChatMessageListTestTag)
        // Scrolling up while everything fits does not stop the following.
        list.performMouseInput { scroll(-10f) }
        fun grow(lines: Int) {
            answer += (1..lines).joinToString("") { "Line ${answer.length + it} of the story goes on.\n\n" }
        }
        repeat(6) {
            grow(4)
            waitUntil(timeoutMillis = 5_000) { list.atEnd() }
        }
        assertTrue(list.range().maxValue() > 300f, "taller than the viewport: ${list.range()}")
        // The user scrolls back up: the list stops following.
        list.performMouseInput { scroll(-10f) }
        waitForIdle()
        val held = list.range().value()
        assertTrue(!list.atEnd(), "scrolled back")
        grow(8)
        waitUntil(timeoutMillis = 5_000) { list.range().maxValue() > held + 50f }
        assertEquals(held, list.range().value(), "stays where the user put it")
        // The control brings it back, and following resumes.
        onNodeWithTag("to-bottom").performClick()
        waitUntil(timeoutMillis = 5_000) { list.atEnd() }
        grow(4)
        waitUntil(timeoutMillis = 5_000) { list.atEnd() }
    }

    @Test
    fun aChatStateStreamsIntoTheListAndANewMessageFollowsAgain() = runComposeUiTest {
        // A model whose pieces the test hands over one by one.
        val pieces = Channel<String>(Channel.UNLIMITED)
        val model: (String, ChatRequest) -> Flow<ChatEvent> = { _, _ -> pieces.consumeAsFlow().map { ChatEvent.Delta(it) } }
        lateinit var chat: ChatState
        setContent {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            chat = androidx.compose.runtime.remember { ChatState(scope, model, textUpdateMs = 0) }
            ChatMessageList(chat.messages, Modifier.width(400.dp).height(300.dp)) { entry ->
                BasicText(entry.text, Modifier.fillMaxWidth())
            }
        }
        val list = onNodeWithTag(ChatMessageListTestTag)
        runOnIdle { chat.send("m", "Go") }
        repeat(40) { i -> pieces.trySend("Piece $i of a long answer that wraps over the line.\n") }
        waitUntil(timeoutMillis = 5_000) { chat.messages.last().text.lines().size > 40 }
        waitUntil(timeoutMillis = 5_000) { list.atEnd() }
        list.performMouseInput { scroll(-10f) }
        waitForIdle()
        assertTrue(!list.atEnd(), "scrolled back")
        // The user's next message brings the list back to the end.
        runOnIdle { chat.stop() }
        waitUntil(timeoutMillis = 5_000) { !chat.isStreaming }
        runOnIdle { chat.send("m", "And then?") }
        waitUntil(timeoutMillis = 5_000) { list.atEnd() }
        runOnIdle { chat.stop() }
    }
}
