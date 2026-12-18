package com.bitlakelab.cavs.mesh

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test

/** The desktop JVM against a CAVS DB repository (see [TestSetup]); skipped without one. */
class MeshJvmTest {
    private val setup = TestSetup.from(Files.createTempDirectory("cavs-kmp-test").toString(), System::getenv)

    @Test
    fun theRuntimeLoads() {
        assumeTrue("needs the runtime library (scripts/build-natives.sh)", libraryPresent())
        println("runtime ${CavsMesh.runtimeVersion}, SDK $SDK_VERSION")
    }

    @Test
    fun scenarios() = runBlocking {
        assumeTrue("needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_MODEL", setup.ready)
        MeshScenarios.all(setup)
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
