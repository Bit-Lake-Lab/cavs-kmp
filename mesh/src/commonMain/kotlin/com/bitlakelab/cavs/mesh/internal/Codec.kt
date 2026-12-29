package com.bitlakelab.cavs.mesh.internal

import com.bitlakelab.cavs.mesh.Answer
import com.bitlakelab.cavs.mesh.CatalogModel
import com.bitlakelab.cavs.mesh.CavsMeshException
import com.bitlakelab.cavs.mesh.ChatMessage
import com.bitlakelab.cavs.mesh.ChatRequest
import com.bitlakelab.cavs.mesh.ChatResponse
import com.bitlakelab.cavs.mesh.CpuInfo
import com.bitlakelab.cavs.mesh.Decision
import com.bitlakelab.cavs.mesh.Device
import com.bitlakelab.cavs.mesh.DeviceInfo
import com.bitlakelab.cavs.mesh.EnsureEvent
import com.bitlakelab.cavs.mesh.EnsureOptions
import com.bitlakelab.cavs.mesh.GpuInfo
import com.bitlakelab.cavs.mesh.ImageDetail
import com.bitlakelab.cavs.mesh.InstalledModel
import com.bitlakelab.cavs.mesh.Mask
import com.bitlakelab.cavs.mesh.MemoryInfo
import com.bitlakelab.cavs.mesh.MeshConfig
import com.bitlakelab.cavs.mesh.Part
import com.bitlakelab.cavs.mesh.Point
import com.bitlakelab.cavs.mesh.Question
import com.bitlakelab.cavs.mesh.RemoteModel
import com.bitlakelab.cavs.mesh.ResponseFormat
import com.bitlakelab.cavs.mesh.Role
import com.bitlakelab.cavs.mesh.Segment
import com.bitlakelab.cavs.mesh.SourcesCatalog
import com.bitlakelab.cavs.mesh.Speech
import com.bitlakelab.cavs.mesh.Stroke
import com.bitlakelab.cavs.mesh.Timings
import com.bitlakelab.cavs.mesh.ToolCall
import com.bitlakelab.cavs.mesh.Transcript
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** The JSON the C ABI takes and gives, to and from the SDK's types. */
@OptIn(ExperimentalEncodingApi::class)
internal object Codec {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---- requests ----

    fun config(c: MeshConfig): String = buildJsonObject {
        put("data_dir", c.dataDir)
        put("source", c.source)
        c.token?.let { put("cavs_token", it) }
        if (c.requires.isNotEmpty()) put("requires", strings(c.requires))
        c.catalog?.let { put("catalog", it) }
    }.toString()

    fun ensureOptions(o: EnsureOptions): String = buildJsonObject {
        put("engine", o.engine)
        if (o.engineArgs.isNotEmpty()) {
            put("engine_args", buildJsonObject { o.engineArgs.forEach { (k, v) -> put(k, v) } })
        }
        put(
            "device",
            when (o.device) {
                Device.Cpu -> "cpu"
                Device.Gpu -> "gpu"
                Device.Auto -> "auto"
            },
        )
        o.threads?.let { put("threads", it) }
        o.context?.let { put("context", it) }
        if (o.update) put("update", true)
    }.toString()

    fun chatRequest(model: String, r: ChatRequest): String = buildJsonObject {
        put("model", model)
        put("messages", buildJsonArray { r.messages.forEachIndexed { i, m -> add(message(m, r.messages, i)) } })
        if (r.tools.isNotEmpty()) {
            put("tools", buildJsonArray {
                r.tools.forEach { t ->
                    add(buildJsonObject {
                        put("type", "function")
                        put("function", buildJsonObject {
                            put("name", t.name)
                            put("description", t.description)
                            put("parameters", parseOr(t.parametersJson) { JsonObject(emptyMap()) })
                            if (t.strict) put("strict", true)
                        })
                    })
                }
            })
        }
        r.temperature?.let { put("temperature", it) }
        r.topP?.let { put("top_p", it) }
        r.topK?.let { put("top_k", it) }
        r.minP?.let { put("min_p", it) }
        r.repetitionPenalty?.let { put("repetition_penalty", it) }
        r.presencePenalty?.let { put("presence_penalty", it) }
        r.frequencyPenalty?.let { put("frequency_penalty", it) }
        r.repeatLastN?.let { put("repeat_last_n", it) }
        r.reasoningBudget?.let { put("reasoning_budget", it) }
        r.maxTokens?.let { put("max_tokens", it) }
        r.seed?.let { put("seed", it) }
        if (r.stop.isNotEmpty()) put("stop", strings(r.stop))
        r.session?.let { put("session", it) }
        if (r.reasoning) put("reasoning", true)
        r.responseFormat?.let { put("response_format", responseFormat(it)) }
    }.toString()

