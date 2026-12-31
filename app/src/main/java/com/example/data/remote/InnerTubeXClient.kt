package com.example.data.remote

import android.util.Log
import com.example.model.ArtistItemModel
import com.example.model.SearchFilter as AppSearchFilter
import com.example.model.Track
import com.example.model.TrackSource
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeLocale
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.EpisodeItem
import com.metrolist.innertubex.pages.SearchFilter as InnerTubeSearchFilter
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import com.metrolist.innertubex.pages.artistPage
import com.metrolist.innertubex.pages.charts
import com.metrolist.innertubex.pages.home
import com.metrolist.innertubex.pages.searchPage
import com.metrolist.innertubex.pages.watchQueue
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Klien hibrida InnerTubeX (v0.14.0) untuk ekstraksi stream audio,
 * feed Beranda/Charts Indonesia, dan pencarian YouTube Music.
 * Dipakai sebagai mesin utama sebelum fallback ke NewPipeExtractor.
 */
object InnerTubeXClient {
    private const val TAG = YouTubeStreamExtractor.TAG
    private const val DEFAULT_EXPIRY_MS = 4 * 60 * 60 * 1000L
    private val resolvedDurationMsByVideoId = ConcurrentHashMap<String, Long>()

    private val logger = object : InnerTubeLogger {
        override fun log(event: InnerTubeLogEvent) {
            val detail = buildString {
                append("[InnerTubeX/${event.tag}] ${event.message}")
                event.mediaId?.let { append(" (id=$it)") }
            }
            when (event.level) {
                InnerTubeLogLevel.ERROR -> Log.e(TAG, detail)
                InnerTubeLogLevel.WARN -> Log.w(TAG, detail)
                else -> Unit
            }
        }
    }

