package com.bitlakelab.cavs.mesh

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.Test

/** The desktop JVM against a CAVS DB repository (see [TestSetup]); skipped without one. */
class MeshJvmTest {
    private val setup = TestSetup.from(Files.createTempDirectory("cavs-kmp-test").toString(), System::getenv)

    /** Models are large: nothing left in the temporary directory. */
    @AfterTest
    fun clean() {
        File(setup.dataDir).deleteRecursively()
    }

    @Test
    fun theRuntimeLoads() {
        assumeTrue("needs the runtime library (scripts/build-natives.sh)", libraryPresent())
        println("runtime ${CavsMesh.runtimeVersion}, SDK $SDK_VERSION")
    }

    @Test
    fun scenarios() = runBlocking {
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_MODEL", setup.ready)
        MeshScenarios.all(setup, ::dirSize)
    }

    @Test
    fun catalogModels() = runBlocking {
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL", setup.catalogReady)
        CavsMesh.open(setup.catalogConfig()).use { mesh ->
            MeshScenarios.sources(mesh, setup.catalogModel!!)
        }
    }

    @Test
    fun penalties() = runBlocking {
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL, or CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_MODEL", setup.catalogReady || setup.ready)
        if (setup.catalogReady) {
            CavsMesh.open(setup.catalogConfig()).use { MeshScenarios.penalties(it, setup.catalogModel!!) }
        } else {
            CavsMesh.open(setup.config()).use { MeshScenarios.penalties(it, setup.model!!) }
        }
    }

    @Test
    fun structured() = runBlocking {
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL (one that calls functions)", setup.catalogReady)
        CavsMesh.open(setup.catalogConfig()).use { MeshScenarios.structured(it, setup.catalogModel!!) }
    }

    @Test
    fun reasoningBudget() = runBlocking {
        val model = setup.thinkingModel
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_THINKING_MODEL (a catalog model that thinks)", !setup.catalog.isNullOrBlank() && model != null)
        CavsMesh.open(setup.catalogConfig()).use { MeshScenarios.reasoningBudget(it, model!!) }
    }

    @Test
    fun media() = runBlocking {
        val model = setup.gemma4
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_GEMMA4", setup.ready && model != null)
        CavsMesh.open(setup.config()).use { mesh ->
            MeshScenarios.media(mesh, model!!, read(setup.image, "red-circle.png"), read(setup.audio, "remind-milk.wav"), ::dirSize, physicalFootprint())
        }
    }

    /** This process's physical footprint, from macOS's `footprint` (null elsewhere). */
    private fun physicalFootprint(): (() -> Long)? {
        val tool = File("/usr/bin/footprint")
        if (!tool.canExecute()) return null
        val pid = ProcessHandle.current().pid().toString()
        val units = mapOf("B" to 1L, "KB" to (1L shl 10), "MB" to (1L shl 20), "GB" to (1L shl 30))
        return {
            val out = ProcessBuilder(tool.path, "-p", pid).redirectErrorStream(true).start()
                .inputStream.bufferedReader().readText()
            val m = Regex("""Footprint: ([0-9.]+) (B|KB|MB|GB)""").find(out)
            m?.let { (it.groupValues[1].toDouble() * units.getValue(it.groupValues[2])).toLong() } ?: 0L
        }
    }

    /** What the mesh's data directory holds. */
    private fun dirSize(): Long = File(setup.dataDir).walk().filter { it.isFile }.sumOf { it.length() }

    /** [path], or the test's own file of that [name]. */
    private fun read(path: String?, name: String): ByteArray =
        path?.let { File(it).readBytes() }
            ?: javaClass.getResourceAsStream("/media/$name")?.use { it.readBytes() }
            ?: File("src/commonTest/resources/media/$name").readBytes()

    @Test
    fun speechAndSegmentation() = runBlocking {
        val dir = Files.createTempDirectory("cavs-kmp-speech").toFile()
        try {
            val speech = SpeechSetup.from(dir.path, System::getenv)
            assumeTrue("needs CAVS_KMP_TEST_SOURCE and a CAVS_KMP_TEST_SEGMENT, _EMBED_MEDIA, _TRANSCRIBE or _SPEAK model", speech.ready)
            SpeechScenarios.all(speech)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun libraryPresent(): Boolean {
        val os = System.getProperty("os.name").lowercase()
        val platform = when {
            os.contains("mac") -> "darwin"
            os.contains("win") -> "windows"
            else -> "linux"
        } + "-" + when (System.getProperty("os.arch")) {
            "aarch64", "arm64" -> "aarch64"
            else -> "x86_64"
        }
        return javaClass.getResource("/natives/$platform/${System.mapLibraryName("mesh_ffi")}") != null ||
            System.getProperty("cavs.mesh.library") != null
    }
}