    private fun responseFormat(f: ResponseFormat): JsonObject = buildJsonObject {
        when (f) {
            ResponseFormat.JsonObject -> put("type", "json_object")
            is ResponseFormat.JsonSchema -> {
                put("type", "json_schema")
                put("json_schema", buildJsonObject {
                    put("name", f.name)
                    put("strict", f.strict)
                    // A schema that is not JSON holds the answer to nothing: say so now.
                    put("schema", parseOr(f.schemaJson) {
                        throw CavsMeshException("MESH-E-INVALID", "responseFormat: the schema is not JSON")
                    })
                })
            }
        }
    }

    private fun message(m: ChatMessage, all: List<ChatMessage>, index: Int): JsonObject = buildJsonObject {
        put("role", role(m.role))
        val media = m.parts.any { it !is Part.Text }
        if (media) {
            put("content", buildJsonArray { m.parts.forEach { add(part(it)) } })
        } else {
            put("content", m.parts.joinToString("\n") { (it as Part.Text).text })
        }
        if (m.toolCalls.isNotEmpty()) {
            put("tool_calls", buildJsonArray {
                m.toolCalls.forEach { c ->
                    add(buildJsonObject {
                        put("id", c.id)
                        put("type", "function")
                        put("function", buildJsonObject {
                            put("name", c.name)
                            put("arguments", c.argumentsJson)
                        })
                    })
                }
            })
        }
        m.toolCallId?.let { id ->
            put("tool_call_id", id)
            // The name of the function answered: what templates that do not read
            // tool_call_id (FunctionGemma's) need.
            all.subList(0, index).asReversed()
                .firstNotNullOfOrNull { prev -> prev.toolCalls.firstOrNull { it.id == id } }
                ?.let { put("name", it.name) }
        }
    }

    private fun role(r: Role) = when (r) {
        Role.System -> "system"
        Role.User -> "user"
        Role.Assistant -> "assistant"
        Role.Tool -> "tool"
    }

    fun part(p: Part): JsonObject = when (p) {
        is Part.Text -> buildJsonObject {
            put("type", "text")
            put("text", p.text)
        }
        is Part.Image -> buildJsonObject {
            put("type", "image_url")
            put("image_url", buildJsonObject {
                put("url", "data:${p.mime};base64,${Base64.encode(p.bytes)}")
                put("detail", when (p.detail) {
                    ImageDetail.Auto -> "auto"
                    ImageDetail.Low -> "low"
                    ImageDetail.High -> "high"
                })
            })
        }
        is Part.Audio -> buildJsonObject {
            put("type", "input_audio")
            put("input_audio", buildJsonObject {
                put("data", Base64.encode(p.wav))
                put("format", "wav")
            })
        }
    }

    fun embedRequest(model: String, inputs: List<String>): String = buildJsonObject {
        put("model", model)
        put("input", strings(inputs))
    }.toString()

    fun embedPartsRequest(model: String, inputs: List<Part>): String = buildJsonObject {
        put("model", model)
        put("input", buildJsonArray {
            inputs.forEach { add(part(it)) }
        })
    }.toString()

    fun transcribeRequest(wav: ByteArray, language: String?, timestamps: Boolean): String = buildJsonObject {
        put("audio", buildJsonObject { put("data", Base64.encode(wav)) })
        language?.let { put("language", it) }
        put("timestamps", timestamps)
    }.toString()

    fun speakRequest(text: String, voice: String?, speed: Float): String = buildJsonObject {
        put("input", text)
        voice?.let { put("voice", it) }
        put("speed", speed)
    }.toString()

    fun segmentRequest(image: Part.Image, points: List<Point>): String = buildJsonObject {
        put("image", image(image))
        put("points", points(points))
    }.toString()

    fun segmentStrokesRequest(image: Part.Image, strokes: List<Stroke>): String = buildJsonObject {
        put("image", image(image))
        put("strokes", buildJsonArray {
            strokes.forEach { s ->
                add(buildJsonObject {
                    put("brush", s.brush.name.lowercase())
                    put("points", points(s.points))
                })
            }
        })
    }.toString()

