package com.bitlakelab.cavs.mesh.internal

/**
 * The runtime's JNI entry points (`libmesh_ffi`, crates/mesh-ffi/src/jni_api.rs in
 * cavs-mesh): `Java_com_bitlakelab_cavs_mesh_internal_MeshJni_<name>`. Every call returns
 * the runtime's JSON answer; a failure is thrown as [NativeError] with the JSON error.
 * Keep the names and signatures in step with the Rust side (and consumer-rules.pro).
 */
internal object MeshJni {
    init {
        loadMeshLibrary()
    }

    @JvmStatic external fun nativeVersion(): String
    @JvmStatic external fun nativeOpen(config: String): Long
    @JvmStatic external fun nativeClose(handle: Long)
    @JvmStatic external fun nativeEnsureProgress(handle: Long, model: String, options: String, listener: NativeCallback?): String
    @JvmStatic external fun nativeCatalog(handle: Long): String
    @JvmStatic external fun nativeSourcesCatalog(handle: Long): String
    @JvmStatic external fun nativeLicense(handle: Long, id: String): String
    @JvmStatic external fun nativeReadFile(handle: Long, key: String): String
    @JvmStatic external fun nativeInstalled(handle: Long): String
    @JvmStatic external fun nativeRemove(handle: Long, model: String): String
    @JvmStatic external fun nativeUnload(handle: Long, model: String): String
    @JvmStatic external fun nativeChat(handle: Long, model: String, request: String): String
    @JvmStatic external fun nativeChatStream(handle: Long, model: String, request: String, listener: NativeCallback): String
    @JvmStatic external fun nativeEmbed(handle: Long, model: String, request: String): String
    @JvmStatic external fun nativeSessionReset(handle: Long, session: String): String
    @JvmStatic external fun nativeDeviceInfo(handle: Long): String
    @JvmStatic external fun nativeTranscribe(handle: Long, model: String, request: String): String
    @JvmStatic external fun nativeSpeak(handle: Long, model: String, request: String): String
    @JvmStatic external fun nativeSegment(handle: Long, model: String, request: String): String
    @JvmStatic external fun nativeDecide(handle: Long, model: String, request: String): String
}

/** What the runtime calls back with: event JSON or a piece of text. `false` cancels. */
fun interface NativeCallback {
    fun call(text: String): Boolean
}

/** A failure the runtime threw through JNI; [json] is `{"error": {"message", "code"}}`. */
class NativeError(val json: String) : RuntimeException(json)

/** Load `libmesh_ffi` (Android: from the APK; desktop: unpacked from the jar). */
internal expect fun loadMeshLibrary()
