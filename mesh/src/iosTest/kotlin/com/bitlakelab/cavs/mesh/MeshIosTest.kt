@file:OptIn(ExperimentalForeignApi::class)

package com.bitlakelab.cavs.mesh

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import platform.posix.getenv
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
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

    /** Models are large: nothing left in the simulator's temporary directory. */
    @AfterTest
    fun clean() {
        NSFileManager.defaultManager.removeItemAtPath(setup.dataDir, null)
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
            MeshScenarios.footprint(mesh, model)
            MeshScenarios.streamCancel(mesh, model)
            MeshScenarios.session(mesh, model)
            MeshScenarios.failures(mesh)
        }
    }

    /**
     * An image and a sound on Gemma 4 (CAVS_KMP_TEST_GEMMA4). The simulator reads the Mac's
     * files: CAVS_KMP_TEST_IMAGE and CAVS_KMP_TEST_AUDIO, which mesh/build.gradle.kts points
     * at src/commonTest/resources/media unless set.
     */
    @Test
    fun media() = runBlocking {
        val model = setup.gemma4
        val image = setup.image
        val audio = setup.audio
        if (!setup.ready || model == null || image == null || audio == null) {
            println("skipped: needs CAVS_KMP_TEST_SOURCE, CAVS_KMP_TEST_GEMMA4, _IMAGE and _AUDIO")
            return@runBlocking
        }
        CavsMesh.open(setup.config()).use { mesh ->
            MeshScenarios.media(mesh, model, read(image), read(audio))
        }
    }

    private fun read(path: String): ByteArray {
        val data = assertNotNull(NSData.dataWithContentsOfFile(path), path)
        val out = ByteArray(data.length.toInt())
        if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return out
    }

    @Test
    fun speechAndSegmentation() = runBlocking {
        val speech = SpeechSetup.from(NSTemporaryDirectory() + "cavs-kmp-speech-" + kotlin.random.Random.nextInt(1 shl 30)) {
            getenv(it)?.toKString()
        }
        if (!speech.ready) {
            println("skipped: needs CAVS_KMP_TEST_SOURCE and a CAVS_KMP_TEST_SEGMENT, _EMBED_MEDIA, _TRANSCRIBE or _SPEAK model")
            return@runBlocking
        }
        SpeechScenarios.all(speech)
    }
}
