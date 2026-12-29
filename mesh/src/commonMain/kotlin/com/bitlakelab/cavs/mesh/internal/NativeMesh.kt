package com.bitlakelab.cavs.mesh.internal

/**
 * The runtime's C ABI as the common code sees it: JSON text in and out, one call per C
 * function. A failure is thrown as [com.bitlakelab.cavs.mesh.CavsMeshException]. Calls
 * block; the caller runs them off the main thread.
 *
 * Callbacks run on the calling thread, before the call returns; `false` from one cancels.
 */
internal interface NativeMesh {
    fun close()
    fun ensureProgress(model: String, options: String, onEvent: ((String) -> Boolean)?): String
    fun catalog(): String
    fun sourcesCatalog(): String
    fun license(id: String): String
    fun readFile(key: String): String
    fun installed(): String
    fun remove(model: String): String
    fun unload(model: String): String
    fun chat(model: String, request: String): String
    fun chatStream(model: String, request: String, onText: (String) -> Boolean): String
    fun embed(model: String, request: String): String
    fun sessionReset(session: String): String
    fun deviceInfo(): String
    fun transcribe(model: String, request: String): String
    fun speak(model: String, request: String): String
    fun segment(model: String, request: String): String
    fun decide(model: String, request: String): String
}

/** Open the runtime with its JSON configuration. */
internal expect fun openNativeMesh(config: String): NativeMesh

/** The runtime library's version. */
internal expect fun nativeRuntimeVersion(): String

/** Let other threads run for a moment (while [Gate.close] waits). */
internal expect fun pauseBriefly()