    private val httpClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = true
            engine {
                config {
                    connectTimeout(12, TimeUnit.SECONDS)
                    readTimeout(20, TimeUnit.SECONDS)
                    callTimeout(25, TimeUnit.SECONDS)
                    followRedirects(true)
                }
            }
        }
    }

    private val innerTube: InnerTube by lazy {
        InnerTube(
            httpClient = httpClient,
            logger = logger
        ).apply {
            locale = YouTubeLocale(gl = "ID", hl = "id")
        }
    }

    private val cipherService: YouTubeCipherService by lazy {
        YouTubeCipherService(
            httpClient = httpClient,
            logger = logger
        )
    }

    private val ytConfigParser: YtConfigParserImpl by lazy {
        YtConfigParserImpl(
            httpClient = httpClient,
            innerTube = innerTube,
            logger = logger,
            cipherService = cipherService
        )
    }

    private val streamExtractor: InnerTubeExtractor by lazy {
        InnerTubeExtractor(
            configParser = ytConfigParser,
            cipherService = cipherService,
            innerTube = innerTube,
            logger = logger
        )
    }

    suspend fun extractAudioStream(
        videoId: String,
        trackTitle: String,
        originalUrl: String
    ): Result<ExtractedStream> = withContext(Dispatchers.IO) {
        try {
            val extracted = streamExtractor.extract(
                videoId,
                ContentHints(),
                emptySet(),
                AudioQuality.HIGH
            ) ?: run {
                val emptyError = IllegalStateException("InnerTubeX tidak menemukan stream untuk \"$trackTitle\".")
                Log.w(TAG, emptyError.message.orEmpty())
                return@withContext Result.failure(emptyError)
            }
            val audioUrl = extracted.audioUrl
            if (audioUrl.isBlank()) {
                val emptyError = IllegalStateException("InnerTubeX mengembalikan URL audio kosong untuk \"$trackTitle\".")
                Log.w(TAG, emptyError.message.orEmpty())
                return@withContext Result.failure(emptyError)
            }

            val headers = buildMap {
                extracted.headers.forEach { (k, v) ->
                    // Hindari header Range/Host/Content-Length statis agar ExoPlayer bebas mengatur byte range
                    if (k.isNotBlank() &&
                        !k.equals("Range", ignoreCase = true) &&
                        !k.equals("Host", ignoreCase = true) &&
                        !k.equals("Content-Length", ignoreCase = true)
                    ) {
                        put(k, v)
                    }
                }
                if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    put("User-Agent", NewPipeOkHttpDownloader.DEFAULT_USER_AGENT)
                }
            }

            val expiresAtMs = try {
                extracted.expiresAt?.toEpochMilliseconds()
            } catch (_: Throwable) {
                null
            } ?: (System.currentTimeMillis() + DEFAULT_EXPIRY_MS)

            val engineLabel = "InnerTubeX (${extracted.clientName})"
            Log.i(
                TAG,
                "InnerTubeX ekstrak sukses | Judul: $trackTitle | Client: ${extracted.clientName} | itag=${extracted.itag} | mime=${extracted.mimeType} | bounded=${extracted.requireBoundedRange} | chunk=${extracted.rangeChunkSizeBytes} | headers=${headers.keys.joinToString()}"
            )

            Result.success(
                ExtractedStream(
                    streamUrl = audioUrl,
                    mimeType = extracted.mimeType,
                    headers = headers,
                    expiresAtMs = expiresAtMs,
                    requireBoundedRange = extracted.requireBoundedRange,
                    rangeChunkSizeBytes = extracted.rangeChunkSizeBytes,
                    contentLengthBytes = extracted.contentLengthBytes,
                    engineName = engineLabel
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: StreamResolveException) {
            val diagSummary = e.diagnostics?.attempts
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { "${it.clientName}:${it.outcome}" }
            val botBlocked = isBotBlockedError(e)
            val logMsg = buildString {
                append("InnerTubeX gagal ekstrak URL: $originalUrl | Judul: $trackTitle | Reason: ${e.reason} | BotBlocked: $botBlocked | Pesan: ${e.message}")
                if (!diagSummary.isNullOrBlank()) {
                    append(" | Attempts: [$diagSummary]")
                }
            }
            Log.w(TAG, logMsg)
            if (botBlocked) {
                Result.failure(
                    UserFriendlyStreamException(
                        message = YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE,
                        originalExceptionClass = "SignInConfirmNotBotException",
                        cause = e,
                        isBotBlocked = true
                    )
                )
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            val botBlocked = isBotBlockedError(e)
            Log.w(
                TAG,
                "InnerTubeX gagal ekstrak URL: $originalUrl | Judul: $trackTitle | BotBlocked: $botBlocked | Exception: ${e::class.java.name} | Pesan: ${e.message}"
            )
            if (botBlocked) {
                Result.failure(
                    UserFriendlyStreamException(
                        message = YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE,
                        originalExceptionClass = "SignInConfirmNotBotException",
                        cause = e,
                        isBotBlocked = true
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun getHomeAndTrending(limit: Int = 25): Result<List<Track>> = withContext(Dispatchers.IO) {
        val collected = LinkedHashMap<String, Track>()
        var lastError: Throwable? = null

        // 1. Tangga lagu Indonesia (Charts ID)
        try {
            val chartsPage = innerTube.charts("ID")
            chartsPage.sections.forEach { section ->
                section.items.forEach { item ->
                    val track = mapYtItemToTrack(
                        item = item,
                        defaultAlbum = section.title?.takeIf { it.isNotBlank() } ?: "Trending Indonesia",
                        genreLabel = "Trending"
                    )
                    if (track != null && collected.size < limit) {
                        collected.putIfAbsent(track.id, track)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "InnerTubeX charts('ID') gagal (${e::class.java.simpleName}): ${e.message}")
        }

        // 2. Lengkapi dari feed Beranda YouTube Music (Home) bila hasil masih sedikit
        if (collected.size < 10) {
            try {
                val homePage = innerTube.home()
                homePage.sections.forEach { section ->
                    section.items.forEach { item ->
                        val track = mapYtItemToTrack(
                            item = item,
                            defaultAlbum = section.title?.takeIf { it.isNotBlank() } ?: "Rekomendasi YouTube Music",
                            genreLabel = "Rekomendasi"
                        )
                        if (track != null && collected.size < limit) {
                            collected.putIfAbsent(track.id, track)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "InnerTubeX home() gagal (${e::class.java.simpleName}): ${e.message}")
            }
        }

        // 3. Fallback pencarian lagu Indonesia terpopuler di InnerTubeX
        if (collected.isEmpty()) {
            try {
                val searchPage = innerTube.searchPage(
                    query = "lagu indonesia terpopuler hits",
                    filter = InnerTubeSearchFilter.SONGS
                )
                val allItems = buildList {
                    addAll(searchPage.items)
                    searchPage.sections.forEach { addAll(it.items) }
                }
                allItems.forEach { item ->
                    val track = mapYtItemToTrack(
                        item = item,
                        defaultAlbum = "Trending YouTube Music",
                        genreLabel = "Trending"
                    )
                    if (track != null && collected.size < limit) {
                        collected.putIfAbsent(track.id, track)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "InnerTubeX fallback search trending gagal (${e::class.java.simpleName}): ${e.message}")
            }
        }

        if (collected.isNotEmpty()) {
            Result.success(collected.values.take(limit))
        } else {
            Result.failure(lastError ?: IllegalStateException("Feed InnerTubeX kosong."))
        }
    }

    suspend fun searchByFilter(
        query: String,
        filter: AppSearchFilter,
        limit: Int = 20
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        val (itxFilter, albumLabel, genreLabel) = when (filter) {
            AppSearchFilter.MUSIC -> Triple(InnerTubeSearchFilter.SONGS, "YouTube Music", "Music")
            AppSearchFilter.YOUTUBE -> Triple(InnerTubeSearchFilter.VIDEOS, "YouTube", "YouTube")
            AppSearchFilter.SPOTIFY -> Triple(InnerTubeSearchFilter.SONGS, "Kurasi Spotify", "Spotify")
            AppSearchFilter.ARTIST -> Triple(InnerTubeSearchFilter.SONGS, "Artis YouTube Music", "Artis")
        }

        try {
            val page = innerTube.searchPage(query = trimmed, filter = itxFilter)
            val rawItems = buildList {
                addAll(page.items)
                page.sections.forEach { addAll(it.items) }
            }
            val mapped = rawItems
                .mapNotNull { item ->
                    mapYtItemToTrack(
                        item = item,
                        defaultAlbum = albumLabel,
                        genreLabel = genreLabel
                    )
                }
                .distinctBy { it.id }
                .take(limit)

            if (mapped.isNotEmpty()) {
                Result.success(mapped)
            } else {
                Result.failure(IllegalStateException("InnerTubeX tidak menemukan hasil untuk '$trimmed'."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(
                TAG,
                "InnerTubeX search gagal filter=${filter.label} query='$trimmed' (${e::class.java.simpleName}): ${e.message}"
            )
            Result.failure(e)
        }
    }

    suspend fun searchArtists(
        query: String,
        limit: Int = 20
    ): Result<List<ArtistItemModel>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val page = innerTube.searchPage(query = trimmed, filter = InnerTubeSearchFilter.ARTISTS)
            val rawItems = buildList {
                addAll(page.items)
                page.sections.forEach { addAll(it.items) }
            }
            val mapped = rawItems
                .filterIsInstance<ArtistItem>()
                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                .distinctBy { it.id }
                .take(limit)
                .map { item ->
                    ArtistItemModel(
                        id = item.id,
                        name = item.title.trim(),
                        subtitle = item.subtitle?.trim().orEmpty().ifBlank { "Artis YouTube Music" },
                        artworkUri = item.thumbnail?.takeIf { it.isNotBlank() }
                    )
                }

            if (mapped.isNotEmpty()) {
                Result.success(mapped)
            } else {
                Result.failure(IllegalStateException("InnerTubeX tidak menemukan artis untuk '$trimmed'."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "InnerTubeX searchArtists gagal query='$trimmed' (${e::class.java.simpleName}): ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getArtistTopTracks(
        artistId: String,
        artistName: String,
        limit: Int = 25
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        if (artistId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ID artis kosong."))
        }
        try {
            val page = innerTube.artistPage(artistId)
                ?: return@withContext Result.failure(
                    IllegalStateException("Halaman artis '$artistName' tidak tersedia.")
                )
            val collected = LinkedHashMap<String, Track>()
            page.sections.forEach { section ->
                section.items.forEach { item ->
                    val track = mapYtItemToTrack(
                        item = item,
                        defaultAlbum = artistName.ifBlank { page.artist.title },
                        genreLabel = "Artis"
                    )
                    if (track != null && collected.size < limit) {
                        collected.putIfAbsent(track.id, track)
                    }
                }
            }
            if (collected.isNotEmpty()) {
                Result.success(collected.values.take(limit))
            } else {
                Result.failure(IllegalStateException("Daftar lagu artis '$artistName' kosong."))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "InnerTubeX artistPage gagal id='$artistId' (${e::class.java.simpleName}): ${e.message}")
            Result.failure(e)
        }
    }

    private fun mapYtItemToTrack(
        item: YTItem,
        defaultAlbum: String,
        genreLabel: String
    ): Track? {
        return when (item) {
            is SongItem -> {
                if (item.id.isBlank() || item.title.isBlank()) return null
                val durationSec = item.durationSeconds ?: 0
                val artistName = item.artists
                    .mapNotNull { it.name.takeIf(String::isNotBlank) }
                    .joinToString(", ")
                    .ifBlank { "Artis YouTube" }
                val albumName = item.album?.name?.takeIf { it.isNotBlank() } ?: defaultAlbum
                val cachedMs = resolvedDurationMsByVideoId[item.id] ?: 0L
                val rawMs = if (durationSec > 0) durationSec * 1000L else cachedMs
                if (rawMs > 0L) resolvedDurationMsByVideoId[item.id] = rawMs
                Track(
                    id = "yt_${item.id}",
                    title = item.title.trim(),
                    artist = artistName,
                    album = albumName,
                    durationMs = rawMs,
                    mediaUri = "https://www.youtube.com/watch?v=${item.id}",
                    artworkUri = item.thumbnail?.takeIf { it.isNotBlank() },
                    source = TrackSource.STREAM,
                    genre = genreLabel
                )
            }

            is EpisodeItem -> {
                if (item.id.isBlank() || item.title.isBlank()) return null
                val durationSec = item.durationSeconds ?: 0
                val artistName = item.author?.name?.takeIf { it.isNotBlank() } ?: "YouTube"
                val cachedMs = resolvedDurationMsByVideoId[item.id] ?: 0L
                val rawMs = if (durationSec > 0) durationSec * 1000L else cachedMs
                if (rawMs > 0L) resolvedDurationMsByVideoId[item.id] = rawMs
                Track(
                    id = "yt_${item.id}",
                    title = item.title.trim(),
                    artist = artistName,
                    album = defaultAlbum,
                    durationMs = rawMs,
                    mediaUri = "https://www.youtube.com/watch?v=${item.id}",
                    artworkUri = item.thumbnail?.takeIf { it.isNotBlank() },
                    source = TrackSource.STREAM,
                    genre = genreLabel
                )
            }

            else -> null
        }
    }

    /**
     * Memperkaya durasi asli untuk lagu dari Charts/Home yang tidak menyertakan durationSeconds.
     * Memanfaatkan endpoint watchQueue (ringan, tanpa dekripsi cipher) dengan batas konkurensi
     * dan menyimpan hasilnya di cache memori.
     */
    suspend fun enrichMissingDurations(tracks: List<Track>): List<Track> = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext tracks
        val missingIds = tracks
            .filter { it.durationMs <= 1_000L && it.id.startsWith("yt_") }
            .map { it.id.removePrefix("yt_") }
            .filter { it.isNotBlank() && !resolvedDurationMsByVideoId.containsKey(it) }
            .distinct()

        if (missingIds.isNotEmpty()) {
            val semaphore = Semaphore(4)
            coroutineScope {
                missingIds.map { videoId ->
                    async {
                        if (resolvedDurationMsByVideoId.containsKey(videoId)) return@async
                        semaphore.withPermit {
                            if (resolvedDurationMsByVideoId.containsKey(videoId)) return@withPermit
                            try {
                                val queue = innerTube.watchQueue(
                                    videoId,
                                    null,
                                    null
                                )
                                queue.items.items.forEach { song ->
                                    val sec = song.durationSeconds ?: 0
                                    if (sec > 1) {
                                        resolvedDurationMsByVideoId[song.id] = sec * 1000L
                                    }
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                // Biarkan kosong agar UI menyembunyikan teks durasi (bukan menampilkan 0:01)
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        tracks.map { track ->
            if (track.durationMs > 1_000L) {
                track
            } else {
                val vid = track.id.removePrefix("yt_")
                val resolved = resolvedDurationMsByVideoId[vid] ?: 0L
                if (resolved > 1_000L) track.copy(durationMs = resolved) else track
            }
        }
    }

    fun cacheKnownDuration(trackId: String, durationMs: Long) {
        if (trackId.startsWith("yt_") && durationMs > 1_000L) {
            resolvedDurationMsByVideoId[trackId.removePrefix("yt_")] = durationMs
        }
    }

    fun isBotBlockedError(error: Throwable?): Boolean {
        var current: Throwable? = error
        val visited = mutableSetOf<Throwable>()
        while (current != null && visited.add(current)) {
            if (current is UserFriendlyStreamException && current.isBotBlocked) return true
            if (current is StreamResolveException) {
                val hasBotAttempt = current.diagnostics?.attempts?.any { attempt ->
                    containsBotBlockSignal(attempt.outcome)
                } == true
                if (hasBotAttempt) return true
            }
            val name = current::class.java.simpleName
            val msg = current.message.orEmpty()
            if (name.contains("SignInConfirmNotBot", ignoreCase = true) ||
                containsBotBlockSignal(msg)
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private fun containsBotBlockSignal(text: String): Boolean {
        if (text.isBlank()) return false
        return text.contains("not a bot", ignoreCase = true) ||
            text.contains("SignInConfirmNotBot", ignoreCase = true) ||
            text.contains("confirm you're not a bot", ignoreCase = true) ||
            text.contains("LOGIN_REQUIRED", ignoreCase = true)
    }
}
