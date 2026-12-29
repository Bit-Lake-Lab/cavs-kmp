package com.bitlakelab.cavs.mesh

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertTrue

/**
 * An Android device or emulator against a CAVS DB repository: the same names as the
 * desktop's environment, as instrumentation arguments
 * (`-Pandroid.testInstrumentationRunnerArguments.CAVS_KMP_TEST_SOURCE=http://127.0.0.1:8791`
 * after `adb reverse tcp:8791 tcp:8791`, or `http://10.0.2.2:8791` on an emulator). An
 * argument cannot hold a space: write the requirement as `signed-by+<hex>`.
 */
@RunWith(AndroidJUnit4::class)
class MeshDeviceTest {
    private val args = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theRuntimeLoads() {
        assertTrue(CavsMesh.runtimeVersion.isNotBlank())
    }

    @Test
    fun corePath(): Unit = runBlocking {
        val dir = File(context.cacheDir, "cavs-kmp-test-${System.nanoTime()}")
        // `am instrument` splits arguments at spaces, so a requirement is passed as
        // `signed-by+<hex>`.
        val setup = TestSetup.from(dir.absolutePath) { name ->
            args.getString(name)?.let { if (name == "CAVS_KMP_TEST_REQUIRES") it.replace('+', ' ') else it }
        }
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_MODEL", setup.ready)
        val model = setup.model!!
        CavsMesh.open(setup.config()).use { mesh ->
            MeshScenarios.catalog(mesh, model)
            MeshScenarios.files(mesh, setup.file)
            MeshScenarios.ensureCancel(mesh, model)
            MeshScenarios.core(mesh, model)
            MeshScenarios.footprint(mesh, model) { dirSize(dir) }
            MeshScenarios.streamCancel(mesh, model)
            MeshScenarios.session(mesh, model)
            MeshScenarios.failures(mesh)
            MeshScenarios.remove(mesh, model)
        }
        dir.deleteRecursively()
    }

    /**
     * A catalog model by its id (CAVS_KMP_TEST_CATALOG, a URL the device reaches, and
     * CAVS_KMP_TEST_CATALOG_MODEL): installed from its publisher, answered, removed and
     * installed again.
     */
    @Test
    fun catalogModels(): Unit = runBlocking {
        val dir = File(context.filesDir, "cavs-kmp-catalog-${System.nanoTime()}")
        val setup = TestSetup.from(dir.absolutePath) { name -> args.getString(name) }
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL", setup.catalogReady)
        try {
            CavsMesh.open(setup.catalogConfig()).use { mesh ->
                MeshScenarios.sources(mesh, setup.catalogModel!!)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Decisions, an answer held to a schema and a strict call, on a catalog model that calls functions. */
    @Test
    fun structured(): Unit = runBlocking {
        val dir = File(context.filesDir, "cavs-kmp-structured-${System.nanoTime()}")
        val setup = TestSetup.from(dir.absolutePath) { name -> args.getString(name) }
        assumeTrue("needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL", setup.catalogReady)
        try {
            CavsMesh.open(setup.catalogConfig()).use { MeshScenarios.structured(it, setup.catalogModel!!) }
        } finally {
            dir.deleteRecursively()
        }
    }

    /** An image and a sound on Gemma 4 (CAVS_KMP_TEST_GEMMA4); the files are in the test APK. */
    @Test
    fun media(): Unit = runBlocking {
        val dir = File(context.cacheDir, "cavs-kmp-media-${System.nanoTime()}")
        val setup = TestSetup.from(dir.absolutePath) { name ->
            args.getString(name)?.let { if (name == "CAVS_KMP_TEST_REQUIRES") it.replace('+', ' ') else it }
        }
        val model = setup.gemma4
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_GEMMA4", setup.ready && model != null)
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        fun read(name: String) = assets.open("media/$name").use { it.readBytes() }
        CavsMesh.open(setup.config()).use { mesh ->
            MeshScenarios.media(mesh, model!!, read("red-circle.png"), read("remind-milk.wav"), { dirSize(dir) }) {
                // The process's proportional set size.
                android.os.Debug.getPss() * 1024
            }
        }
        dir.deleteRecursively()
    }

    @Test
    fun speechAndSegmentation(): Unit = runBlocking {
        val dir = File(context.cacheDir, "cavs-kmp-speech-${System.nanoTime()}")
        val speech = SpeechSetup.from(dir.absolutePath) { name ->
            args.getString(name)?.let { if (name == "CAVS_KMP_TEST_REQUIRES") it.replace('+', ' ') else it }
        }
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and a CAVS_KMP_TEST_SEGMENT, _EMBED_MEDIA, _TRANSCRIBE or _SPEAK model", speech.ready)
        try {
            SpeechScenarios.all(speech)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun dirSize(dir: File): Long = dir.walk().filter { it.isFile }.sumOf { it.length() }
}
