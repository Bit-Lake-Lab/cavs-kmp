package com.bitlakelab.cavs.mesh

import com.bitlakelab.cavs.mesh.internal.Codec
import com.bitlakelab.cavs.mesh.internal.Gate
import com.bitlakelab.cavs.mesh.internal.NativeMesh
import com.bitlakelab.cavs.mesh.internal.nativeRuntimeVersion
import com.bitlakelab.cavs.mesh.internal.openNativeMesh
import kotlin.jvm.JvmName
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * CAVS Mesh on the device: models pulled from a CAVS DB repository, verified, and run by the
 * runtime's engines (the native one: CPU, or the GPU through Metal or Vulkan).
 *
 * Blocking native work runs on [Dispatchers.IO]. Cancelling the collector of [ensure] or
 * [chatStream] — or the coroutine of [chat] — stops the native work. One [CavsMesh] is safe
 * to share between coroutines; [close] waits for the calls in flight.
 *
 * Calls fail with [CavsMeshException], whose [CavsMeshException.code] is one of
 * [MeshErrorCode].
 *
 * ```kotlin
 * val mesh = CavsMesh.open(MeshConfig(dataDir = dir, source = "https://host/r/models"))
 * mesh.ensure("gemma-3-270m-it").collect { if (it is EnsureEvent.Progress) show(it) }
 * mesh.chatStream("gemma-3-270m-it", ChatRequest(listOf(ChatMessage.user("Hi"))))
 *     .collect { if (it is ChatEvent.Delta) print(it.text) }
 * ```
 */
class CavsMesh private constructor(private val native: NativeMesh) : AutoCloseable {

    /** Opening the mesh, and the runtime's version. */
    companion object {
        /**
         * Open the mesh: the app's model cache in [MeshConfig.dataDir], models from
         * [MeshConfig.source]. Opening is quick and does not touch the network; keep one
         * [CavsMesh] for the whole app.
         *
         * @throws CavsMeshException when the configuration is invalid or the data directory
         *   cannot be used.
         */
        fun open(config: MeshConfig): CavsMesh = CavsMesh(openNativeMesh(Codec.config(config)))

        /** The runtime library's version. */
        val runtimeVersion: String get() = nativeRuntimeVersion()

        /** The least time between two progress events of [ensure]. */
        private const val PROGRESS_EVERY_MS = 100L
    }

    private val gate = Gate()

    private suspend fun <T> io(block: NativeMesh.() -> T): T =
        withContext(Dispatchers.IO) { gate.enter { native.block() } }

    /**
     * A streaming call through the gate: its failure as cancelled when [scope] was
     * cancelled (the callback said stop because the collector went away).
     */
    private fun <T> cancellable(scope: CoroutineScope, block: () -> T): T =
        try {
            gate.enter(block)
        } catch (e: CavsMeshException) {
            if (e.code == "MESH-E-CANCELLED" && !scope.isActive) {
                throw kotlinx.coroutines.CancellationException("cancelled", e)
            }
            throw e
        }

    /** What the source offers. */
    suspend fun catalog(): List<RemoteModel> = Codec.catalog(io { catalog() })

    /**
     * The backend's model catalog ([MeshConfig.catalog]), verified against the hub key, with
     * what is installed here, the versions and the updates. With no network (or a catalog
     * refused: a bad signature, an older serial) the copy kept on the device, `offline`.
     * Fails ([CavsMeshException]) when no catalog is set, or none was ever fetched.
     */
    suspend fun sourcesCatalog(): SourcesCatalog = Codec.sourcesCatalog(io { sourcesCatalog() })

    /**
     * The licence text of the catalog model [id] as its publisher ships it (Ollama's licence
     * layer, a Hugging Face repository's file), to show before installing; fetched once and
     * kept. `null` when the publisher has none (the catalog's `license` names it).
     */
    suspend fun licenseText(id: String): String? = Codec.licenseText(io { license(id) })

    /**
     * The source's file object [key] (a file published beside the models, such as an app's
     * own catalog, `cavchat/catalog.json`), read from the source now: a server, a static
     * export or a path. Nothing is kept, so with no network it fails
     * ([CavsMeshException]), as it does for a key the source does not have.
     */
    suspend fun readFile(key: String): ByteArray = Codec.fileBytes(io { readFile(key) })

    /** [readFile] as UTF-8 text. */
    suspend fun readTextFile(key: String): String = readFile(key).decodeToString()

    /**
     * Make [model] (`name` for its newest version, or `name@vN` for exactly that one) ready on
     * the device: pulled (only what is missing), verified, materialized and loaded. Emits
     * [EnsureEvent.Progress] along the way and [EnsureEvent.Ready] last. With no network, the
     * last version verified here is served (`offline`). The other calls ([chat], [embed]…)
     * find the model by this same reference, not by the `name@vN` that [EnsureEvent.Ready]
     * reports.
     *
     * With a [MeshConfig.catalog], a catalog model's id installs it from its publisher when it
     * is not on the device, and loads it under the id. One already installed is loaded at the
     * version installed, with nothing downloaded, even when the catalog has a newer version
     * ([CatalogModel.updateAvailable]): [update] installs that. A model installed from a hub
     * as `id@v1` counts as version 1 of the catalog model `id`. One converted by an older
     * importer than its entry accepts ([CatalogModel.reconvert]) is converted again first,
     * at its version, with the events of an install; [CatalogModel.reconvertBytes] says
     * beforehand what that downloads. Failures carry the
     * contract's codes ([CavsMeshException.code]): `MESH-E-NO-SPACE`, `MESH-E-DIGEST`,
     * `MESH-E-SOURCE-GONE`, `MESH-E-SOURCE-UNREACHABLE`, `MESH-E-UNSUPPORTED`,
     * `MESH-E-ENGINE-TOO-OLD`, `MESH-E-CONVERT-MISMATCH`, `MESH-E-FORMAT-NEWER`…
     */
    fun ensure(model: String, options: EnsureOptions = EnsureOptions()): Flow<EnsureEvent> = channelFlow {
        val scope: CoroutineScope = this
        val opts = Codec.ensureOptions(options)
        val clock = TimeSource.Monotonic
        var last = clock.markNow()
        var lastPhase = ""
        val ready = cancellable(scope) {
            native.ensureProgress(model, opts) { json ->
                val e = Codec.event(json)
                if (e != null) {
                    val finished = e.total > 0 && e.done >= e.total
                    if (e.phase != lastPhase || finished || last.elapsedNow().inWholeMilliseconds >= PROGRESS_EVERY_MS) {
                        lastPhase = e.phase
                        last = clock.markNow()
                        trySend(e)
                    }
                }
                scope.isActive && !gate.closing
            }
        }
        send(Codec.ready(ready))
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)