    fun decideRequest(state: String, questions: Map<String, Question>, images: List<Part.Image>): String =
        buildJsonObject {
            put("state", state)
            if (images.isNotEmpty()) {
                put("images", strings(images.map { "data:${it.mime};base64,${Base64.encode(it.bytes)}" }))
            }
            put("questions", buildJsonObject {
                questions.forEach { (id, q) ->
                    put(id, buildJsonObject {
                        q.instructions?.let { put("instructions", it) }
                        when (q) {
                            is Question.YesNo -> put("type", "noul")
                            is Question.Choice -> {
                                put("type", "choice")
                                put("criteria", buildJsonObject { q.options.forEach { (o, means) -> put(o, means) } })
                                if (q.multiple) put("multiple", true)
                            }
                            is Question.Score -> {
                                put("type", "score")
                                put("criteria", strings(q.levels))
                            }
                        }
                    })
                }
            })
        }.toString()

    fun decision(text: String): Decision {
        val answers = LinkedHashMap<String, Answer>()
        obj(text)["answers"]?.jsonObject?.forEach { (id, e) ->
            val a = e.jsonObject
            fun number(key: String) = a[key]?.jsonPrimitive?.floatOrNull ?: 0f
            val probabilities = (a["probabilities"] as? JsonObject).orEmpty()
                .mapValues { it.value.jsonPrimitive.floatOrNull ?: 0f }
            when (a.str("type")) {
                "noul" -> answers[id] = Answer.YesNo(number("noul"))
                "score" -> answers[id] = Answer.Score(number("score"), probabilities, number("confidence"))
                "choice" -> {
                    val several = (a["choices"] as? JsonArray)?.map { it.jsonPrimitive.content }
                    answers[id] = Answer.Choice(several ?: listOfNotNull(a.str("choice")), probabilities, number("confidence"))
                }
            }
        }
        return Decision(answers, text)
    }

    private fun image(image: Part.Image) = buildJsonObject {
        put("data", Base64.encode(image.bytes))
        put("mime", image.mime)
    }

    private fun points(points: List<Point>) = buildJsonArray {
        points.forEach { p ->
            add(buildJsonObject {
                put("x", p.x)
                put("y", p.y)
            })
        }
    }

    // ---- answers ----

