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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What the integration tests need, from the environment (desktop, iOS simulator) or from
 * instrumentation arguments (Android): a CAVS DB repository and the models in it.
 *
 * - CAVS_KMP_TEST_SOURCE: the repository (`http://127.0.0.1:8791` from `cavsdb serve`, or a path)
 * - CAVS_KMP_TEST_TOKEN, CAVS_KMP_TEST_REQUIRES (one requirement, `signed-by <hex>`)
 * - CAVS_KMP_TEST_MODEL: a small chat model (`smollm2-135m-instruct@v1`)
 * - CAVS_KMP_TEST_GEMMA3: Gemma 3 270M; CAVS_KMP_TEST_FUNCTIONGEMMA: FunctionGemma 270M
 * - CAVS_KMP_TEST_EMBED: a model to embed with (the chat model when unset)
 * - CAVS_KMP_TEST_GEMMA4: Gemma 4 E2B imported with its vision and audio towers, for
 *   [MeshScenarios.media]; CAVS_KMP_TEST_IMAGE and CAVS_KMP_TEST_AUDIO: the PNG and the WAV
 *   it is asked about (src/commonTest/resources/media by default)
 * - CAVS_KMP_TEST_FILE: a file object of the repository to read (`cavchat/catalog.json`)
 * - CAVS_KMP_TEST_CATALOG: a catalog v5 signed with the hub key (a URL or a path), and
 *   CAVS_KMP_TEST_CATALOG_MODEL: a small model of it, for [MeshScenarios.sources]: installed
 *   from its publisher, answered, removed and installed again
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
    val gemma4: String? = null,
    val image: String? = null,
    val audio: String? = null,
    val file: String? = null,
    val catalog: String? = null,
    val catalogModel: String? = null,
    val thinkingModel: String? = null,
) {
    val ready: Boolean get() = !source.isNullOrBlank() && !model.isNullOrBlank()

    /** A signed catalog and one of its models: [MeshScenarios.sources] runs. */
    val catalogReady: Boolean get() = !catalog.isNullOrBlank() && !catalogModel.isNullOrBlank()

    /** The runtime with the catalog; models not in it come from the source, if one is set. */
    fun catalogConfig(dir: String = dataDir) =
        MeshConfig(dir, source?.takeIf { it.isNotBlank() } ?: "https://cavchat-models.bitlakelab.com", catalog = catalog)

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
            gemma4 = env("CAVS_KMP_TEST_GEMMA4")?.takeIf { it.isNotBlank() },
            image = env("CAVS_KMP_TEST_IMAGE")?.takeIf { it.isNotBlank() },
            audio = env("CAVS_KMP_TEST_AUDIO")?.takeIf { it.isNotBlank() },
            file = env("CAVS_KMP_TEST_FILE")?.takeIf { it.isNotBlank() },
            catalog = env("CAVS_KMP_TEST_CATALOG")?.takeIf { it.isNotBlank() },
            catalogModel = env("CAVS_KMP_TEST_CATALOG_MODEL")?.takeIf { it.isNotBlank() },
            thinkingModel = env("CAVS_KMP_TEST_THINKING_MODEL")?.takeIf { it.isNotBlank() },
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
        assertTrue("sources" in info.features, info.rawJson)
        assertTrue(info.importer >= 1, info.rawJson)
        assertTrue(mesh.installed().any { it.model.startsWith(model.substringBefore('@')) })
    }

    /**
     * A pulled model is on the device once: what [CavsMesh.installed] reports for it, and
     * what the data directory holds where the platform can say ([dirSize]), is about the
     * model's size in the catalog, not twice it. Call it with only [model] pulled.
     */
    suspend fun footprint(mesh: CavsMesh, model: String, dirSize: (() -> Long)? = null) {
        val name = model.substringBefore('@')
        val size = mesh.catalog().first { it.name == name }.bytes
        val held = mesh.installed().first { it.model.startsWith("$name@") }
        val dir = dirSize?.invoke()
        println("footprint: $name ${held.bytesOnDisk} bytes on disk, data dir ${dir ?: "?"}, model $size")
        assertTrue(held.bytesOnDisk > 0 && held.bytesOnDisk <= size + size / 10, "installed: ${held.bytesOnDisk} for $size")
        if (dir != null) {
            assertTrue(dir <= size + size / 5 + (32L shl 20), "data dir: $dir for $size")
        }
    }

    /** What the source offers names the model. */
    suspend fun catalog(mesh: CavsMesh, model: String) {
        val list = mesh.catalog()
        println("catalog: ${list.map { it.reference }}")
        assertTrue(list.any { it.name == model.substringBefore('@') }, "$list")
    }

    /** A file object of the source ([key], when there is one), read now; a key it lacks fails. */
    suspend fun files(mesh: CavsMesh, key: String?) {
        if (key != null) {
            val text = mesh.readTextFile(key)
            println("file $key: ${text.length} characters: ${text.take(80)}")
            assertTrue(text.isNotBlank())
            assertTrue(mesh.readFile(key).contentEquals(text.encodeToByteArray()))
        }
        val e = assertFailsWith<CavsMeshException> {
            mesh.readFile("no/such/file-${kotlin.random.Random.nextLong().toULong()}.json")
        }
        assertTrue(e.code.startsWith("MESH-E-"), e.code)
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

    /**
     * An image and a sound in a chat, as OpenAI content parts: [image] is a red circle on
     * white (PNG), [audio] someone saying "Please remind me to buy milk tomorrow morning"
     * (WAV). A follow-up turn in the session reuses what the image cost.
     */
    suspend fun media(
        mesh: CavsMesh,
        model: String,
        image: ByteArray,
        audio: ByteArray,
        dirSize: (() -> Long)? = null,
        memory: (() -> Long)? = null,
    ) {
        // The process's memory (macOS's and iOS's physical footprint, Android's PSS) as
        // the model loads and its towers start: printed, for the record.
        val start = memory?.invoke() ?: 0L
        fun mem(): String = memory?.let { val now = it(); "${now shr 20} MiB (${(now - start) shr 20} MiB since ensure)" } ?: "?"
        println("media: memory before ensure ${start shr 20} MiB")
        val ready = mesh.ensure(model).filterIsInstance<EnsureEvent.Ready>().first()
        println("media: ready $ready")
        println("media: memory after load ${mem()}")
        footprint(mesh, model, dirSize)
        val look = ChatMessage(
            Role.User,
            listOf(
                Part.Image(image, "image/png", ImageDetail.Low),
                Part.Text("What shape is in this picture, and what color is it? Answer in a few words."),
            ),
        )
        val seen = mesh.chat(model, ChatRequest(listOf(look), temperature = 0f, maxTokens = 24, session = "media"))
        println("media: image → ${seen.text} | ${seen.timings}")
        assertTrue(seen.text.contains("red", ignoreCase = true), seen.rawJson)
        assertTrue(seen.text.contains("circle", ignoreCase = true), seen.rawJson)
        assertTrue(seen.timings.imageMs > 0, "image_ms: ${seen.timings}")
        val again = mesh.chat(
            model,
            ChatRequest(
                listOf(look, ChatMessage.assistant(seen.text), ChatMessage.user("Is it a square? Answer yes or no.")),
                temperature = 0f, maxTokens = 8, session = "media",
            ),
        )
        println("media: follow-up → ${again.text} | reused ${again.timings.reusedTokens} of ${again.promptTokens}")
        assertTrue(again.text.contains("no", ignoreCase = true), again.rawJson)
        assertTrue(again.timings.reusedTokens > 70, "the image is not computed again: ${again.timings}")

        val listen = ChatMessage(
            Role.User,
            listOf(Part.Audio(audio), Part.Text("What does the speaker want to buy? Answer in one word.")),
        )
        println("media: memory after the image ${mem()}")
        val heard = mesh.chat(model, ChatRequest(listOf(listen), temperature = 0f, maxTokens = 16))
        println("media: memory after the sound ${mem()}")
        println("media: audio → ${heard.text} | ${heard.timings}")
        assertTrue(heard.text.contains("milk", ignoreCase = true), heard.rawJson)
        assertTrue(heard.timings.audioMs > 0, "audio_ms: ${heard.timings}")

        // Streamed the same way.
        val pieces = StringBuilder()
        mesh.chatStream(model, ChatRequest(listOf(listen), temperature = 0f, maxTokens = 16)).collect { e ->
            if (e is ChatEvent.Delta) pieces.append(e.text)
        }
        assertEquals(heard.text.trim(), pieces.toString().trim())

        // Gigabytes: not left behind in a test directory.
        assertTrue(mesh.remove(model) > 0)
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

    /**
     * A catalog model by its id: listed with what is installed, its licence, installed from
     * its publisher through every phase, answered, made ready again without a download,
     * removed, and installed again.
     */
    suspend fun sources(mesh: CavsMesh, id: String) {
        val before = mesh.sourcesCatalog()
        println("catalog: serial ${before.serial}, ${before.models.size} models, importer ${before.importer}, offline ${before.offline}")
        val entry = before.models.firstOrNull { it.id == id }
        assertNotNull(entry, "$id in the catalog")
        assertFalse(entry.installed, "$id is not installed yet")
        assertTrue(entry.publisher in setOf("ollama", "hf", "cavsdb"), entry.publisher)
        assertEquals(mesh.deviceInfo().features, before.features)
        assertTrue(entry.installable && entry.missingFeatures.isEmpty(), entry.json)
        println("licence of $id: ${mesh.licenseText(id)?.length ?: 0} chars")

        suspend fun install(): Pair<List<String>, EnsureEvent.Ready> {
            val events = mesh.ensure(id).toList()
            val ready = events.last()
            assertTrue(ready is EnsureEvent.Ready, "the last event is Ready: $events")
            val phases = events.filterIsInstance<EnsureEvent.Progress>().map { it.phase }.distinct()
            return phases to ready
        }
        val (phases, ready) = install()
        println("installed $id: $phases, ${ready.bytesFetched} bytes")
        if (entry.publisher != "cavsdb") {
            assertEquals(listOf("resolve", "download", "verify", "convert", "check", "cleanup", "load"), phases)
        }
        assertTrue(ready.bytesFetched > 0)
        val answer = mesh.chat(id, question)
        println("$id says: ${answer.text}")
        assertTrue(answer.text.isNotBlank())
        val listed = mesh.sourcesCatalog().models.first { it.id == id }
        assertTrue(listed.installed && listed.installedVersion == listed.version, "$listed")
        assertFalse(listed.updateAvailable)

        // Here already: nothing downloaded, and none to update to.
        val (_, again) = install()
        assertEquals(0, again.bytesFetched)
        val updated = mesh.update(id).toList().last()
        assertTrue(updated is EnsureEvent.Ready && updated.bytesFetched == 0L, "$updated")
        // Listed by its catalog id and version.
        val onDevice = mesh.installed().firstOrNull { it.model == id }
        assertNotNull(onDevice, "$id in ${mesh.installed()}")
        assertEquals(listed.version, onDevice.catalogVersion)
        assertNotNull(onDevice.reference)

        // Removed, then installed again from its publisher.
        assertTrue(mesh.remove(id) > 0)
        assertFalse(mesh.sourcesCatalog().models.first { it.id == id }.installed)
        val (_, back) = install()
        assertTrue(back.bytesFetched > 0)
        assertTrue(mesh.chat(id, question).text.isNotBlank())
        mesh.remove(id)
    }

    /** Typed decisions, an answer held to a schema and a strict call, on the catalog's [model] (one that calls functions). */
    suspend fun structured(mesh: CavsMesh, model: String) {
        mesh.ensure(model).collect()
        val decision = mesh.decide(
            model,
            state = "I was charged twice for the same invoice. I want my money back now!",
            questions = mapOf(
                "team" to Question.Choice("billing", "shipping"),
                "angry" to Question.YesNo("Is the customer angry?"),
                "urgency" to Question.Score(listOf("low", "medium", "high")),
            ),
        )
        println("decide: ${decision.answers}")
        val team = decision.answers["team"] as Answer.Choice
        assertEquals("billing", team.choice)
        assertEquals(setOf("billing", "shipping"), team.probabilities.keys)
        assertTrue((decision.answers["angry"] as Answer.YesNo).probability in 0f..1f)
        assertEquals(setOf("0", "1", "2"), (decision.answers["urgency"] as Answer.Score).probabilities.keys)

        val schema = """{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"}},
            "required":["name","age"],"additionalProperties":false}"""
        val answer = mesh.chat(
            model,
            ChatRequest(
                messages = listOf(ChatMessage.user("Ana is 34 years old. Who is she?")),
                temperature = 0f,
                maxTokens = 200,
                responseFormat = ResponseFormat.JsonSchema(schema),
            ),
        )
        println("schema: ${answer.text}")
        val person = Json.parseToJsonElement(answer.text.trim()).jsonObject
        assertEquals(setOf("name", "age"), person.keys)
        assertEquals(34, person["age"]!!.jsonPrimitive.int)
        val refused = ResponseFormat.JsonSchema("""{"type":"string","pattern":"^a+$"}""")
        assertFailsWith<CavsMeshException> { mesh.chat(model, question.copy(responseFormat = refused)) }

        val weather = ToolSpec(
            "get_weather",
            "The current weather in a city",
            """{"type":"object","properties":{"city":{"type":"string"},"unit":{"enum":["celsius","fahrenheit"]}},
                "required":["city","unit"],"additionalProperties":false}""",
            strict = true,
        )
        val called = mesh.chat(
            model,
            ChatRequest(listOf(ChatMessage.user("What is the weather in Lisbon?")), temperature = 0f, maxTokens = 300, tools = listOf(weather)),
        )
        println("strict call: ${called.toolCalls}")
        val arguments = Json.parseToJsonElement(called.toolCalls.first().argumentsJson).jsonObject
        assertEquals(setOf("city", "unit"), arguments.keys)
        assertTrue(arguments["unit"]!!.jsonPrimitive.content in setOf("celsius", "fahrenheit"))
    }

    /**
     * The penalties on repetition reach the engine: a set one changes a greedy answer, and one
     * left `null` keeps the default the model was made ready with. A catalog entry's `sampling`
     * is that default ([EnsureOptions.engineArgs] under the same names), so this is also the
     * entry's value staying in place.
     */
    suspend fun penalties(mesh: CavsMesh, model: String) {
        val ask = ChatRequest(
            messages = listOf(ChatMessage.user("Repeat the word hen ten times, separated by spaces.")),
            temperature = 0f,
            maxTokens = 24,
        )
        // A penalty far past any logit: every token of the window is avoided.
        val strong = mapOf("presence_penalty" to "10000", "repeat_last_n" to "-1")
        mesh.unload(model)
        mesh.ensure(model).collect()
        val greedy = mesh.chat(model, ask).text
        val penalized = mesh.chat(model, ask.copy(presencePenalty = 10000f, repeatLastN = -1)).text
        println("$model: greedy \"$greedy\", penalized \"$penalized\"")
        assertTrue(greedy != penalized, "a set penalty reaches the engine")
        assertEquals(greedy, mesh.chat(model, ask.copy(repetitionPenalty = 1f, presencePenalty = 0f, frequencyPenalty = 0f)).text)

        // Made ready with the penalty as its default: a null field keeps it, a set one wins.
        mesh.unload(model)
        mesh.ensure(model, EnsureOptions(engineArgs = strong)).collect()
        assertEquals(penalized, mesh.chat(model, ask).text, "a null penalty keeps the default")
        assertEquals(greedy, mesh.chat(model, ask.copy(presencePenalty = 0f)).text, "the request's penalty wins")
        mesh.unload(model)
    }

    /**
     * The budget on a model's thoughts reaches the engine: a small one cuts them short and the
     * model still answers, -1 lets it think on; one left `null` keeps the default the model was
     * made ready with (a catalog entry's `sampling`, [EnsureOptions.engineArgs] under the same
     * name). [model] thinks (Qwen 3's `<think>`).
     */
    suspend fun reasoningBudget(mesh: CavsMesh, model: String) {
        val ask = ChatRequest(
            messages = listOf(ChatMessage.user("What is 17 times 23? Answer with the number.")),
            temperature = 0f,
            maxTokens = 400,
            reasoning = true,
        )
        val words = { r: ChatResponse -> (r.reasoning ?: "").split(Regex("\\s+")).count { it.isNotBlank() } }
        mesh.unload(model)
        mesh.ensure(model).collect()
        val free = mesh.chat(model, ask.copy(reasoningBudget = -1))
        val short = mesh.chat(model, ask.copy(reasoningBudget = 16))
        println("$model: ${words(free)} words of thoughts unbudgeted, ${words(short)} with 16 tokens; answer \"${short.text}\"")
        assertTrue(words(short) < words(free), "a budget cuts the thoughts short")
        assertTrue(short.text.isNotBlank(), "after a spent budget the model answers")

        // Made ready with the budget as its default: a null field keeps it, a set one wins.
        mesh.unload(model)
        mesh.ensure(model, EnsureOptions(engineArgs = mapOf("reasoning_budget" to "16"))).collect()
        val byDefault = mesh.chat(model, ask)
        assertEquals(short.reasoning, byDefault.reasoning, "a null budget keeps the default")
        assertEquals(short.text, byDefault.text)
        assertEquals(free.reasoning, mesh.chat(model, ask.copy(reasoningBudget = -1)).reasoning, "the request's budget wins")
        mesh.unload(model)
    }

    /** An unknown model fails with the runtime's code, not a crash. */
    suspend fun failures(mesh: CavsMesh) {
        val e = assertFailsWith<CavsMeshException> {
            mesh.chat("no-such-model@v1", question)
        }
        assertTrue(e.code.startsWith("MESH-E-"), e.code)
    }

    /** Every scenario the setup has models for. */
    suspend fun all(setup: TestSetup, dirSize: (() -> Long)? = null) {
        val model = setup.model!!
        CavsMesh.open(setup.config()).use { mesh ->
            catalog(mesh, model)
            files(mesh, setup.file)
            ensureCancel(mesh, model)
            core(mesh, model)
            footprint(mesh, model, dirSize)
            streamCancel(mesh, model)
            session(mesh, model)
            // A separate embedder (CAVS_KMP_TEST_EMBED) is pulled first: embed() needs a
            // model that is ready on the device, like chat().
            val embedder = setup.embed?.takeIf { it.isNotBlank() && it != model }
            embedder?.let { mesh.ensure(it).collect() }
            embed(mesh, embedder ?: model)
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
