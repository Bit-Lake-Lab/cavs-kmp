package com.bitlakelab.cavs.mesh

import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.collect

/**
 * The models for speech, segmentation and media embeddings, beside [TestSetup]'s repository
 * (CAVS_KMP_TEST_SOURCE, _TOKEN, _REQUIRES), from the same environment or instrumentation
 * arguments; a scenario whose model is unset is skipped:
 *
 * - CAVS_KMP_TEST_SEGMENT: an interactive segmenter (`magic-touch@v1`)
 * - CAVS_KMP_TEST_EMBED_MEDIA: a model that embeds images and sounds (`embeddinggemma-2@v1`)
 * - CAVS_KMP_TEST_TRANSCRIBE: speech to text (`parakeet-tdt-0.6b-v3@v1`)
 * - CAVS_KMP_TEST_SPEAK: text to speech (`kokoro-82m@v1`)
 * - CAVS_KMP_TEST_EMBED: a model that embeds text alone (`embeddinggemma-300m@v1`)
 */
class SpeechSetup(
    val repository: TestSetup,
    val segment: String?,
    val embedMedia: String?,
    val transcribe: String?,
    val speak: String?,
) {
    val ready: Boolean
        get() = !repository.source.isNullOrBlank() &&
            listOf(segment, embedMedia, transcribe, speak, textEmbedder).any { it != null }

    /** CAVS_KMP_TEST_EMBED: here, a model that embeds text alone (`embeddinggemma-300m@v1`). */
    val textEmbedder: String? get() = repository.embed?.takeIf { it.isNotBlank() }

    companion object {
        fun from(dataDir: String, env: (String) -> String?): SpeechSetup {
            fun model(name: String) = env(name)?.takeIf { it.isNotBlank() }
            return SpeechSetup(
                TestSetup.from(dataDir, env),
                model("CAVS_KMP_TEST_SEGMENT"),
                model("CAVS_KMP_TEST_EMBED_MEDIA"),
                model("CAVS_KMP_TEST_TRANSCRIBE"),
                model("CAVS_KMP_TEST_SPEAK"),
            )
        }
    }
}

/** Speech, segmentation and media embeddings against a real runtime and repository. */
object SpeechScenarios {
    private val shapes = Part.Image(TestMedia.shapes, "image/png")

    private fun Mask.at(x: Int, y: Int) = alpha[y * width + x].toInt() and 0xff

    /** A tap on the disc masks it and not the rectangle; a lasso around the rectangle masks it. */
    suspend fun segment(mesh: CavsMesh, model: String) {
        mesh.ensure(model).collect()
        val tap = mesh.segment(model, shapes, listOf(Point(34f / 96, 32f / 64)))
        println("segment: ${tap.width}x${tap.height}, coverage ${tap.coverage}")
        assertEquals(96, tap.width)
        assertEquals(64, tap.height)
        assertEquals(96 * 64, tap.alpha.size)
        assertTrue(tap.at(34, 32) > 127, "the disc's centre is in")
        assertTrue(tap.at(74, 32) < 128, "the rectangle is out")
        assertTrue(tap.at(2, 2) < 128, "the background is out")
        assertTrue(tap.coverage in 0.08f..0.3f, "about the disc's share (0.17): ${tap.coverage}")

        fun p(x: Int, y: Int) = Point(x / 96f, y / 64f)
        val lasso = mesh.segment(
            model,
            shapes,
            listOf(Stroke(listOf(p(56, 8), p(92, 8), p(92, 56), p(56, 56), p(56, 8)), Brush.Lasso)),
        )
        println("segment (lasso): coverage ${lasso.coverage}")
        assertTrue(lasso.at(74, 32) > 127, "the rectangle's centre is in")
        assertTrue(lasso.at(34, 32) < 128, "the disc is out")
    }

    private fun cosine(a: FloatArray, b: FloatArray): Double {
        var (ab, aa, bb) = Triple(0.0, 0.0, 0.0)
        for (i in a.indices) {
            ab += a[i] * b[i]
            aa += a[i] * a[i]
            bb += b[i] * b[i]
        }
        return ab / sqrt(aa * bb)
    }

