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
            MeshScenarios.ensureCancel(mesh, model)
            MeshScenarios.core(mesh, model)
            MeshScenarios.streamCancel(mesh, model)
            MeshScenarios.session(mesh, model)
            MeshScenarios.failures(mesh)
            MeshScenarios.remove(mesh, model)
        }
        dir.deleteRecursively()
    }
}
