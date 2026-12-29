@file:OptIn(ExperimentalForeignApi::class)

package com.bitlakelab.cavs.mesh

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import platform.darwin.KERN_SUCCESS
import platform.darwin.TASK_VM_INFO
import platform.darwin.mach_msg_type_number_tVar
import platform.darwin.mach_task_self_
import platform.darwin.natural_tVar
import platform.darwin.task_info
import platform.darwin.task_vm_info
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
            MeshScenarios.files(mesh, setup.file)
            MeshScenarios.core(mesh, model)
            MeshScenarios.footprint(mesh, model)
            MeshScenarios.streamCancel(mesh, model)
            MeshScenarios.session(mesh, model)
            MeshScenarios.failures(mesh)
        }
    }

    @Test
    fun catalogModels() = runBlocking {
        if (!setup.catalogReady) {
            println("skipped: needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL")
            return@runBlocking
        }
        CavsMesh.open(setup.catalogConfig()).use { mesh ->
            MeshScenarios.sources(mesh, setup.catalogModel!!)
        }
    }

    @Test
    fun structured() = runBlocking {
        if (!setup.catalogReady) {
            println("skipped: needs CAVS_KMP_TEST_CATALOG and CAVS_KMP_TEST_CATALOG_MODEL")
            return@runBlocking
        }
        CavsMesh.open(setup.catalogConfig()).use { MeshScenarios.structured(it, setup.catalogModel!!) }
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
            MeshScenarios.media(mesh, model, read(image), read(audio), memory = ::physicalFootprint)
        }
    }

    /** This process's physical footprint: what iOS counts against an app's memory. */
    private fun physicalFootprint(): Long = memScoped {
        val info = alloc<task_vm_info>()
        val count = alloc<mach_msg_type_number_tVar>()
        count.value = (sizeOf<task_vm_info>() / sizeOf<natural_tVar>()).toUInt()
        val kr = task_info(mach_task_self_, TASK_VM_INFO.toUInt(), info.ptr.reinterpret(), count.ptr)
        if (kr == KERN_SUCCESS) info.phys_footprint.toLong() else 0L
    }

    private fun read(path: String): ByteArray {
        val data = assertNotNull(NSData.dataWithContentsOfFile(path), path)
        val out = ByteArray(data.length.toInt())
        if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return out
    }

    @Test
    fun speechAndSegmentation() = runBlocking {
        val dir = NSTemporaryDirectory() + "cavs-kmp-speech-" + kotlin.random.Random.nextInt(1 shl 30)
        val speech = SpeechSetup.from(dir) { getenv(it)?.toKString() }
        if (!speech.ready) {
            println("skipped: needs CAVS_KMP_TEST_SOURCE and a CAVS_KMP_TEST_SEGMENT, _EMBED_MEDIA, _TRANSCRIBE or _SPEAK model")
            return@runBlocking
        }
        try {
            SpeechScenarios.all(speech)
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(dir, null)
        }
    }
}