    fun error(text: String): CavsMeshException {
        val e = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonObject }.getOrNull()
        val code = e?.str("code") ?: e?.str("type") ?: "MESH-E-INTERNAL"
        val message = e?.str("message") ?: text
        return CavsMeshException(code, message)
    }

    /** An ensure event: [EnsureEvent.Progress], or `null` for one this SDK does not know. */
    fun event(text: String): EnsureEvent.Progress? {
        val o = obj(text)
        val phase = o.str("phase") ?: return null
        return EnsureEvent.Progress(phase, o.long("done"), o.long("total"))
    }

    fun ready(text: String): EnsureEvent.Ready {
        val o = obj(text)
        return EnsureEvent.Ready(
            model = o.str("model") ?: "",
            manifestId = o.str("manifest_id") ?: "",
            bytesFetched = o.long("bytes_fetched"),
            offline = o.bool("offline"),
            engine = o.str("engine") ?: "",
            device = shortDevice(o.str("device")),
            loadMs = o.long("load_ms"),
        )
    }

    fun chatResponse(text: String): ChatResponse {
        val o = obj(text)
        val choice = o["choices"]?.arrayOrNull()?.firstOrNull()?.objOrNull()
        val message = choice?.get("message")?.objOrNull()
        val mesh = o["mesh"]?.objOrNull()
        val t = mesh?.get("timings")?.objOrNull()
        val usage = o["usage"]?.objOrNull()
        return ChatResponse(
            text = message?.str("content") ?: "",
            reasoning = message?.str("reasoning_content")?.takeIf { it.isNotEmpty() },
            toolCalls = message?.get("tool_calls")?.arrayOrNull()?.mapNotNull { toolCall(it) } ?: emptyList(),
            finishReason = choice?.str("finish_reason") ?: "stop",
            promptTokens = usage?.long("prompt_tokens")?.toInt() ?: 0,
            completionTokens = usage?.long("completion_tokens")?.toInt() ?: 0,
            timings = Timings(
                loadMs = t?.long("load_ms") ?: 0,
                prefillMs = t?.long("prefill_ms") ?: 0,
                ttftMs = t?.long("ttft_ms") ?: 0,
                decodeMs = t?.long("decode_ms") ?: 0,
                prefillTps = t?.double("prefill_tps") ?: 0.0,
                decodeTps = t?.double("decode_tps") ?: 0.0,
                reusedTokens = t?.long("reused_tokens")?.toInt() ?: 0,
                imageMs = t?.long("image_ms") ?: 0,
                audioMs = t?.long("audio_ms") ?: 0,
            ),
            engine = mesh?.str("engine") ?: "",
            device = shortDevice(mesh?.str("device")),
            rawJson = text,
        )
    }

    private fun toolCall(e: JsonElement): ToolCall? {
        val o = e.objOrNull() ?: return null
        val f = o["function"]?.objOrNull() ?: return null
        val args = when (val a = f["arguments"]) {
            null, JsonNull -> "{}"
            is JsonPrimitive -> a.contentOrNull ?: "{}"
            else -> a.toString()
        }
        return ToolCall(o.str("id") ?: "", f.str("name") ?: "", args)
    }

    fun embeddings(text: String): List<FloatArray> {
        val data = obj(text)["data"]?.arrayOrNull() ?: return emptyList()
        return data.mapIndexedNotNull { i, e ->
            val o = e.objOrNull() ?: return@mapIndexedNotNull null
            val index = o["index"]?.let { (it as? JsonPrimitive)?.longOrNull?.toInt() } ?: i
            val v = o["embedding"]?.arrayOrNull() ?: return@mapIndexedNotNull null
            index to FloatArray(v.size) { k -> (v[k] as JsonPrimitive).doubleOrNull?.toFloat() ?: 0f }
        }.sortedBy { it.first }.map { it.second }
    }

    fun catalog(text: String): List<RemoteModel> =
        obj(text)["models"]?.arrayOrNull()?.mapNotNull { e ->
            val o = e.objOrNull() ?: return@mapNotNull null
            RemoteModel(
                name = o.str("name") ?: return@mapNotNull null,
                version = o["version"]?.let { v ->
                    val p = v as? JsonPrimitive
                    p?.longOrNull?.let { "v$it" } ?: p?.contentOrNull
                } ?: "",
                manifestId = o.str("manifest_id") ?: "",
                bytes = o.long("bytes"),
                format = o.str("format") ?: "other",
                labels = o["labels"]?.objOrNull()?.mapValues { (_, v) ->
                    (v as? JsonPrimitive)?.contentOrNull ?: v.toString()
                } ?: emptyMap(),
            )
        } ?: emptyList()

    fun installed(text: String): List<InstalledModel> =
        obj(text)["models"]?.arrayOrNull()?.mapNotNull { e ->
            val o = e.objOrNull() ?: return@mapNotNull null
            InstalledModel(
                model = o.str("model") ?: return@mapNotNull null,
                manifestId = o.str("manifest_id") ?: "",
                bytesOnDisk = o.long("bytes_on_disk"),
                loaded = o.bool("loaded"),
                catalogVersion = (o["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull,
                reference = o.str("ref"),
                importer = o.long("importer").toInt(),
            )
        } ?: emptyList()

    fun bytesFreed(text: String): Long = obj(text).long("bytes_freed")

    /** `{"key", "bytes", "text"}` (UTF-8) or `{"key", "bytes", "data": base64}`. */
    @OptIn(ExperimentalEncodingApi::class)
    fun sourcesCatalog(text: String): SourcesCatalog {
        val o = obj(text)
        val features = strings(o["features"])
        return SourcesCatalog(
            serial = o.long("serial"),
            offline = o.bool("offline"),
            importer = o.long("importer").toInt(),
            models = o["models"]?.arrayOrNull()?.mapNotNull { e ->
                val m = e.objOrNull() ?: return@mapNotNull null
                CatalogModel(
                    id = m.str("id") ?: return@mapNotNull null,
                    name = m.str("name") ?: m.str("id") ?: "",
                    kind = m.str("kind") ?: "",
                    version = m.long("version"),
                    installed = m.bool("installed"),
                    installedVersion = (m["installed_version"] as? JsonPrimitive)?.longOrNull,
                    updateAvailable = m.bool("update_available"),
                    retired = m.bool("retired"),
                    publisher = m.str("publisher") ?: "",
                    sizeBytes = m.long("size_bytes"),
                    importerMin = m.long("importer_min").toInt().coerceAtLeast(1),
                    license = m.str("license"),
                    json = m.toString(),
                    updateBytes = (m["update_bytes"] as? JsonPrimitive)?.longOrNull,
                    requires = strings(m["requires"]),
                    missingFeatures = strings(m["missing_features"]),
                    reconvert = m.bool("reconvert"),
                    reconvertBytes = (m["reconvert_bytes"] as? JsonPrimitive)?.longOrNull,
                )
            } ?: emptyList(),
            json = text,
            features = features,
        )
    }

    private fun strings(e: JsonElement?): List<String> =
        e?.arrayOrNull()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

    /** A licence answer's text: `null` when the source publishes none. */
    fun licenseText(text: String): String? = obj(text).str("text")

    fun fileBytes(text: String): ByteArray {
        val o = obj(text)
        o.str("text")?.let { return it.encodeToByteArray() }
        val data = o.str("data") ?: throw CavsMeshException("MESH-E-INTERNAL", "a file without its contents")
        return Base64.decode(data)
    }

    fun deviceInfo(text: String): DeviceInfo {
        val o = obj(text)
        val cpu = o["cpu"]?.objOrNull()
        val memory = o["memory"]?.objOrNull()
        return DeviceInfo(
            version = o.str("version") ?: "",
            engines = o["engines"]?.arrayOrNull()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
            cpu = CpuInfo(
                arch = cpu?.str("arch") ?: "",
                cores = cpu?.long("cores")?.toInt() ?: 0,
                features = cpu?.get("features")?.arrayOrNull()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
            ),
            gpus = o["gpus"]?.arrayOrNull()?.mapNotNull { g ->
                val go = g.objOrNull() ?: return@mapNotNull null
                GpuInfo(go.str("name") ?: "", go.str("backend") ?: "", go.long("memory"))
            } ?: emptyList(),
            memory = MemoryInfo(memory?.long("total") ?: 0, memory?.long("available") ?: 0),
            rawJson = text,
            importer = o.long("importer").toInt(),
            features = strings(o["features"]),
        )
    }

    fun transcript(text: String): Transcript {
        val o = obj(text)
        fun timed(key: String) = o[key]?.arrayOrNull()?.mapNotNull { s ->
            val so = s.objOrNull() ?: return@mapNotNull null
            Segment(so.long("start_ms"), so.long("end_ms"), so.str("text") ?: "")
        } ?: emptyList()
        return Transcript(text = o.str("text") ?: "", segments = timed("segments"), words = timed("words"))
    }

    fun speech(text: String): Speech {
        val o = obj(text)
        val audio = o["audio"]?.objOrNull()
        return Speech(
            wav = audio?.str("data")?.let { Base64.decode(it) } ?: ByteArray(0),
            sampleRate = audio?.long("sample_rate")?.toInt() ?: 0,
            voices = o["voices"]?.arrayOrNull()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
        )
    }

    fun mask(text: String): Mask {
        val m = obj(text)["mask"]?.objOrNull()
            ?: throw CavsMeshException("MESH-E-INTERNAL", "a segmentation answer with no mask")
        return Mask(
            width = m.long("width").toInt(),
            height = m.long("height").toInt(),
            alpha = m.str("data")?.let { Base64.decode(it) } ?: ByteArray(0),
            coverage = (obj(text)["coverage"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: 0f,
        )
    }

    /**
     * `cpu`, `metal`, `vulkan`…: the runtime may describe the device whole
     * (`gpu (Apple M5 Pro, Metal)`, `cpu (neon+dotprod, 6 threads)`).
     */
    fun shortDevice(d: String?): String {
        if (d.isNullOrBlank()) return ""
        val s = d.trim()
        if (!s.contains('(')) return s.lowercase()
        if (s.startsWith("cpu")) return "cpu"
        val backend = s.substringAfterLast(',', "").substringBefore(')').trim()
        return backend.lowercase().ifEmpty { s.substringBefore(' ').lowercase() }
    }

    // ---- helpers ----

    private fun strings(v: List<String>) = JsonArray(v.map { JsonPrimitive(it) })

    private inline fun parseOr(text: String, fallback: () -> JsonElement): JsonElement =
        runCatching { json.parseToJsonElement(text) }.getOrElse { fallback() }

    private fun obj(text: String): JsonObject =
        runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse {
            throw CavsMeshException("MESH-E-INTERNAL", "the runtime answered with something not JSON: ${text.take(200)}")
        }

    private fun JsonElement.objOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.arrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.long(k: String): Long = (this[k] as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() } ?: 0L
    private fun JsonObject.double(k: String): Double = (this[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
}
