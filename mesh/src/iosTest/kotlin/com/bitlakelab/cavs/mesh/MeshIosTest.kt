@file:OptIn(ExperimentalForeignApi::class)

package com.bitlakelab.cavs.mesh

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSTemporaryDirectory
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The iOS simulator against a CAVS DB repository on the Mac (the simulator shares its
 * network): `SIMCTL_CHILD_CAVS_KMP_TEST_*` in the test task's environment, which
 * mesh/build.gradle.kts passes from CAVS_KMP_TEST_*. Skipped without one.
 */
class MeshIosTest {
    private val setup = TestSetup.from(NSTemporaryDirectory() + "cavs-kmp-test-" + kotlin.random.Random.nextInt(1 shl 30)) {
        getenv(it)?.toKString()
    }

    @Test
    fun theRuntimeLinks() {
        assertTrue(CavsMesh.runtimeVersion.isNotBlank())
    }

    @Test
    fun corePath() = runBlocking {
        if (!setup.ready) {
            println("skipped: needs CAVS_KMP_TEST_SOURCE and CAVS_KMP_TEST_MODEL")
            return@runBlocking
        }
        val model = setup.model!!
        CavsMesh.open(setup.config()).use { mesh ->
            MeshScenarios.catalog(mesh, model)
            MeshScenarios.core(mesh, model)
            MeshScenarios.streamCancel(mesh, model)
            MeshScenarios.session(mesh, model)
            MeshScenarios.failures(mesh)
        }
    }
}
