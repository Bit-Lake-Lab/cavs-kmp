package com.bitlakelab.cavs.compose

import com.bitlakelab.cavs.mesh.CavsMeshException
import com.bitlakelab.cavs.mesh.ChatEvent
import com.bitlakelab.cavs.mesh.ChatRequest
import com.bitlakelab.cavs.mesh.ChatResponse
import com.bitlakelab.cavs.mesh.MeshErrorCode
import com.bitlakelab.cavs.mesh.Part
import com.bitlakelab.cavs.mesh.Role
import com.bitlakelab.cavs.mesh.Timings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatStateTest {
    /** A model that answers with [pieces], recording each request; [hold] keeps it writing until cancelled. */
    private class FakeModel(val pieces: List<String>, val hold: Boolean = false, val failWith: Throwable? = null) {
        val requests = mutableListOf<Pair<String, ChatRequest>>()
        val textsSeen = mutableListOf<String>()
        lateinit var state: ChatState
        fun chatStream(model: String, request: ChatRequest): Flow<ChatEvent> = flow {
            requests += model to request
            for (p in pieces) {
                emit(ChatEvent.Delta(p))
                textsSeen += state.messages.last().text
            }
            failWith?.let { throw it }
            if (hold) awaitCancellation()
            emit(ChatEvent.Done(ChatResponse(pieces.joinToString(""), null, emptyList(), "stop", 4, pieces.size, Timings(0, 1, 2, 3, 1.0, 2.0, 0), "native", "cpu", "{}")))
        }
    }

    @Test
    fun anAnswerStreamsIntoTheConversation() = runTest {
        val model = FakeModel(listOf("Par", "is", "."))
        val chat = ChatState(this, model::chatStream, textUpdateMs = 0).also { model.state = it }
        assertTrue(chat.send("tiny@v1", "Capital of France?"))
        assertTrue(chat.isStreaming)
        assertEquals(listOf(Role.User, Role.Assistant), chat.messages.map { it.role })
        assertTrue(chat.messages.last().isStreaming)
        advanceUntilIdle()
        assertEquals(listOf("Par", "Paris", "Paris."), model.textsSeen, "every piece shown with no throttling")
        val answer = chat.messages.last()
        assertEquals("Paris.", answer.text)
        assertFalse(answer.isStreaming)
        assertEquals("stop", answer.response?.finishReason)
        assertFalse(chat.isStreaming)
        assertNull(chat.error)
        assertNotEquals(chat.messages[0].id, chat.messages[1].id)
    }

    @Test
    fun aFastStreamIsShownInBatchesAndNothingIsLost() = runTest {
        val pieces = (1..50).map { "w$it " }
        val model = FakeModel(pieces)
        val chat = ChatState(this, model::chatStream, textUpdateMs = 60_000).also { model.state = it }
        chat.send("tiny@v1", "Count")
        advanceUntilIdle()
        // The first piece at once; nothing else until the end.
        assertEquals(setOf("w1 "), model.textsSeen.toSet())
        assertEquals(pieces.joinToString(""), chat.messages.last().text)
    }

    @Test
    fun theConversationGoesBackToTheModelInOneSession() = runTest {
        val model = FakeModel(listOf("Hello"))
        val chat = ChatState(this, model::chatStream, textUpdateMs = 0).also { model.state = it }
        chat.settings = ChatSettings(systemPrompt = "Be brief.", temperature = 0f, maxTokens = 64)
        chat.send("tiny@v1", "Hi")
        advanceUntilIdle()
        val image = Part.Image(byteArrayOf(1, 2), "image/png")
        chat.send("tiny@v1", "And this?", listOf(image))
        advanceUntilIdle()
        val (first, second) = model.requests.map { it.second }
        assertEquals(first.session, second.session)
        assertEquals(0f, second.temperature)
        assertEquals(64, second.maxTokens)
        assertEquals(listOf(Role.System, Role.User, Role.Assistant, Role.User), second.messages.map { it.role })
        assertEquals("Hello", (second.messages[2].parts.single() as Part.Text).text)
        assertEquals(listOf(image, Part.Text("And this?")), second.messages[3].parts)
        assertEquals(chat.session, second.session)
    }

    @Test
    fun stopKeepsTheTextSoFar() = runTest {
        val model = FakeModel(listOf("Once ", "upon "), hold = true)
        val chat = ChatState(this, model::chatStream, textUpdateMs = 0).also { model.state = it }
        chat.send("tiny@v1", "A story")
        advanceUntilIdle()
        assertTrue(chat.isStreaming)
        assertFalse(chat.send("tiny@v1", "Another"), "one answer at a time")
        chat.stop()
        advanceUntilIdle()
        val answer = chat.messages.last()
        assertEquals("Once upon ", answer.text)
        assertTrue(answer.stopped)
        assertFalse(answer.isStreaming)
        assertFalse(chat.isStreaming)
        assertTrue(chat.send("tiny@v1", "Go on"), "the conversation goes on")
        chat.stop()
        advanceUntilIdle()
    }

    @Test
    fun aFailureEndsTheAnswerAndTheNextSendClearsIt() = runTest {
        val failing = FakeModel(listOf("Par"), failWith = CavsMeshException(MeshErrorCode.ENGINE, "the GPU failed"))
        val chat = ChatState(this, failing::chatStream, textUpdateMs = 0).also { failing.state = it }
        chat.send("tiny@v1", "Capital of France?")
        advanceUntilIdle()
        val answer = chat.messages.last()
        assertEquals("Par", answer.text)
        assertEquals(MeshErrorCode.ENGINE, assertIs<CavsMeshException>(answer.error).code)
        assertEquals(MeshErrorCode.ENGINE, (chat.error as CavsMeshException).code)
        assertFalse(chat.isStreaming)
        chat.send("tiny@v1", "Again")
        assertNull(chat.error)
        advanceUntilIdle()
        // The failed answer is not sent back to the model.
        val again = failing.requests.last().second.messages
        assertEquals(listOf(Role.User, Role.User), again.map { it.role })
    }

    @Test
    fun clearForgetsAndStartsANewSession() = runTest {
        val reset = CompletableDeferred<String>()
        val model = FakeModel(listOf("x"), hold = true)
        val chat = ChatState(this, model::chatStream, resetSession = { reset.complete(it) }, textUpdateMs = 0).also { model.state = it }
        val before = chat.session
        chat.send("tiny@v1", "Hi")
        advanceUntilIdle()
        chat.clear()
        assertTrue(chat.messages.isEmpty())
        assertFalse(chat.isStreaming)
        // Sent before the cancelled answer has finished: that one must not end this one.
        assertTrue(chat.send("tiny@v1", "Hello again"))
        advanceUntilIdle()
        assertTrue(chat.isStreaming)
        assertEquals(listOf("Hello again", "x"), chat.messages.map { it.text })
        assertEquals(before, reset.await())
        assertNotEquals(before, chat.session)
        assertEquals(chat.session, model.requests.last().second.session)
        chat.stop()
        advanceUntilIdle()
    }
}
