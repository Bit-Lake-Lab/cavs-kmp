package com.bitlakelab.cavs.mesh

import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList

/**
 * What the integration tests need, from the environment (desktop, iOS simulator) or from
 * instrumentation arguments (Android): a CAVS DB repository and the models in it.
 *
 * - CAVS_KMP_TEST_SOURCE: the repository (`http://127.0.0.1:8791` from `cavsdb serve`, or a path)
 * - CAVS_KMP_TEST_TOKEN, CAVS_KMP_TEST_REQUIRES (one requirement, `signed-by <hex>`)
 * - CAVS_KMP_TEST_MODEL: a small chat model (`smollm2-135m-instruct@v1`)
 * - CAVS_KMP_TEST_GEMMA3: Gemma 3 270M; CAVS_KMP_TEST_FUNCTIONGEMMA: FunctionGemma 270M
 * - CAVS_KMP_TEST_EMBED: a model to embed with (the chat model when unset)
 */
class TestSetup(
    val dataDir: String,
    val source: String?,
    val token: String?,
    val requires: String?,
    val model: String?,
    val gemma3: String?,
    val functionGemma: String?,
    val embed: String?,
) {
    val ready: Boolean get() = !source.isNullOrBlank() && !model.isNullOrBlank()

    fun config(dir: String = dataDir) =
        MeshConfig(dir, source!!, token?.takeIf { it.isNotBlank() }, listOfNotNull(requires?.takeIf { it.isNotBlank() }))

    companion object {
        fun from(dataDir: String, env: (String) -> String?) = TestSetup(
            dataDir = dataDir,
            source = env("CAVS_KMP_TEST_SOURCE"),
            token = env("CAVS_KMP_TEST_TOKEN"),
            requires = env("CAVS_KMP_TEST_REQUIRES"),
            model = env("CAVS_KMP_TEST_MODEL"),
            gemma3 = env("CAVS_KMP_TEST_GEMMA3"),
            functionGemma = env("CAVS_KMP_TEST_FUNCTIONGEMMA"),
            embed = env("CAVS_KMP_TEST_EMBED"),
        )
    }
}

private class Stop : RuntimeException("stop")

/** The SDK against a real runtime and repository; every platform's tests call these. */
object MeshScenarios {
    private val question = ChatRequest(
        messages = listOf(ChatMessage.user("What is the capital of France? Answer in one word.")),
        temperature = 0f,
        maxTokens = 16,
    )

    /** Made ready with progress; the answer, whole and streamed; the device. */
    suspend fun core(mesh: CavsMesh, model: String, options: EnsureOptions = EnsureOptions()) {
        assertTrue(CavsMesh.runtimeVersion.isNotBlank())
        val events = mesh.ensure(model, options).toList()
        val ready = events.last()
        assertTrue(ready is EnsureEvent.Ready, "the last event is Ready: $events")
        assertEquals("native", ready.engine)
        assertTrue(ready.model.startsWith(model.substringBefore('@')), ready.model)
        val phases = events.filterIsInstance<EnsureEvent.Progress>().map { it.phase }.toSet()
        assertTrue("load" in phases || "resolve" in phases, "progress was reported: $phases")
        println("ready: $ready, phases $phases")

        val whole = mesh.chat(model, question)
        println("chat: ${whole.text} | ${whole.timings} on ${whole.device}")
        assertTrue(whole.text.isNotBlank(), whole.rawJson)
        assertTrue(whole.completionTokens > 0)
        assertTrue(whole.timings.decodeTps > 0.0, "timings: ${whole.timings}")
        assertEquals("native", whole.engine)

        val pieces = StringBuilder()
        var done: ChatResponse? = null
        mesh.chatStream(model, question).collect { e ->
            when (e) {
                is ChatEvent.Delta -> pieces.append(e.text)
                is ChatEvent.Done -> done = e.response
            }
        }
        val streamed = assertNotNull(done, "the stream ended with Done")
        assertEquals(streamed.text.trim(), pieces.toString().trim())
        assertEquals(whole.text, streamed.text, "greedy answers repeat")

        val info = mesh.deviceInfo()
        println("device: $info")
        assertTrue("native" in info.engines, info.rawJson)
        assertTrue(info.cpu.cores > 0)
        assertTrue(mesh.installed().any { it.model.startsWith(model.substringBefore('@')) })
    }

    /** What the source offers names the model. */
    suspend fun catalog(mesh: CavsMesh, model: String) {
        val list = mesh.catalog()
        println("catalog: ${list.map { it.reference }}")
        assertTrue(list.any { it.name == model.substringBefore('@') }, "$list")
    }

