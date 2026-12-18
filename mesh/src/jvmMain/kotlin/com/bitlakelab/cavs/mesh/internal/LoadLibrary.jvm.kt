package com.bitlakelab.cavs.mesh.internal

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The library for this machine, unpacked from the jar (`natives/<os>-<arch>/`) into a cache
 * directory named after its content, and loaded from there. `-Dcavs.mesh.library=<path>`
 * loads that file instead; with no library in the jar, `java.library.path` is searched.
 */
internal actual fun loadMeshLibrary() {
    System.getProperty("cavs.mesh.library")?.takeIf { it.isNotBlank() }?.let {
        System.load(File(it).absolutePath)
        return
    }
    val platform = "${os()}-${arch()}"
    val name = System.mapLibraryName("mesh_ffi")
    val resource = "/natives/$platform/$name"
    val bytes = MeshJni::class.java.getResourceAsStream(resource)?.use { it.readBytes() }
    if (bytes == null) {
        System.loadLibrary("mesh_ffi")
        return
    }
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        .take(8).joinToString("") { "%02x".format(it) }
    val base = System.getProperty("cavs.mesh.cache")?.let(::File)
        ?: File(System.getProperty("java.io.tmpdir"), "cavs-kmp-natives")
    val dir = File(base, "$platform-$digest").apply { mkdirs() }
    val lib = File(dir, name)
    if (!lib.isFile || lib.length() != bytes.size.toLong()) {
        val tmp = Files.createTempFile(dir.toPath(), name, ".part")
        Files.write(tmp, bytes)
        Files.move(tmp, lib.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
    System.load(lib.absolutePath)
}

private fun os(): String {
    val n = System.getProperty("os.name").lowercase()
    return when {
        n.contains("mac") || n.contains("darwin") -> "darwin"
        n.contains("win") -> "windows"
        else -> "linux"
    }
}

private fun arch(): String = when (val a = System.getProperty("os.arch").lowercase()) {
    "aarch64", "arm64" -> "aarch64"
    "amd64", "x86_64", "x64" -> "x86_64"
    else -> a
}
