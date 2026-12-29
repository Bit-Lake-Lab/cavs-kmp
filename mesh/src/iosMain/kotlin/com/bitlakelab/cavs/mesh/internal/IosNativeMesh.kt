@file:OptIn(ExperimentalForeignApi::class)

package com.bitlakelab.cavs.mesh.internal

import com.bitlakelab.cavs.mesh.CavsMeshException
import cnames.structs.CavsMesh
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_catalog
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_chat
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_chat_stream
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_decide
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_close
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_device_info
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_embed
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_ensure_progress
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_free_string
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_installed
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_license
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_open
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_read_file
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_remove
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_segment
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_session_reset
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_sources_catalog
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_speak
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_transcribe
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_unload
import com.bitlakelab.cavs.mesh.cinterop.cavs_mesh_version
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.MemScope
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.posix.usleep

/** A callback's Kotlin side, reached from C through `user`. */
private typealias Listener = (String) -> Boolean

private val trampoline = staticCFunction { text: CPointer<ByteVar>?, user: COpaquePointer? ->
    val f = user?.asStableRef<Listener>()?.get() ?: return@staticCFunction 1
    val go = try {
        f(text?.toKString() ?: "")
    } catch (e: Throwable) {
        // An exception cannot cross into Rust: it stops the work instead.
        false
    }
    if (go) 1 else 0
}

/** The string a call returned, freed; or its error as [CavsMeshException]. */
private fun MemScope.call(f: (CPointerVar<ByteVar>) -> CPointer<ByteVar>?): String {
    val err = alloc<CPointerVar<ByteVar>>()
    val out = f(err)
    if (out == null) {
        val e = err.value
        if (e == null) throw CavsMeshException("MESH-E-INTERNAL", "the runtime failed and said nothing")
        val json = e.toKString()
        cavs_mesh_free_string(e)
        throw Codec.error(json)
    }
    val s = out.toKString()
    cavs_mesh_free_string(out)
    return s
}

private inline fun <T> withListener(noinline f: Listener?, block: (COpaquePointer?) -> T): T {
    val ref = f?.let { StableRef.create(it) }
    try {
        return block(ref?.asCPointer())
    } finally {
        ref?.dispose()
    }
}

internal class IosNativeMesh(private var handle: CPointer<CavsMesh>?) : NativeMesh {
    private fun h(): CPointer<CavsMesh> =
        handle ?: throw CavsMeshException("MESH-E-INVALID", "the mesh is closed")

    override fun close() {
        val p = handle
        handle = null
        if (p != null) cavs_mesh_close(p)
    }

    override fun ensureProgress(model: String, options: String, onEvent: ((String) -> Boolean)?): String =
        withListener(onEvent) { user ->
            memScoped {
                call { cavs_mesh_ensure_progress(h(), model, options, if (user != null) trampoline else null, user, it.ptr) }
            }
        }

    override fun catalog(): String = memScoped { call { cavs_mesh_catalog(h(), it.ptr) } }
    override fun sourcesCatalog(): String = memScoped { call { cavs_mesh_sources_catalog(h(), it.ptr) } }
    override fun license(id: String): String = memScoped { call { cavs_mesh_license(h(), id, it.ptr) } }
    override fun readFile(key: String): String = memScoped { call { cavs_mesh_read_file(h(), key, it.ptr) } }
    override fun installed(): String = memScoped { call { cavs_mesh_installed(h(), it.ptr) } }
    override fun remove(model: String): String = memScoped { call { cavs_mesh_remove(h(), model, it.ptr) } }
    override fun unload(model: String): String = memScoped { call { cavs_mesh_unload(h(), model, it.ptr) } }
    override fun chat(model: String, request: String): String = memScoped { call { cavs_mesh_chat(h(), model, request, it.ptr) } }

    override fun chatStream(model: String, request: String, onText: (String) -> Boolean): String =
        withListener(onText) { user ->
            memScoped { call { cavs_mesh_chat_stream(h(), model, request, trampoline, user, it.ptr) } }
        }

    override fun embed(model: String, request: String): String = memScoped { call { cavs_mesh_embed(h(), model, request, it.ptr) } }
    override fun sessionReset(session: String): String = memScoped { call { cavs_mesh_session_reset(h(), session, it.ptr) } }
    override fun deviceInfo(): String = memScoped { call { cavs_mesh_device_info(h(), it.ptr) } }
    override fun transcribe(model: String, request: String): String = memScoped { call { cavs_mesh_transcribe(h(), model, request, it.ptr) } }
    override fun speak(model: String, request: String): String = memScoped { call { cavs_mesh_speak(h(), model, request, it.ptr) } }
    override fun segment(model: String, request: String): String = memScoped { call { cavs_mesh_segment(h(), model, request, it.ptr) } }
    override fun decide(model: String, request: String): String = memScoped { call { cavs_mesh_decide(h(), model, request, it.ptr) } }
}

internal actual fun openNativeMesh(config: String): NativeMesh =
    IosNativeMesh(memScoped {
        val err = alloc<CPointerVar<ByteVar>>()
        cavs_mesh_open(config, err.ptr) ?: run {
            val e = err.value
            val json = e?.toKString() ?: ""
            if (e != null) cavs_mesh_free_string(e)
            throw Codec.error(json)
        }
    })

internal actual fun nativeRuntimeVersion(): String = cavs_mesh_version()?.toKString() ?: ""

internal actual fun pauseBriefly() {
    usleep(1000u)
}