    /** Leaving an ensure part-way stops it; the next one finishes. */
    suspend fun ensureCancel(mesh: CavsMesh, model: String) {
        assertFailsWith<Stop> {
            mesh.ensure(model).collect { e ->
                if (e is EnsureEvent.Progress && e.phase == "fetch") throw Stop()
                if (e is EnsureEvent.Ready) throw Stop()
            }
        }
        val ready = mesh.ensure(model).filterIsInstance<EnsureEvent.Ready>().first()
        assertTrue(ready.manifestId.isNotBlank())
    }

    /** Leaving a stream after its first piece stops the model; the mesh still answers. */
    suspend fun streamCancel(mesh: CavsMesh, model: String) {
        val long = question.copy(
            messages = listOf(ChatMessage.user("Count from one to one hundred, in words.")),
            maxTokens = 200,
        )
        val first = mesh.chatStream(model, long).filterIsInstance<ChatEvent.Delta>().first()
        assertTrue(first.text.isNotEmpty())
        assertTrue(mesh.chat(model, question).text.isNotBlank())
    }

    /** A session keeps its context: the next turn reads only what is new. */
    suspend fun session(mesh: CavsMesh, model: String) {
        val id = "test-${kotlin.random.Random.nextLong()}"
        val first = ChatMessage.user("My name is Ada. Remember it.")
        val one = mesh.chat(model, ChatRequest(listOf(first), temperature = 0f, maxTokens = 24, session = id))
        val two = mesh.chat(
            model,
            ChatRequest(
                listOf(first, ChatMessage.assistant(one.text), ChatMessage.user("What is my name?")),
                temperature = 0f, maxTokens = 16, session = id,
            ),
        )
        println("session: reused ${two.timings.reusedTokens} of ${two.promptTokens}")
        assertTrue(two.timings.reusedTokens > 0, "the second turn reused the first: ${two.timings}")
        mesh.resetSession(id)
    }

    /** A function call, parsed into tool calls. */
    suspend fun tools(mesh: CavsMesh, model: String) {
        val flashlight = ToolSpec(
            "turn_on_flashlight",
            "Turns the flashlight on.",
            """{"type":"object","properties":{},"required":[]}""",
        )
        val email = ToolSpec(
            "send_email",
            "Sends an email.",
            """{"type":"object","properties":{"to":{"type":"string","description":"The recipient"},"subject":{"type":"string","description":"The subject"}},"required":["to","subject"]}""",
        )
        val r = mesh.chat(
            model,
            ChatRequest(
                messages = listOf(ChatMessage.user("Please turn on the flashlight.")),
                tools = listOf(flashlight, email),
                temperature = 0f,
                maxTokens = 64,
            ),
        )
        println("tools: ${r.toolCalls} finish ${r.finishReason} text ${r.text}")
        assertTrue(r.toolCalls.isNotEmpty(), r.rawJson)
        assertEquals("turn_on_flashlight", r.toolCalls[0].name)
        assertEquals("tool_calls", r.finishReason)
    }

    /** One unit vector per text. */
    suspend fun embed(mesh: CavsMesh, model: String) {
        val v = mesh.embed(model, listOf("the cat sat on the mat", "a dog in the park"))
        assertEquals(2, v.size)
        assertTrue(v[0].isNotEmpty())
        assertEquals(v[0].size, v[1].size)
        val norm = sqrt(v[0].fold(0.0) { a, x -> a + x * x })
        println("embed: ${v[0].size} dims, |v| = $norm")
        assertTrue(norm > 0.0)
    }

    /** Removed: off the device, its bytes freed. */
    suspend fun remove(mesh: CavsMesh, model: String) {
        val name = model.substringBefore('@')
        assertTrue(mesh.installed().any { it.model.startsWith(name) })
        val freed = mesh.remove(model)
        println("remove: $freed bytes")
        assertTrue(freed > 0)
        assertFalse(mesh.installed().any { it.model.startsWith("$name@") })
    }

    /** An unknown model fails with the runtime's code, not a crash. */
    suspend fun failures(mesh: CavsMesh) {
        val e = assertFailsWith<CavsMeshException> {
            mesh.chat("no-such-model@v1", question)
        }
        assertTrue(e.code.startsWith("MESH-E-"), e.code)
    }

    /** Every scenario the setup has models for. */
    suspend fun all(setup: TestSetup) {
        val model = setup.model!!
        CavsMesh.open(setup.config()).use { mesh ->
            catalog(mesh, model)
            ensureCancel(mesh, model)
            core(mesh, model)
            streamCancel(mesh, model)
            session(mesh, model)
            embed(mesh, setup.embed ?: model)
            failures(mesh)
            setup.gemma3?.takeIf { it.isNotBlank() }?.let { core(mesh, it) }
            setup.functionGemma?.takeIf { it.isNotBlank() }?.let {
                mesh.ensure(it).collect()
                tools(mesh, it)
            }
            remove(mesh, model)
        }
    }
}
