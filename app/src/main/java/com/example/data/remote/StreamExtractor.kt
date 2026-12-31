package com.example.data.remote

import com.example.model.Track
import java.util.concurrent.ConcurrentHashMap

data class ExtractedStream(
    val streamUrl: String,
    val mimeType: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtMs: Long? = null,
    val requireBoundedRange: Boolean = false,
    val rangeChunkSizeBytes: Long = 0L,
    val contentLengthBytes: Long? = null,
    val engineName: String = ""
)

/**
 * Registri thread-safe agar ExoPlayer di PlaybackService mengirim header HTTP
 * (User-Agent, Origin, Referer, Cookie, dll.) dan aturan range chunk yang sama persis
 * dengan yang diminta oleh URL stream hasil ekstraksi InnerTubeX/NewPipe.
 */
object StreamHeaderRegistry {
    private const val MAX_ENTRIES = 24
    private val store = ConcurrentHashMap<String, ExtractedStream>()
    private val insertionOrder = ArrayDeque<String>()

    fun register(stream: ExtractedStream) {
        val url = stream.streamUrl
        if (url.isBlank()) return
        synchronized(insertionOrder) {
            store[url] = stream
            insertionOrder.remove(url)
            insertionOrder.addLast(url)
            while (insertionOrder.size > MAX_ENTRIES) {
                val oldest = insertionOrder.removeFirstOrNull()
                if (oldest != null) store.remove(oldest)
            }
        }
    }

    fun get(url: String?): ExtractedStream? {
        if (url.isNullOrBlank()) return null
        store[url]?.let { return it }
        // Cocokkan berdasarkan host+path bila CDN melakukan redirect dengan query berubah
        val queryStart = url.indexOf('?')
        val prefix = if (queryStart > 0) url.substring(0, queryStart) else url
        return store.entries.firstOrNull { (key, _) ->
            key.startsWith(prefix) || url.startsWith(key.substringBefore('?'))
        }?.value
    }

    fun invalidate(url: String?) {
        if (url.isNullOrBlank()) return
        synchronized(insertionOrder) {
            store.remove(url)
            insertionOrder.remove(url)
        }
    }
}

/**
 * Antarmuka modular untuk penyedia streaming audio eksternal.
 * Implementasi baru (mis. API katalog publik, server pribadi, atau HLS)
 * dapat dipasang tanpa mengubah lapisan UI maupun Media3 PlaybackService.
 */
interface StreamExtractor {
    val providerName: String

    fun canHandle(track: Track): Boolean

    suspend fun extractStream(
        track: Track,
        skipInnerTubeX: Boolean = false
    ): Result<ExtractedStream>
}

class DefaultPassThroughStreamExtractor : StreamExtractor {
    override val providerName: String = "DefaultLocalOrDirect"

    override fun canHandle(track: Track): Boolean = track.mediaUri.isNotBlank()

    override suspend fun extractStream(
        track: Track,
        skipInnerTubeX: Boolean
    ): Result<ExtractedStream> {
        return Result.success(
            ExtractedStream(
                streamUrl = track.mediaUri,
                engineName = "Direct"
            )
        )
    }
}
