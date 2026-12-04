package ua.rienquunreve.svitlyk.data.provider

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

val ProviderJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

interface HttpFetcher {
    suspend fun get(
        url: String,
        accept: String = "application/json",
        maxBytes: Long = DEFAULT_MAX_BYTES,
    ): String

    companion object {
        const val USER_AGENT = "Svitlyk/1.0 (+https://rienquunreve.com)"
        const val DEFAULT_MAX_BYTES = 2L * 1024L * 1024L
        const val LARGE_MAX_BYTES = 8L * 1024L * 1024L
    }
}

/**
 * Polite OkHttp fetcher with transparent gzip, identifying User-Agent, safe response size cap,
 * and in-memory ETag / Last-Modified conditional GET caching (304 Not Modified).
 */
class OkHttpFetcher(
    private val client: OkHttpClient = defaultClient(),
) : HttpFetcher {

    private data class CacheEntry(
        val body: String,
        val etag: String?,
        val lastModified: String?,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    override suspend fun get(url: String, accept: String, maxBytes: Long): String = withContext(Dispatchers.IO) {
        val cached = cache[url]
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", HttpFetcher.USER_AGENT)
            .header("Accept", accept)

        if (cached != null) {
            cached.etag?.let { reqBuilder.header("If-None-Match", it) }
            cached.lastModified?.let { reqBuilder.header("If-Modified-Since", it) }
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 304 && cached != null) {
                    return@withContext cached.body
                }
                if (resp.code == 403 || resp.code == 429) {
                    throw ProviderException("HTTP ${resp.code} from source (rate-limited or blocked)", httpCode = resp.code)
                }
                if (!resp.isSuccessful) {
                    throw ProviderException("HTTP ${resp.code} from source", httpCode = resp.code)
                }
                val body = resp.body ?: throw ProviderException("Empty response body")
                val bytes = readBounded(body.byteStream(), maxBytes)
                val text = bytes.toString(Charsets.UTF_8)
                val etag = resp.header("ETag")
                val lastMod = resp.header("Last-Modified")
                if (etag != null || lastMod != null) {
                    cache[url] = CacheEntry(text, etag, lastMod)
                }
                text
            }
        } catch (e: ProviderException) {
            throw e
        } catch (e: IOException) {
            throw ProviderException("Network error: ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private fun readBounded(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) {
                throw ProviderException("Response exceeded safe limit of $maxBytes bytes")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