    /**
     * [ensure] with [EnsureOptions.update]: a catalog model brought to the catalog's version,
     * installed from its publisher when another version is here (by range from what the
     * device already has, when the catalog offers an index), the version before removed, then
     * loaded under its id. Nothing is downloaded when the version installed is the catalog's.
     * For a CAVS DB reference, the same as [ensure].
     */
    fun update(model: String, options: EnsureOptions = EnsureOptions()): Flow<EnsureEvent> =
        ensure(model, options.copy(update = true))

    /** The models on the device. */
    suspend fun installed(): List<InstalledModel> = Codec.installed(io { installed() })

    /** Unload [model] and delete its local copy (what no other installed model shares); the bytes freed. */
    suspend fun remove(model: String): Long = Codec.bytesFreed(io { remove(model) })

    /** Free the memory [model] holds; its files stay. */
    suspend fun unload(model: String) {
        io { unload(model) }
    }

    /** A whole answer. Cancelling the calling coroutine stops the model. */
    suspend fun chat(model: String, request: ChatRequest): ChatResponse {
        val body = Codec.chatRequest(model, request)
        return withContext(Dispatchers.IO) {
            val scope = this
            val raw = gate.enter { native.chatStream(model, body) { scope.isActive && !gate.closing } }
            ensureActive()
            Codec.chatResponse(raw)
        }
    }

    /** The answer as it is produced: [ChatEvent.Delta]s, then [ChatEvent.Done] with the whole response. */
    fun chatStream(model: String, request: ChatRequest): Flow<ChatEvent> = channelFlow {
        val scope: CoroutineScope = this
        val body = Codec.chatRequest(model, request)
        val raw = cancellable(scope) {
            native.chatStream(model, body) { piece ->
                trySend(ChatEvent.Delta(piece))
                scope.isActive && !gate.closing
            }
        }
        send(ChatEvent.Done(Codec.chatResponse(raw)))
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)

    /** One embedding per input, in order. */
    suspend fun embed(model: String, inputs: List<String>): List<FloatArray> =
        Codec.embeddings(io { embed(model, Codec.embedRequest(model, inputs)) })

    /**
     * One embedding per input (text, an image or a sound), in order, for models that embed
     * them (EmbeddingGemma 2); a model that embeds text alone fails with `MESH-E-UNSUPPORTED`.
     */
    suspend fun embedParts(model: String, inputs: List<Part>): List<FloatArray> =
        Codec.embeddings(io { embed(model, Codec.embedPartsRequest(model, inputs)) })

    /**
     * Speech to text (Parakeet TDT v3): a WAV of any rate, mono or stereo. [timestamps]
     * times the sentences and words.
     */
    suspend fun transcribe(
        model: String,
        wav: ByteArray,
        language: String? = null,
        timestamps: Boolean = false,
    ): Transcript = Codec.transcript(io { transcribe(model, Codec.transcribeRequest(wav, language, timestamps)) })

    /** Text to speech: a WAV file's bytes. */
    suspend fun speak(model: String, text: String, voice: String? = null, speed: Float = 1f): Speech =
        Codec.speech(io { speak(model, Codec.speakRequest(text, voice, speed)) })

    /** The object under [points] (normalized taps on it), as a mask the size of the image. */
    suspend fun segment(model: String, image: Part.Image, points: List<Point>): Mask =
        Codec.mask(io { segment(model, Codec.segmentRequest(image, points)) })

    /**
     * The object the [strokes] mark (Gallery's Magic touch: positive and negative brushes,
     * or a lasso), as a mask the size of the image. The runtime keeps the last image's
     * encoding, so strokes on the same image answer faster.
     */
    @JvmName("segmentStrokes")
    suspend fun segment(model: String, image: Part.Image, strokes: List<Stroke>): Mask =
        Codec.mask(io { segment(model, Codec.segmentStrokesRequest(image, strokes)) })

    /**
     * Typed decisions about [state]: a probability for every option of each of the [questions],
     * and no text generated. For decision models, and chat models.
     */
    suspend fun decide(
        model: String,
        state: String,
        questions: Map<String, Question>,
        images: List<Part.Image> = emptyList(),
    ): Decision = Codec.decision(io { decide(model, Codec.decideRequest(state, questions, images)) })

    /** Forget the context the chat [session] cached. */
    suspend fun resetSession(session: String) {
        io { sessionReset(session) }
    }

    /** The CPU, GPUs, memory and engines the runtime sees here. */
    suspend fun deviceInfo(): DeviceInfo = Codec.deviceInfo(io { deviceInfo() })

    /** Release the runtime: after the calls in flight have returned (streams are told to stop). */
    override fun close() = gate.close { native.close() }
}