    /** An image, a sound and texts in one space: unit vectors, the image nearer its caption. */
    suspend fun embedMedia(mesh: CavsMesh, model: String) {
        mesh.ensure(model).collect()
        val v = mesh.embedParts(
            model,
            listOf(
                shapes,
                Part.Text("a red circle beside a blue rectangle"),
                Part.Text("a quarterly earnings report of a bank"),
                Part.Audio(TestMedia.speech),
                Part.Text("The quick brown fox jumps over the lazy dog."),
            ),
        )
        assertEquals(5, v.size)
        v.forEach { e ->
            assertEquals(v[0].size, e.size)
            assertEquals(1.0, sqrt(e.fold(0.0) { a, x -> a + x * x }), 1e-3)
        }
        val (caption, other) = cosine(v[0], v[1]) to cosine(v[0], v[2])
        val (said, unsaid) = cosine(v[3], v[4]) to cosine(v[3], v[2])
        println("embed media: ${v[0].size} dims; image~caption $caption, image~other $other; speech~text $said, speech~other $unsaid")
        assertTrue(caption > other, "the image is nearer its caption")
        assertTrue(said > unsaid, "the speech is nearer what it says")
    }

    /** The words said, timed when asked. */
    suspend fun transcribe(mesh: CavsMesh, model: String) {
        mesh.ensure(model).collect()
        val t = mesh.transcribe(model, TestMedia.speech, timestamps = true)
        println("transcribe: ${t.text} | ${t.segments.size} segments, ${t.words.size} words")
        val text = t.text.lowercase()
        assertTrue("fox" in text && "lazy dog" in text, t.text)
        assertTrue(t.segments.isNotEmpty())
        assertTrue(t.words.size >= 8, "${t.words}")
        assertTrue(t.words.zipWithNext().all { (a, b) -> a.startMs <= b.startMs })
        assertTrue(t.segments.last().endMs in 1500..3000, "${t.segments}")
        val untimed = mesh.transcribe(model, TestMedia.speech)
        assertEquals(t.text, untimed.text)
    }

    /** A WAV that says the text: read back by [transcriber] when there is one. */
    suspend fun speak(mesh: CavsMesh, model: String, transcriber: String?) {
        mesh.ensure(model).collect()
        val s = mesh.speak(model, "Hello world. This is a test of speech.")
        println("speak: ${s.wav.size} bytes at ${s.sampleRate} Hz, ${s.voices.size} voices")
        assertTrue(s.wav.size > 44 && s.wav.decodeToString(0, 4) == "RIFF", "a WAV")
        assertTrue(s.sampleRate > 0)
        transcriber?.let {
            mesh.ensure(it).collect()
            val heard = mesh.transcribe(it, s.wav).text.lowercase()
            println("speak -> transcribe: $heard")
            assertTrue("hello" in heard && "test" in heard, heard)
        }
    }

    /** A text embedder embeds a query nearer its answer, and refuses an image with its code. */
    suspend fun embedText(mesh: CavsMesh, model: String) {
        mesh.ensure(model).collect()
        val v = mesh.embed(
            model,
            listOf(
                "task: search result | query: what makes the northern lights?",
                "title: none | text: Auroras glow when particles from the sun strike the upper atmosphere.",
                "title: none | text: Sourdough bread rises slowly overnight in a cool kitchen.",
            ),
        )
        val (answer, other) = cosine(v[0], v[1]) to cosine(v[0], v[2])
        println("embed text: ${v[0].size} dims; query~answer $answer, query~other $other")
        assertTrue(answer > other, "the query is nearer its answer")
        val e = assertFailsWith<CavsMeshException> { mesh.embedParts(model, listOf(shapes)) }
        assertEquals("MESH-E-UNSUPPORTED", e.code)
    }

    /** A segmenter asked to transcribe fails with the runtime's code, not a crash. */
    private suspend fun refusal(mesh: CavsMesh, segmenter: String) {
        val e = assertFailsWith<CavsMeshException> { mesh.transcribe(segmenter, TestMedia.speech) }
        assertEquals("MESH-E-UNSUPPORTED", e.code)
    }

    /**
     * Every scenario the setup has a model for, each model unloaded after it (a phone holds
     * one or two of them at a time).
     */
    suspend fun all(setup: SpeechSetup) {
        CavsMesh.open(setup.repository.config()).use { mesh ->
            suspend fun run(model: String?, scenario: suspend (String) -> Unit) {
                model ?: return
                scenario(model)
                mesh.unload(model)
            }
            run(setup.segment) {
                segment(mesh, it)
                refusal(mesh, it)
            }
            run(setup.embedMedia) { embedMedia(mesh, it) }
            run(setup.textEmbedder) { embedText(mesh, it) }
            run(setup.speak) { speak(mesh, it, setup.transcribe) }
            run(setup.transcribe) { transcribe(mesh, it) }
        }
    }
}
