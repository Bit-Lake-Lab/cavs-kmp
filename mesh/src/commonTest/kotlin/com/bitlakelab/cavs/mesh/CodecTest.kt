package com.bitlakelab.cavs.mesh

import com.bitlakelab.cavs.mesh.internal.Codec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The JSON the SDK sends to the runtime and reads back, without the runtime. */
class CodecTest {
    private fun parse(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test
    fun configAndOptions() {
        val c = parse(Codec.config(MeshConfig("/data", "https://h/r/gallery", "t", listOf("signed-by ab"))))
        assertEquals("/data", c["data_dir"]!!.jsonPrimitive.content)
        assertEquals("t", c["cavs_token"]!!.jsonPrimitive.content)
        assertEquals("signed-by ab", c["requires"]!!.jsonArray[0].jsonPrimitive.content)
        assertNull(parse(Codec.config(MeshConfig("/d", "/repo")))["cavs_token"])

        val o = parse(Codec.ensureOptions(EnsureOptions(device = Device.Gpu, threads = 4, context = 4096, engineArgs = mapOf("precision" to "exact"))))
        assertEquals("native", o["engine"]!!.jsonPrimitive.content)
        assertEquals("gpu", o["device"]!!.jsonPrimitive.content)
        assertEquals(4, o["threads"]!!.jsonPrimitive.content.toInt())
        assertEquals(4096, o["context"]!!.jsonPrimitive.content.toInt())
        assertEquals("exact", o["engine_args"]!!.jsonObject["precision"]!!.jsonPrimitive.content)
        assertNull(o["update"])
        val u = parse(Codec.ensureOptions(EnsureOptions(update = true)))
        assertEquals(true, u["update"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test
    fun chatRequests() {
        val call = ToolCall("call_1", "turn_on_flashlight", """{"on":true}""")
        val r = ChatRequest(
            messages = listOf(
                ChatMessage.system("Be brief."),
                ChatMessage(Role.User, listOf(Part.Text("What is this?"), Part.Image(byteArrayOf(1, 2, 3), "image/png"), Part.Audio(byteArrayOf(4)), Part.Image(byteArrayOf(5), "image/jpeg", ImageDetail.Low))),
                ChatMessage(Role.Assistant, emptyList(), toolCalls = listOf(call)),
                ChatMessage.tool("call_1", """{"ok":true}"""),
            ),
            tools = listOf(ToolSpec("turn_on_flashlight", "Turns it on", """{"type":"object","properties":{"on":{"type":"boolean"}}}""")),
            temperature = 0f, topK = 64, topP = 0.95f, minP = 0.05f, maxTokens = 128, seed = 7,
            stop = listOf("</s>"), session = "s1", reasoning = true,
        )
        val j = parse(Codec.chatRequest("gemma@v1", r))
        assertEquals("gemma@v1", j["model"]!!.jsonPrimitive.content)
        val m = j["messages"]!!.jsonArray
        assertEquals("system", m[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("Be brief.", m[0].jsonObject["content"]!!.jsonPrimitive.content)
        val parts = m[1].jsonObject["content"]!!.jsonArray
        assertEquals("text", parts[0].jsonObject["type"]!!.jsonPrimitive.content)
        // The runtime's shapes, exactly: OpenAI's image_url (a data: URI, a detail) and input_audio.
        assertEquals(parse("""{"type":"image_url","image_url":{"url":"data:image/png;base64,AQID","detail":"auto"}}"""), parts[1].jsonObject)
        assertEquals(parse("""{"type":"input_audio","input_audio":{"data":"BA==","format":"wav"}}"""), parts[2].jsonObject)
        assertEquals(parse("""{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,BQ==","detail":"low"}}"""), parts[3].jsonObject)
        val tc = m[2].jsonObject["tool_calls"]!!.jsonArray[0].jsonObject
        assertEquals("""{"on":true}""", tc["function"]!!.jsonObject["arguments"]!!.jsonPrimitive.content, "arguments travel as a JSON string")
        assertEquals("", m[2].jsonObject["content"]!!.jsonPrimitive.content)
        assertEquals("call_1", m[3].jsonObject["tool_call_id"]!!.jsonPrimitive.content)
        assertEquals("turn_on_flashlight", m[3].jsonObject["name"]!!.jsonPrimitive.content, "the tool answered is named")
        val tool = j["tools"]!!.jsonArray[0].jsonObject["function"]!!.jsonObject
        assertTrue(tool["parameters"] is JsonObject, "parameters are a schema, not a string")
        assertEquals("0.0", j["temperature"]!!.jsonPrimitive.content)
        assertEquals("64", j["top_k"]!!.jsonPrimitive.content)
        assertEquals("s1", j["session"]!!.jsonPrimitive.content)
        assertEquals("true", j["reasoning"]!!.jsonPrimitive.content)
        assertTrue(j["stop"] is JsonArray)
        val plain = parse(Codec.chatRequest("m", ChatRequest(listOf(ChatMessage.user("hi")))))
        assertNull(plain["reasoning"])
        assertNull(plain["tools"])
        // The penalties under the runtime's names; unset ones are left out, for the entry's.
        val penalized = parse(Codec.chatRequest("m", ChatRequest(listOf(ChatMessage.user("hi")), repetitionPenalty = 1.1f, presencePenalty = 0.5f, frequencyPenalty = 0.25f, repeatLastN = -1)))
        assertEquals(1.1f, penalized["repetition_penalty"]!!.jsonPrimitive.content.toFloat())
        assertEquals("0.5", penalized["presence_penalty"]!!.jsonPrimitive.content)
        assertEquals("0.25", penalized["frequency_penalty"]!!.jsonPrimitive.content)
        assertEquals("-1", penalized["repeat_last_n"]!!.jsonPrimitive.content)
        for (k in listOf("repetition_penalty", "presence_penalty", "frequency_penalty", "repeat_last_n", "reasoning_budget")) {
            assertNull(plain[k], k)
        }
        // The thoughts' budget, 0 and -1 included; unset, left out for the entry's.
        for (budget in listOf(-1, 0, 256)) {
            val capped = parse(Codec.chatRequest("m", ChatRequest(listOf(ChatMessage.user("hi")), reasoning = true, reasoningBudget = budget)))
            assertEquals(budget.toString(), capped["reasoning_budget"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun chatResponses() {
        val raw = """
            {"id":"x","object":"chat.completion","created":1,"model":"m",
             "choices":[{"index":0,"finish_reason":"tool_calls","message":{"role":"assistant","content":null,
                "reasoning_content":"thinking",
                "tool_calls":[{"id":"call_9","type":"function","function":{"name":"f","arguments":"{\"a\":1}"}}]}}],
             "usage":{"prompt_tokens":12,"completion_tokens":5,"total_tokens":17},
             "mesh":{"model":"m@v1","manifest_id":"ab","engine":"native","device":"gpu (Apple M5 Pro, Metal)",
                     "timings":{"load_ms":10,"prefill_ms":20,"ttft_ms":25,"decode_ms":30,"prefill_tps":600.5,
                                "decode_tps":50.25,"reused_tokens":8,"image_ms":0,"audio_ms":0}}}
        """.trimIndent()
        val r = Codec.chatResponse(raw)
        assertEquals("", r.text)
        assertEquals("thinking", r.reasoning)
        assertEquals(listOf(ToolCall("call_9", "f", """{"a":1}""")), r.toolCalls)
        assertEquals("tool_calls", r.finishReason)
        assertEquals(12, r.promptTokens)
        assertEquals(5, r.completionTokens)
        assertEquals(Timings(10, 20, 25, 30, 600.5, 50.25, 8), r.timings)
        assertEquals("native", r.engine)
        assertEquals("metal", r.device)
        assertEquals(raw, r.rawJson)
        assertEquals("cpu", Codec.shortDevice("cpu (neon+dotprod, 6 threads)"))
        assertEquals("vulkan", Codec.shortDevice("vulkan"))
    }

    @Test
    fun errorsAndEvents() {
        val e = Codec.error("""{"error":{"message":"cancelled: by the app","type":"MESH-E-CANCELLED","code":"MESH-E-CANCELLED"}}""")
        assertEquals("MESH-E-CANCELLED", e.code)
        assertEquals("cancelled: by the app", e.message)
        assertEquals("MESH-E-INTERNAL", Codec.error("boom").code)
        val p = Codec.event("""{"model":"m","phase":"fetch","done":10,"total":100}""")!!
        assertEquals(EnsureEvent.Progress("fetch", 10, 100), p)
        val ready = Codec.ready("""{"model":"m@v1","manifest_id":"ab","bytes_fetched":5,"offline":false,"engine":"native","device":"cpu (neon, 4 threads)","load_ms":12}""")
        assertEquals(EnsureEvent.Ready("m@v1", "ab", 5, false, "native", "cpu", 12), ready)
    }

    @Test
    fun listsAndInfo() {
        val cat = Codec.catalog("""{"models":[{"name":"g","version":"v2","manifest_id":"ab","bytes":9,"format":"gguf","labels":{"family":"gemma","tensors":12}}]}""")
        assertEquals("g@v2", cat[0].reference)
        assertEquals("12", cat[0].labels["tensors"])
        val numeric = Codec.catalog("""{"models":[{"name":"g","version":3}]}""")
        assertEquals("v3", numeric[0].version)
        val inst = Codec.installed("""{"models":[{"model":"g@v2","manifest_id":"ab","bytes_on_disk":100,"loaded":true}]}""")
        assertEquals(InstalledModel("g@v2", "ab", 100, true), inst[0])
        val fromCatalog = Codec.installed(
            """{"models":[{"model":"qwen3-0.6b","id":"qwen3-0.6b","version":2,"ref":"qwen3-0.6b@v3",
               "manifest_id":"cd","bytes_on_disk":7,"loaded":false,"importer":2}]}""".trimIndent(),
        )
        assertEquals(
            InstalledModel("qwen3-0.6b", "cd", 7, false, catalogVersion = 2, reference = "qwen3-0.6b@v3", importer = 2),
            fromCatalog[0],
        )
        assertEquals(42, Codec.bytesFreed("""{"removed":true,"bytes_freed":42}"""))
        val d = Codec.deviceInfo("""{"version":"0.6.0","engines":["native","onnx"],"cpu":{"arch":"aarch64","cores":12,"features":["neon","dotprod"]},"gpus":[{"name":"Apple M5 Pro","backend":"metal","memory":0}],"memory":{"total":100,"available":50}}""")
        assertEquals(listOf("native", "onnx"), d.engines)
        assertEquals(12, d.cpu.cores)
        assertEquals("metal", d.gpus[0].backend)
        assertEquals(MemoryInfo(100, 50), d.memory)
        assertEquals(0, d.importer)
        assertEquals(emptyList(), d.features)
        val withFeatures = Codec.deviceInfo(
            """{"version":"0.9.5","importer":1,"features":["sources","range-install","ollama-tensors","ollama-quant"],
               "engines":["native"],"cpu":{"arch":"aarch64","cores":8,"features":["neon"]},"gpus":[],
               "memory":{"total":1,"available":1}}""",
        )
        assertEquals(1, withFeatures.importer)
        assertEquals(listOf("sources", "range-install", "ollama-tensors", "ollama-quant"), withFeatures.features)
        assertEquals(listOf("neon"), withFeatures.cpu.features)
        val emb = Codec.embeddings("""{"object":"list","data":[{"index":1,"embedding":[3.0]},{"index":0,"embedding":[1.0,2.0]}]}""")
        assertContentEquals(floatArrayOf(1f, 2f), emb[0])
        assertContentEquals(floatArrayOf(3f), emb[1])
    }

    @Test
    fun speechAndSegmentation() {
        val t = Codec.transcript("""{"text":"hola","segments":[{"start_ms":0,"end_ms":500,"text":"hola"}]}""")
        assertEquals(Segment(0, 500, "hola"), t.segments[0])
        val s = Codec.speech("""{"audio":{"data":"AQID","sample_rate":24000},"voices":["af"]}""")
        assertContentEquals(byteArrayOf(1, 2, 3), s.wav)
        assertEquals(24000, s.sampleRate)
        val mask = Codec.mask("""{"mask":{"width":2,"height":1,"data":"AP8="}}""")
        assertContentEquals(byteArrayOf(0, -1), mask.alpha)
        val req = parse(Codec.segmentRequest(Part.Image(byteArrayOf(1), "image/png"), listOf(Point(0.5f, 0.25f))))
        assertEquals("0.25", req["points"]!!.jsonArray[0].jsonObject["y"]!!.jsonPrimitive.content)
        val tr = parse(Codec.transcribeRequest(byteArrayOf(1, 2, 3), null, true))
        assertEquals("AQID", tr["audio"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertFalse(tr.containsKey("language"))
        assertEquals(JsonPrimitive(true), tr["timestamps"])
    }

    @Test
    fun decisions() {
        val req = parse(
            Codec.decideRequest(
                "I was charged twice.",
                mapOf(
                    "team" to Question.Choice("billing", "shipping"),
                    "angry" to Question.YesNo("Is the customer angry?"),
                    "urgency" to Question.Score(listOf("low", "high")),
                ),
                listOf(Part.Image(byteArrayOf(1), "image/png")),
            ),
        )
        assertEquals("data:image/png;base64,AQ==", req["images"]!!.jsonArray[0].jsonPrimitive.content)
        val questions = req["questions"]!!.jsonObject
        assertEquals(listOf("billing", "shipping"), questions["team"]!!.jsonObject["criteria"]!!.jsonObject.keys.toList())
        assertEquals("noul", questions["angry"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("high", questions["urgency"]!!.jsonObject["criteria"]!!.jsonArray[1].jsonPrimitive.content)

        val d = Codec.decision(
            """{"answers":{"team":{"type":"choice","choice":"billing","probabilities":{"billing":0.9,"shipping":0.1},""" +
                """"confidence":0.8},"angry":{"type":"noul","noul":0.25},"tags":{"type":"choice","choices":["a","b"],""" +
                """"probabilities":{"a":0.9,"b":0.7}},"urgency":{"type":"score","score":1.5,"confidence":0.5}}}""",
        )
        val team = d.answers["team"] as Answer.Choice
        assertEquals("billing" to 0.9f, team.choice to team.probabilities["billing"])
        assertEquals(Answer.YesNo(0.25f), d.answers["angry"])
        assertEquals(listOf("a", "b"), (d.answers["tags"] as Answer.Choice).choices)
        assertEquals(1.5f, (d.answers["urgency"] as Answer.Score).score)
    }

    @Test
    fun answersInJson() {
        fun format(f: ResponseFormat?) =
            parse(Codec.chatRequest("m", ChatRequest(listOf(ChatMessage.user("hi")), responseFormat = f)))["response_format"]
        assertEquals(null, format(null))
        assertEquals("""{"type":"json_object"}""", format(ResponseFormat.JsonObject).toString())
        // The schema's keys keep their order.
        assertEquals(
            """{"type":"json_schema","json_schema":{"name":"answer","strict":true,"schema":{"z":{},"a":{}}}}""",
            format(ResponseFormat.JsonSchema("""{"z":{},"a":{}}""")).toString(),
        )
        assertFailsWith<CavsMeshException> { format(ResponseFormat.JsonSchema("{")) }
        val tools = listOf(ToolSpec("f", "", "{}", strict = true), ToolSpec("g", "", "{}"))
        val sent = parse(Codec.chatRequest("m", ChatRequest(listOf(ChatMessage.user("hi")), tools)))["tools"]!!.jsonArray
        assertEquals(listOf(true, false), sent.map { it.jsonObject["function"]!!.jsonObject.containsKey("strict") })
    }

    @Test
    fun strokesWordsAndSounds() {
        val req = parse(
            Codec.segmentStrokesRequest(
                Part.Image(byteArrayOf(1), "image/png"),
                listOf(Stroke(listOf(Point(0.1f, 0.2f), Point(0.3f, 0.4f)), Brush.Negative), Stroke(listOf(Point(0.5f, 0.5f)))),
            ),
        )
        assertEquals("AQ==", req["image"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        val strokes = req["strokes"]!!.jsonArray
        assertEquals("negative", strokes[0].jsonObject["brush"]!!.jsonPrimitive.content)
        assertEquals("positive", strokes[1].jsonObject["brush"]!!.jsonPrimitive.content)
        assertEquals("0.3", strokes[0].jsonObject["points"]!!.jsonArray[1].jsonObject["x"]!!.jsonPrimitive.content)

        val mask = Codec.mask("""{"mask":{"width":1,"height":1,"format":"raw","data":"/w=="},"coverage":0.25}""")
        assertEquals(0.25f, mask.coverage)

        val t = Codec.transcript(
            """{"text":"hi there","segments":[{"start_ms":0,"end_ms":900,"text":"hi there"}],""" +
                """"words":[{"start_ms":0,"end_ms":300,"text":"hi"},{"start_ms":400,"end_ms":900,"text":"there"}]}""",
        )
        assertEquals(listOf("hi", "there"), t.words.map { it.text })
        assertEquals(400L, t.words[1].startMs)
        assertTrue(Codec.transcript("""{"text":"x","segments":[]}""").words.isEmpty())

        val e = parse(Codec.embedPartsRequest("m", listOf(Part.Text("a"), Part.Audio(byteArrayOf(1, 2, 3)))))
        val input = e["input"]!!.jsonArray
        assertEquals("input_audio", input[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("AQID", input[1].jsonObject["input_audio"]!!.jsonObject["data"]!!.jsonPrimitive.content)
    }

    @Test
    fun sourcesCatalogAndLicence() {
        val withCatalog = parse(Codec.config(MeshConfig("/d", "/repo", catalog = "https://api/v1/models/catalog")))
        assertEquals("https://api/v1/models/catalog", withCatalog["catalog"]!!.jsonPrimitive.content)
        assertNull(parse(Codec.config(MeshConfig("/d", "/repo")))["catalog"])

        val json = """{"version": 5, "serial": 7, "importer_latest": 1, "offline": true, "importer": 1,
            "features": ["sources", "ollama-tensors"],
            "models": [
              {"id": "qwen3-0.6b", "name": "Qwen3 0.6B", "kind": "chat", "version": 2,
               "installed": true, "installed_version": 1, "update_available": true,
               "update_bytes": 683000000, "retired": false, "publisher": "ollama", "size_bytes": 522640096,
               "importer_min": 1, "license": "Apache-2.0", "capabilities": {"text": true}},
              {"id": "old", "version": 1, "installed": false, "installed_version": null,
               "retired": true, "publisher": "hf"},
              {"id": "packed", "version": 1, "publisher": "ollama", "installed": true, "reconvert": true,
               "reconvert_bytes": 2400000000,
               "requires": ["ollama-tensors", "ollama-quant"], "missing_features": ["ollama-quant"]},
              {"name": "no id"}
            ]}"""
        val c = Codec.sourcesCatalog(json)
        assertEquals(7, c.serial)
        assertTrue(c.offline)
        assertEquals(1, c.importer)
        assertEquals(3, c.models.size)
        assertEquals(listOf("sources", "ollama-tensors"), c.features)
        val q = c.models[0]
        assertEquals("qwen3-0.6b", q.id)
        assertEquals(2, q.version)
        assertEquals(1L, q.installedVersion)
        assertTrue(q.installed && q.updateAvailable && !q.retired)
        assertEquals("ollama", q.publisher)
        assertEquals(522640096, q.sizeBytes)
        assertEquals("Apache-2.0", q.license)
        assertEquals(683000000L, q.updateBytes)
        assertNull(c.models[1].updateBytes)
        assertEquals(true, parse(q.json)["capabilities"]!!.jsonObject["text"]!!.jsonPrimitive.content.toBoolean())
        val old = c.models[1]
        assertNull(old.installedVersion)
        assertTrue(old.retired)
        assertEquals("old", old.name)
        assertFalse(old.installable)
        assertTrue(q.installable && q.requires.isEmpty() && q.missingFeatures.isEmpty())
        val packed = c.models[2]
        assertEquals(listOf("ollama-tensors", "ollama-quant"), packed.requires)
        assertEquals(listOf("ollama-quant"), packed.missingFeatures)
        assertFalse(packed.installable)
        assertTrue(packed.reconvert)
        assertEquals(2400000000L, packed.reconvertBytes)
        assertFalse(q.reconvert)
        assertNull(q.reconvertBytes)
        assertEquals(json, c.json)

        assertEquals("MIT\n", Codec.licenseText("""{"id": "x", "text": "MIT\n"}"""))
        assertNull(Codec.licenseText("""{"id": "x", "text": null}"""))
    }
}
