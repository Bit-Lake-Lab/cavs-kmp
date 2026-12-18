package com.bitlakelab.cavs.mesh.internal

import com.bitlakelab.cavs.mesh.CavsMeshException
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.concurrent.atomics.incrementAndFetch

/**
 * Calls into a native handle, and its release: [close] waits for the calls in flight and
 * refuses the ones after it, so the handle is never used once freed. [closing] is what a
 * streaming call's callback reads to stop early.
 */
@OptIn(ExperimentalAtomicApi::class)
internal class Gate {
    private val active = AtomicInt(0)
    private val closed = AtomicInt(0)

    val closing: Boolean get() = closed.load() != 0

    fun <T> enter(block: () -> T): T {
        active.incrementAndFetch()
        try {
            if (closed.load() != 0) throw CavsMeshException("MESH-E-INVALID", "the mesh is closed")
            return block()
        } finally {
            active.decrementAndFetch()
        }
    }

    /** Release once: after the calls in flight have returned. */
    fun close(release: () -> Unit) {
        if (!closed.compareAndSet(0, 1)) return
        while (active.load() != 0) pauseBriefly()
        release()
    }
}
