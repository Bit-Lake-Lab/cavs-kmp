package com.bitlakelab.cavs.models

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CatalogTest {
    private val sample = """
        {
          "schema": 1,
          "source": "https://models.example/r/gallery",
          "models": [{
            "id": "gemma-4-e4b-it",
            "displayName": "Gemma 4 E4B",
            "description": "...",
            "model": "gemma-4-e4b-it@latest",
            "bytes": 0,
            "minRamGb": 12,
            "tasks": ["llm_chat", "llm_prompt_lab", "llm_agent_chat", "llm_ask_image", "llm_ask_audio"],
            "capabilities": ["text", "image", "audio", "tools", "thinking"],
            "defaults": {"topK": 64, "topP": 0.95, "temperature": 1.0, "maxTokens": 4000,
                         "maxContext": 32000, "devices": ["gpu", "cpu"]},
            "license": {"id": "gemma", "url": "https://ai.google.dev/gemma/terms", "mustAccept": true},
            "origin": {"repo": "google/gemma-4-E4B-it", "revision": "abc"},
            "somethingNew": {"ignored": true}
          }, {
            "id": "functiongemma-270m",
            "model": "functiongemma-270m-it@v1",
            "bytes": 300000000,
            "tasks": ["llm_mobile_actions", "llm_tiny_garden"],
            "capabilities": ["text", "tools"]
          }]
        }
    """.trimIndent()

    @Test
    fun parsesTheContractsExample() {
        val c = ModelCatalog.parse(sample)
        assertEquals(1, c.schema)
        assertEquals("https://models.example/r/gallery", c.source)
        val g = assertNotNull(c.entry("gemma-4-e4b-it"))
        assertEquals("Gemma 4 E4B", g.displayName)
        assertEquals(12.0, g.minRamGb)
        assertEquals(64, g.defaults.topK)
        assertEquals(0.95, g.defaults.topP)
        assertEquals(listOf("gpu", "cpu"), g.defaults.devices)
        assertTrue(g.license!!.mustAccept)
        assertEquals("google/gemma-4-E4B-it", g.origin!!.repo)
        assertTrue(g.can(Capabilities.THINKING))
        val f = assertNotNull(c.entry("functiongemma-270m"))
        assertEquals("functiongemma-270m", f.displayName, "the id stands in for a missing name")
        assertNull(f.minRamGb)
        assertEquals(listOf("functiongemma-270m"), c.forTask(Tasks.LLM_TINY_GARDEN).map { it.id })
        assertEquals(c, ModelCatalog.parse(c.encode()), "a catalog survives a round trip")
    }

    @Test
    fun deviceFit() {
        val c = ModelCatalog.parse(sample)
        val gemma = c.entry("gemma-4-e4b-it")!!
        val gib = 1L shl 30
        // A 12 GB phone reports about 11.2 GiB.
        assertTrue(DeviceFit.check(gemma, 11L * gib + gib / 5).fits)
        val small = DeviceFit.check(gemma, 8L * gib)
        assertFalse(small.fits)
        assertTrue(small.reason!!.contains("12 GB"), small.reason)
        val unknown = DeviceFit.check(gemma, 0)
        assertTrue(unknown.fits)
        assertNotNull(unknown.reason)
        // No minimum: the download size, with room for the runtime.
        val fg = c.entry("functiongemma-270m")!!
        assertTrue(DeviceFit.check(fg, 2L * gib).fits)
        assertFalse(DeviceFit.check(fg, 200_000_000).fits)
        val none = CatalogEntry(id = "x", model = "x@v1")
        assertTrue(DeviceFit.check(none, 1).fits)
    }

    @Test
    fun fetchesAndFallsBack() = runTest {
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/catalog.json" -> respond(sample)
                else -> respond("nope", HttpStatusCode.NotFound)
            }
        }
        val client = CatalogClient(HttpClient(engine))
        val fetched = client.fetch("https://example.test/catalog.json")
        assertEquals(2, fetched.models.size)
        val shipped = ModelCatalog(source = "shipped")
        assertSame(shipped, client.refresh(shipped, "https://example.test/missing.json"))
        assertEquals(2, client.refresh(shipped, "https://example.test/catalog.json").models.size)
    }
}
