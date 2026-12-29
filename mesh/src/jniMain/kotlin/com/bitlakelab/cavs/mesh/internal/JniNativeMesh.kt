package com.bitlakelab.cavs.mesh.internal

import com.bitlakelab.cavs.mesh.CavsMeshException

/** The runtime's errors as [CavsMeshException]; a missing entry point as unsupported. */
private inline fun <T> jni(what: String, block: () -> T): T =
    try {
        block()
    } catch (e: NativeError) {
        throw Codec.error(e.json)
    } catch (e: UnsatisfiedLinkError) {
        throw CavsMeshException(
            "MESH-E-UNSUPPORTED",
            "this build of the runtime has no $what (${e.message})",
        )
    }

internal class JniNativeMesh(private var handle: Long) : NativeMesh {
    override fun close() {
        val h = handle
        handle = 0
        if (h != 0L) MeshJni.nativeClose(h)
    }

    override fun ensureProgress(model: String, options: String, onEvent: ((String) -> Boolean)?): String =
        jni("ensure_progress") {
            MeshJni.nativeEnsureProgress(handle, model, options, onEvent?.let { f -> NativeCallback { f(it) } })
        }

    override fun catalog(): String = jni("catalog") { MeshJni.nativeCatalog(handle) }
    override fun sourcesCatalog(): String = jni("sources_catalog") { MeshJni.nativeSourcesCatalog(handle) }
    override fun license(id: String): String = jni("license") { MeshJni.nativeLicense(handle, id) }
    override fun readFile(key: String): String = jni("read_file") { MeshJni.nativeReadFile(handle, key) }
    override fun installed(): String = jni("installed") { MeshJni.nativeInstalled(handle) }
    override fun remove(model: String): String = jni("remove") { MeshJni.nativeRemove(handle, model) }
    override fun unload(model: String): String = jni("unload") { MeshJni.nativeUnload(handle, model) }
    override fun chat(model: String, request: String): String = jni("chat") { MeshJni.nativeChat(handle, model, request) }

    override fun chatStream(model: String, request: String, onText: (String) -> Boolean): String =
        jni("chat_stream") { MeshJni.nativeChatStream(handle, model, request, NativeCallback { onText(it) }) }

    override fun embed(model: String, request: String): String = jni("embed") { MeshJni.nativeEmbed(handle, model, request) }
    override fun sessionReset(session: String): String = jni("session_reset") { MeshJni.nativeSessionReset(handle, session) }
    override fun deviceInfo(): String = jni("device_info") { MeshJni.nativeDeviceInfo(handle) }
    override fun transcribe(model: String, request: String): String = jni("transcribe") { MeshJni.nativeTranscribe(handle, model, request) }
    override fun speak(model: String, request: String): String = jni("speak") { MeshJni.nativeSpeak(handle, model, request) }
    override fun segment(model: String, request: String): String = jni("segment") { MeshJni.nativeSegment(handle, model, request) }
    override fun decide(model: String, request: String): String = jni("decide") { MeshJni.nativeDecide(handle, model, request) }
}

internal actual fun openNativeMesh(config: String): NativeMesh =
    JniNativeMesh(jni("open") { MeshJni.nativeOpen(config) })

internal actual fun nativeRuntimeVersion(): String = jni("version") { MeshJni.nativeVersion() }

internal actual fun pauseBriefly() = Thread.sleep(1)
