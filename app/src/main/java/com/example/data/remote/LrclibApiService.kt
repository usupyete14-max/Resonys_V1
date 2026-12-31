package com.example.data.remote

import com.example.model.LyricsState
import com.example.model.Track
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

class LrclibApiService {
    private val cache = ConcurrentHashMap<String, LyricsState>()

    private val client = HttpClient(Android) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    coerceInputValues = true
                }
            )
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 10_000
            connectTimeoutMillis = 6_000
            socketTimeoutMillis = 10_000
        }
        defaultRequest {
            header(HttpHeaders.UserAgent, "Resonys/1.0 (Android Music Player)")
            header(HttpHeaders.Accept, "application/json")
        }
    }

    suspend fun getLyrics(track: Track): LyricsState = withContext(Dispatchers.IO) {
        val cacheKey = "${track.artist.lowercase()}|${track.title.lowercase()}|${track.durationSeconds}"
        cache[cacheKey]?.let { return@withContext it }

        val cleanedTitle = cleanTrackTitle(track.title)
        val cleanedArtist = cleanArtistName(track.artist)

        // 1. Panggilan utama ke /api/get
        val exact = runCatching {
            val response = client.get("https://lrclib.net/api/get") {
                parameter("track_name", cleanedTitle)
                parameter("artist_name", cleanedArtist)
                if (track.album.isNotBlank() && track.source != com.example.model.TrackSource.STREAM) {
                    parameter("album_name", track.album)
                }
                if (track.durationMs > 0L) {
                    parameter("duration", track.durationSeconds)
                }
            }
            if (response.status == HttpStatusCode.OK) {
                response.body<LrclibResponse>()
            } else {
                null
            }
        }.getOrNull()

        mapResponseToState(exact)?.let { state ->
            cache[cacheKey] = state
            return@withContext state
        }

        // 2. Fallback pencarian ke /api/search bila kecocokan persis tidak ditemukan
        val fallback = runCatching {
            val response = client.get("https://lrclib.net/api/search") {
                parameter("track_name", cleanedTitle)
                parameter("artist_name", cleanedArtist)
            }
            if (response.status == HttpStatusCode.OK) {
                val results = response.body<List<LrclibResponse>>()
                results.firstOrNull { !it.syncedLyrics.isNullOrBlank() } ?: results.firstOrNull()
            } else {
                null
            }
        }.getOrNull()

        val finalState = mapResponseToState(fallback)
            ?: LyricsState.Empty("Lirik belum ditemukan di LRCLIB. Pastikan koneksi internet aktif atau coba lagu lain.")

        if (finalState !is LyricsState.Empty) {
            cache[cacheKey] = finalState
        }
        finalState
    }

    private fun cleanTrackTitle(raw: String): String {
        return raw
            .replace(Regex("""\s*[\(\[](?:official\s*(?:music\s*)?video|official\s*audio|lyric(?:s)?(?:\s*video)?|audio|mv|visualizer|hd|4k|live).*?[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(?:ft\.?|feat\.?)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { raw.trim() }
    }

    private fun cleanArtistName(raw: String): String {
        return raw
            .removeSuffix(" - Topic")
            .removeSuffix("VEVO")
            .trim()
            .ifBlank { raw.trim() }
    }

    private fun mapResponseToState(response: LrclibResponse?): LyricsState? {
        if (response == null) return null
        if (response.instrumental) return LyricsState.Instrumental()
        val synced = response.syncedLyrics
        if (!synced.isNullOrBlank()) {
            val lines = LrcParser.parse(synced)
            if (lines.isNotEmpty()) {
                return LyricsState.Synced(lines = lines, isFromOnlineApi = true)
            }
        }
        val plain = response.plainLyrics
        if (!plain.isNullOrBlank()) {
            return LyricsState.Plain(text = plain.trim(), isFromOnlineApi = true)
        }
        return null
    }
}
