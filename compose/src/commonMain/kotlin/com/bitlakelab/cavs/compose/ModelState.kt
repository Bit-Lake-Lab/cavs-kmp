package com.bitlakelab.cavs.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.bitlakelab.cavs.mesh.CavsMesh
import com.bitlakelab.cavs.mesh.CavsMeshException
import com.bitlakelab.cavs.mesh.EnsureEvent
import com.bitlakelab.cavs.mesh.EnsureOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Where a model is on its way to being usable: what a [ModelStateHolder] shows. */
@Immutable
sealed interface ModelState {
    /** Nothing asked for yet, or the last request was cancelled. */
    data object Idle : ModelState

    /**
     * Downloading the parts of the model the device does not have.
     *
     * @property bytesDone Bytes downloaded so far by this request.
     * @property bytesTotal Bytes this request downloads in all; 0 when not known yet.
     */
    data class Downloading(val bytesDone: Long, val bytesTotal: Long) : ModelState {
        /** [bytesDone] over [bytesTotal], 0..1; `null` while the total is unknown. */
        val fraction: Float? get() = if (bytesTotal > 0) (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f) else null
    }

    /**
     * Any other step: finding the version (`resolve`), checking what was downloaded (`verify`),
     * preparing the model's files (`materialize`) or loading it into memory (`load`).
     *
     * @property phase The step, as [EnsureEvent.Progress.phase] names it.
     * @property done Progress in the step, in its own unit.
     * @property total The step's end in the same unit; 0 when unknown.
     */
    data class Loading(val phase: String, val done: Long = 0, val total: Long = 0) : ModelState {
        /** [done] over [total], 0..1; `null` when unknown. */
        val fraction: Float? get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    /**
     * Ready to use: chat with [reference].
     *
     * @property reference The reference the model was loaded with ([ModelStateHolder.load]'s
     *   `model`, `gemma-3-1b-it` or `name@vN`): what to pass to chat and other calls, which find
     *   a loaded model by the reference it was made ready with.
     * @property ready What the runtime reported: the exact version, the device it runs on,
     *   whether it was served offline, how long it took to load.
     */
    data class Ready(val reference: String, val ready: EnsureEvent.Ready) : ModelState {
        /** The exact version made ready, `name@vN`, for display. */
        val model: String get() = ready.model
    }

    /**
     * It could not be made ready.
     *
     * @property error What failed; usually a [CavsMeshException].
     */
    data class Failed(val error: Throwable) : ModelState {
        /** The runtime's error code ([com.bitlakelab.cavs.mesh.MeshErrorCode]), when the runtime failed. */
        val code: String? get() = (error as? CavsMeshException)?.code
    }
}

/**
 * Makes one model ready at a time and exposes its progress as Compose state ([state]).
 *
 * [load] starts (or restarts) the work in [scope]; leaving the composition cancels the scope,
 * and with it the download, which resumes where it stopped on the next [load]. Create one with
 * [rememberModelState], or directly with any `ensure`-shaped function (a test double, an app's
 * own wrapper around [CavsMesh]).
 *
 * @param scope Where the work runs; its cancellation stops the work.
 * @param ensure What makes a model ready: [CavsMesh.ensure].
 */
@Stable
class ModelStateHolder(
    private val scope: CoroutineScope,
    private val ensure: (model: String, options: EnsureOptions) -> Flow<EnsureEvent>,
) {
    /** The model's current state. */
    var state: ModelState by mutableStateOf(ModelState.Idle)
        private set

    /** The reference [load] was last called with (`gemma-3-270m-it`, `name@v2`…), or `null`. */
    var requested: String? by mutableStateOf(null)
        private set

    private var job: Job? = null

    /**
     * Make [model] ready with [options]. Cancels whatever this holder was doing; calling it
     * again for the same model after a failure retries.
     */
    fun load(model: String, options: EnsureOptions = EnsureOptions()) {
        job?.cancel()
        requested = model
        state = ModelState.Loading("resolve")
        job = scope.launch {
            try {
                ensure(model, options).collect { e ->
                    state = when (e) {
                        is EnsureEvent.Progress ->
                            if (e.phase == "fetch") ModelState.Downloading(e.done, e.total) else ModelState.Loading(e.phase, e.done, e.total)
                        is EnsureEvent.Ready -> ModelState.Ready(model, e)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                state = ModelState.Failed(e)
            }
        }
    }

    /** Stop the work in progress and go back to [ModelState.Idle]; what was downloaded stays. */
    fun cancel() {
        job?.cancel()
        job = null
        if (state !is ModelState.Ready) state = ModelState.Idle
    }
}

/**
 * A [ModelStateHolder] over [mesh], for as long as this call stays in the composition.
 * Leaving it cancels the work in progress.
 */
@Composable
fun rememberModelState(mesh: CavsMesh): ModelStateHolder {
    val scope = rememberCoroutineScope()
    return remember(mesh, scope) { ModelStateHolder(scope, mesh::ensure) }
}
