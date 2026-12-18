package com.bitlakelab.cavs.compose

import com.bitlakelab.cavs.mesh.CavsMeshException
import com.bitlakelab.cavs.mesh.EnsureEvent
import com.bitlakelab.cavs.mesh.EnsureOptions
import com.bitlakelab.cavs.mesh.MeshErrorCode
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelStateHolderTest {
    private val ready = EnsureEvent.Ready("tiny@v1", "m1", bytesFetched = 300, offline = false, engine = "native", device = "cpu", loadMs = 12)

    /** An ensure that emits [events], then fails or hangs; it records what it was asked. */
    private class Script(val events: List<EnsureEvent>, val failWith: Throwable? = null, val hang: Boolean = false) {
        val asked = mutableListOf<Pair<String, EnsureOptions>>()
        fun ensure(model: String, options: EnsureOptions): Flow<EnsureEvent> = flow {
            asked += model to options
            events.forEach { emit(it) }
            failWith?.let { throw it }
            if (hang) awaitCancellation()
        }
    }

    @Test
    fun downloadThenLoadThenReady() = runTest {
        val states = mutableListOf<ModelState>()
        lateinit var holder: ModelStateHolder
        val events = listOf(
            EnsureEvent.Progress("resolve", 0, 0),
            EnsureEvent.Progress("fetch", 100, 300),
            EnsureEvent.Progress("fetch", 300, 300),
            EnsureEvent.Progress("verify", 1, 2),
            EnsureEvent.Progress("load", 0, 0),
            ready,
        )
        holder = ModelStateHolder(this) { model, options ->
            flow {
                for (e in events) {
                    emit(e)
                    states += holder.state
                }
            }
        }
        assertEquals(ModelState.Idle, holder.state)
        holder.load("tiny", EnsureOptions(threads = 2))
        assertEquals(ModelState.Loading("resolve"), holder.state, "loading at once, before the first event")
        assertEquals("tiny", holder.requested)
        advanceUntilIdle()
        assertEquals(ModelState.Loading("resolve", 0, 0), states[0])
        val half = assertIs<ModelState.Downloading>(states[1])
        assertEquals(1f / 3f, half.fraction!!, 1e-6f)
        assertEquals(1f, (states[2] as ModelState.Downloading).fraction)
        assertEquals(ModelState.Loading("verify", 1, 2), states[3])
        assertNull((states[4] as ModelState.Loading).fraction, "an unknown total has no fraction")
        val done = assertIs<ModelState.Ready>(holder.state)
        assertEquals("tiny", done.reference, "chat calls use what was loaded")
        assertEquals("tiny@v1", done.model)
        assertEquals("cpu", done.ready.device)
    }

    @Test
    fun aFailureIsShownWithItsCodeAndLoadRetries() = runTest {
        var fail = true
        val holder = ModelStateHolder(this) { _, _ ->
            flow {
                emit(EnsureEvent.Progress("fetch", 10, 100))
                if (fail) throw CavsMeshException(MeshErrorCode.UNAVAILABLE, "no network")
                emit(ready)
            }
        }
        holder.load("tiny")
        advanceUntilIdle()
        val failed = assertIs<ModelState.Failed>(holder.state)
        assertEquals(MeshErrorCode.UNAVAILABLE, failed.code)
        fail = false
        holder.load("tiny")
        advanceUntilIdle()
        assertIs<ModelState.Ready>(holder.state)
    }

    @Test
    fun cancelStopsTheWorkAndGoesBackToIdle() = runTest {
        val script = Script(listOf(EnsureEvent.Progress("fetch", 5, 100)), hang = true)
        val holder = ModelStateHolder(this, script::ensure)
        holder.load("big")
        advanceUntilIdle()
        assertIs<ModelState.Downloading>(holder.state)
        holder.cancel()
        advanceUntilIdle()
        assertEquals(ModelState.Idle, holder.state)
    }

    @Test
    fun aNewLoadReplacesTheOneInProgress() = runTest {
        val slow = Script(listOf(EnsureEvent.Progress("fetch", 1, 100)), hang = true)
        val fast = Script(listOf(ready))
        var calls = 0
        val holder = ModelStateHolder(this) { m, o -> if (calls++ == 0) slow.ensure(m, o) else fast.ensure(m, o) }
        holder.load("big")
        advanceUntilIdle()
        holder.load("tiny")
        advanceUntilIdle()
        assertIs<ModelState.Ready>(holder.state)
        assertEquals("tiny", holder.requested)
        assertTrue(slow.asked.size == 1 && fast.asked.size == 1)
    }
}
