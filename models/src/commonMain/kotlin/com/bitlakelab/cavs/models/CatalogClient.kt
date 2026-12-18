package com.bitlakelab.cavs.models

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

/**
 * Fetches a catalog from a URL. The [http] client defaults to the platform's engine
 * (OkHttp on Android, Java's HTTP client on the desktop, Darwin on iOS); [token], when set, is
 * sent as a bearer token.
 */
class CatalogClient(
    private val http: HttpClient = HttpClient(),
    private val token: String? = null,
) : AutoCloseable {

    /** The catalog at [url]; throws when it cannot be fetched or read. */
    suspend fun fetch(url: String): ModelCatalog {
        val response = http.get(url) {
            token?.let { header("Authorization", "Bearer $it") }
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw CatalogException("$url answered ${response.status.value}: ${body.take(200)}")
        }
        val catalog = ModelCatalog.parse(body)
        if (catalog.schema > ModelCatalog.SCHEMA) {
            throw CatalogException("$url has catalog schema ${catalog.schema}; this SDK reads ${ModelCatalog.SCHEMA}")
        }
        return catalog
    }

    /**
     * The catalog at [url], or [current] when it cannot be fetched: what an app that
     * ships a catalog and refreshes it on start does.
     */
    suspend fun refresh(current: ModelCatalog, url: String): ModelCatalog =
        try {
            fetch(url)
        } catch (e: CatalogException) {
            current
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            current
        }

    /** Close the HTTP client. */
    override fun close() = http.close()
}

/** A catalog that could not be fetched or read. */
class CatalogException(message: String) : RuntimeException(message)
