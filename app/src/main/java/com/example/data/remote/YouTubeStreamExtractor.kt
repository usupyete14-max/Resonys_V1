package com.example.data.remote

import android.util.Log
import com.example.model.ArtistItemModel
import com.example.model.SearchFilter
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UserFriendlyStreamException(
    message: String,
    val originalExceptionClass: String,
    cause: Throwable? = null,
    val isBotBlocked: Boolean = false
) : Exception(message, cause)

/**
 * Implementasi hibrida StreamExtractor, Beranda/Trending Musik Indonesia, dan pencarian 3 mode
 * (Music, YouTube, Spotify-curated): mencoba InnerTubeX terlebih dahulu lalu fallback otomatis
 * ke NewPipeExtractor. Semua kegagalan dicatat ke Logcat dengan tag "StreamExtractor".
 */
class YouTubeStreamExtractor : StreamExtractor {
    override val providerName: String = "YouTube (InnerTubeX + NewPipeExtractor)"

    override fun canHandle(track: Track): Boolean {
        if (track.source != TrackSource.STREAM) return false
        val uri = track.mediaUri
        return uri.contains("youtube.com", ignoreCase = true) ||
            uri.contains("youtu.be", ignoreCase = true) ||
            uri.contains("music.youtube.com", ignoreCase = true)
    }

    override suspend fun extractStream(
        track: Track,
        skipInnerTubeX: Boolean
    ): Result<ExtractedStream> = withContext(Dispatchers.IO) {
        val url = track.mediaUri
        val videoId = extractVideoId(url)

        // 1. Mesin utama: InnerTubeX (kecuali diminta beralih ke NewPipe saat pemulihan HTTP 403)
        if (!skipInnerTubeX && !videoId.isNullOrBlank()) {
            val itxResult = InnerTubeXClient.extractAudioStream(
                videoId = videoId,
                trackTitle = track.title,
                originalUrl = url
            )
            if (itxResult.isSuccess) {
                return@withContext itxResult
            }
            val itxError = itxResult.exceptionOrNull()
            if (isSignInConfirmNotBotException(itxError)) {
                return@withContext Result.failure(
                    mapToFriendlyException(
                        error = itxError ?: IllegalStateException(BOT_BLOCKED_MESSAGE),
                        fallback = BOT_BLOCKED_MESSAGE
                    )
                )
            }
            Log.w(
                TAG,
                "InnerTubeX gagal untuk '${track.title}', beralih ke fallback NewPipeExtractor."
            )
        } else if (skipInnerTubeX) {
            Log.i(TAG, "Pemulihan stream: melewati InnerTubeX, mencoba NewPipeExtractor untuk '${track.title}'.")
        }

        // 2. Fallback: NewPipeExtractor
        try {
            NewPipeManager.ensureInitialized()
            val streamInfo = StreamInfo.getInfo(ServiceList.YouTube, url)
            val audioStreams = streamInfo.audioStreams
                .filter { !it.content.isNullOrBlank() }

            if (audioStreams.isEmpty()) {
                val emptyError = IllegalStateException("Stream audio tidak tersedia untuk lagu \"${track.title}\".")
                Log.e(
                    TAG,
                    "Gagal ekstrak URL: $url | Judul: ${track.title} | Exception: ${emptyError::class.java.simpleName} | Pesan: ${emptyError.message}",
                    emptyError
                )
                return@withContext Result.failure(
                    UserFriendlyStreamException(
                        message = "Stream audio tidak tersedia (${emptyError::class.java.simpleName}).",
                        originalExceptionClass = emptyError::class.java.simpleName,
                        cause = emptyError
                    )
                )
            }

            val bestStream = selectBestAudioStream(audioStreams)
                ?: throw IllegalStateException("Format audio yang kompatibel tidak ditemukan.")

            val rawUrl = bestStream.content
                ?: throw IllegalStateException("Tautan audio kosong.")

            val resolvedMime = bestStream.format?.mimeType
            Log.i(
                TAG,
                "NewPipe ekstrak sukses | Judul: ${track.title} | format=${bestStream.format?.name} | bitrate=${bestStream.averageBitrate} | mime=$resolvedMime"
            )
            Result.success(
                ExtractedStream(
                    streamUrl = rawUrl,
                    mimeType = resolvedMime,
                    headers = mapOf("User-Agent" to NewPipeOkHttpDownloader.DEFAULT_USER_AGENT),
                    expiresAtMs = System.currentTimeMillis() + (4 * 60 * 60 * 1000L),
                    engineName = "NewPipeExtractor"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            if (isSignInConfirmNotBotException(e)) {
                Log.w(
                    TAG,
                    "Akses YouTube dibatasi (SignInConfirmNotBot) | URL: $url | Judul: ${track.title} | Pesan: ${e.message}"
                )
            } else {
                Log.e(
                    TAG,
                    "Gagal ekstrak URL: $url | Judul: ${track.title} | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                    e
                )
            }
            Result.failure(
                mapToFriendlyException(
                    error = e,
                    fallback = "Gagal ekstrak audio"
                )
            )
        }
    }

    suspend fun getTrendingMusicIndonesia(limit: Int = 25): Result<List<Track>> = withContext(Dispatchers.IO) {
        // 1. Mesin utama: InnerTubeX Charts Indonesia & Home feed
        val itxResult = InnerTubeXClient.getHomeAndTrending(limit = limit)
        if (itxResult.isSuccess && !itxResult.getOrNull().isNullOrEmpty()) {
            return@withContext itxResult
        }
        Log.w(TAG, "InnerTubeX beranda/charts kosong, beralih ke fallback NewPipeExtractor.")

        try {
            NewPipeManager.ensureInitialized()
            val service = ServiceList.YouTube
            var lastError: Throwable? = itxResult.exceptionOrNull()

            // 1. Coba Kiosk Trending Musik bila tersedia (lewati kiosk 'Trending' lama yang sudah diubah YouTube)
            val kioskTracks = try {
                val kioskList = service.kioskList
                val availableIds = kioskList.availableKiosks.toList()
                val preferredOrder = buildList {
                    availableIds.firstOrNull { it.equals("trending_music", ignoreCase = true) }?.let(::add)
                    availableIds.filter {
                        it.contains("music", ignoreCase = true) && !it.equals("trending_music", ignoreCase = true)
                    }.forEach(::add)
                }.distinct()

                var found: List<Track> = emptyList()
                for (kioskId in preferredOrder) {
                    try {
                        val extractor = kioskList.getExtractorById(kioskId, null)
                        extractor.fetchPage()
                        val items = extractor.initialPage.items.filterIsInstance<StreamInfoItem>()
                        val mapped = mapStreamItemsToTracks(
                            items = items,
                            limit = limit,
                            albumLabel = "Trending YouTube Music",
                            genreLabel = "Trending",
                            minDurationSec = 45L
                        )
                        if (mapped.size >= 5) {
                            found = mapped
                            break
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        lastError = e
                        Log.w(
                            TAG,
                            "Kiosk trending '$kioskId' tidak tersedia (${e::class.java.simpleName}): ${e.message}"
                        )
                    }
                }
                found
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                Log.w(
                    TAG,
                    "Daftar kiosk trending dilewati (${e::class.java.simpleName}): ${e.message}"
                )
                emptyList()
            }

            if (kioskTracks.isNotEmpty()) {
                return@withContext Result.success(kioskTracks)
            }

            // 2. Fallback: pencarian lagu populer Indonesia terbaru di kategori MUSIC_SONGS
            val fallbackQueries = listOf(
                "lagu indonesia terpopuler hits",
                "top hits indonesia"
            )
            val collected = LinkedHashMap<String, Track>()
            for (q in fallbackQueries) {
                if (collected.size >= limit) break
                try {
                    val fetched = searchInternal(
                        query = q,
                        contentFilter = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                        limit = limit,
                        albumLabel = "Trending YouTube Music",
                        genreLabel = "Trending",
                        minDurationSec = 45L
                    )
                    fetched.forEach { track -> collected.putIfAbsent(track.id, track) }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastError = e
                    Log.e(
                        TAG,
                        "Gagal fallback trending query='$q' | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                        e
                    )
                }
            }

            if (collected.isNotEmpty()) {
                return@withContext Result.success(collected.values.take(limit))
            }

            // 3. Fallback terakhir bila MUSIC_SONGS kosong
            val finalResults = searchInternal(
                query = "lagu indonesia terpopuler",
                contentFilter = YoutubeSearchQueryHandlerFactory.VIDEOS,
                limit = limit,
                albumLabel = "Trending Indonesia",
                genreLabel = "Trending",
                minDurationSec = 60L
            )
            if (finalResults.isEmpty() && lastError != null) {
                Result.failure(mapToFriendlyException(lastError, "Gagal memuat lagu populer Indonesia"))
            } else {
                Result.success(finalResults)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(
                TAG,
                "Gagal memuat Trending Musik Indonesia | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                e
            )
            Result.failure(mapToFriendlyException(e, fallback = "Gagal memuat lagu populer"))
        }
    }

    suspend fun searchByFilter(
        query: String,
        filter: SearchFilter,
        limit: Int = 20
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        // 1. Mesin utama: InnerTubeX search
        val itxSearch = InnerTubeXClient.searchByFilter(query = trimmed, filter = filter, limit = limit)
        if (itxSearch.isSuccess) {
            val found = itxSearch.getOrNull().orEmpty()
            if (found.isNotEmpty()) {
                val finalTracks = if (filter == SearchFilter.SPOTIFY) {
                    rankSpotifyCuratedTracks(found)
                } else {
                    found
                }
                return@withContext Result.success(finalTracks)
            }
        }
        Log.w(TAG, "InnerTubeX search kosong untuk '$trimmed' (${filter.label}), fallback ke NewPipeExtractor.")

        try {
            NewPipeManager.ensureInitialized()
            when (filter) {
                SearchFilter.MUSIC -> {
                    var musicError: Exception? = null
                    val musicResults = try {
                        searchInternal(
                            query = trimmed,
                            contentFilter = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                            limit = limit,
                            albumLabel = "YouTube Music",
                            genreLabel = "Music",
                            minDurationSec = 25L
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        musicError = e
                        Log.e(
                            TAG,
                            "Gagal cari MUSIC_SONGS query='$trimmed' | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                            e
                        )
                        emptyList()
                    }

                    if (musicResults.isNotEmpty()) {
                        Result.success(musicResults)
                    } else {
                        val fallback = searchInternal(
                            query = trimmed,
                            contentFilter = YoutubeSearchQueryHandlerFactory.VIDEOS,
                            limit = limit,
                            albumLabel = "YouTube Music",
                            genreLabel = "Music",
                            minDurationSec = 25L
                        )
                        if (fallback.isEmpty() && musicError != null) {
                            Result.failure(mapToFriendlyException(musicError, "Pencarian Music gagal"))
                        } else {
                            Result.success(fallback)
                        }
                    }
                }

                SearchFilter.YOUTUBE -> {
                    val results = searchInternal(
                        query = trimmed,
                        contentFilter = YoutubeSearchQueryHandlerFactory.VIDEOS,
                        limit = limit,
                        albumLabel = "YouTube",
                        genreLabel = "YouTube",
                        minDurationSec = 15L
                    )
                    Result.success(results)
                }

                SearchFilter.SPOTIFY -> {
                    var curatedError: Exception? = null
                    val curatedSongs = try {
                        val raw = searchInternal(
                            query = trimmed,
                            contentFilter = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                            limit = limit,
                            albumLabel = "Kurasi Spotify",
                            genreLabel = "Spotify",
                            minDurationSec = 45L
                        )
                        rankSpotifyCuratedTracks(raw)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        curatedError = e
                        Log.e(
                            TAG,
                            "Gagal cari kurasi Spotify query='$trimmed' | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                            e
                        )
                        emptyList()
                    }

                    if (curatedSongs.isNotEmpty()) {
                        Result.success(curatedSongs)
                    } else {
                        val audioQuery = if (
                            trimmed.contains("audio", ignoreCase = true) ||
                            trimmed.contains("playlist", ignoreCase = true)
                        ) {
                            trimmed
                        } else {
                            "$trimmed official audio"
                        }
                        val fallback = searchInternal(
                            query = audioQuery,
                            contentFilter = YoutubeSearchQueryHandlerFactory.VIDEOS,
                            limit = limit,
                            albumLabel = "Kurasi Spotify",
                            genreLabel = "Spotify",
                            minDurationSec = 45L
                        )
                        if (fallback.isEmpty() && curatedError != null) {
                            Result.failure(mapToFriendlyException(curatedError, "Pencarian Spotify gagal"))
                        } else {
                            Result.success(rankSpotifyCuratedTracks(fallback))
                        }
                    }
                }

                SearchFilter.ARTIST -> {
                    val results = searchInternal(
                        query = trimmed,
                        contentFilter = YoutubeSearchQueryHandlerFactory.MUSIC_SONGS,
                        limit = limit,
                        albumLabel = "Artis YouTube Music",
                        genreLabel = "Artis",
                        minDurationSec = 25L
                    )
                    Result.success(results)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(
                TAG,
                "Gagal pencarian online filter=${filter.label} query='$trimmed' | Exception: ${e::class.java.name} | Pesan: ${e.message}",
                e
            )
            Result.failure(mapToFriendlyException(e, fallback = "Pencarian ${filter.label} gagal"))
        }
    }

    suspend fun searchArtists(
        query: String,
        limit: Int = 20
    ): Result<List<ArtistItemModel>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        val itxResult = InnerTubeXClient.searchArtists(trimmed, limit = limit)
        if (itxResult.isSuccess && !itxResult.getOrNull().isNullOrEmpty()) {
            return@withContext itxResult
        }
        Log.w(TAG, "InnerTubeX searchArtists kosong untuk '$trimmed', fallback ke NewPipeExtractor.")

        try {
            NewPipeManager.ensureInitialized()
            val service = ServiceList.YouTube
            val filtersToTry = listOf(
                YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS,
                YoutubeSearchQueryHandlerFactory.CHANNELS
            )
            var lastErr: Exception? = null
            for (contentFilter in filtersToTry) {
                try {
                    val handler = service.searchQHFactory.fromQuery(
                        trimmed,
                        listOf(contentFilter),
                        ""
                    )
                    val info = SearchInfo.getInfo(service, handler)
                    val channels = info.relatedItems
                        .filterIsInstance<ChannelInfoItem>()
                        .filter { !it.url.isNullOrBlank() && !it.name.isNullOrBlank() }
                        .distinctBy { it.url }
                        .take(limit)
                    if (channels.isNotEmpty()) {
                        val mapped = channels.map { ch ->
                            val subText = when {
                                ch.subscriberCount > 0L -> formatSubscriberCount(ch.subscriberCount)
                                !ch.description.isNullOrBlank() -> ch.description.trim().take(48)
                                else -> "Artis YouTube Music"
                            }
                            ArtistItemModel(
                                id = extractChannelId(ch.url) ?: ch.url,
                                name = ch.name.trim().removeSuffix(" - Topic"),
                                subtitle = subText,
                                artworkUri = ch.thumbnails.maxByOrNull { it.height * it.width }?.url
                            )
                        }
                        return@withContext Result.success(mapped)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    lastErr = e
                    Log.w(TAG, "Fallback searchArtists filter=$contentFilter gagal: ${e.message}")
                }
            }
            if (lastErr != null) {
                Result.failure(mapToFriendlyException(lastErr, "Pencarian Artis gagal"))
            } else {
                Result.success(emptyList())
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(mapToFriendlyException(e, "Pencarian Artis gagal"))
        }
    }

    suspend fun getArtistTopTracks(
        artist: ArtistItemModel,
        limit: Int = 25
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        if (artist.id.startsWith("UC") || artist.id.startsWith("MPLA")) {
            val itxPage = InnerTubeXClient.getArtistTopTracks(
                artistId = artist.id,
                artistName = artist.name,
                limit = limit
            )
            if (itxPage.isSuccess && !itxPage.getOrNull().isNullOrEmpty()) {
                return@withContext itxPage
            }
        }
        // Fallback: cari lagu populer berdasarkan nama artis
        searchByFilter(query = artist.name, filter = SearchFilter.MUSIC, limit = limit)
    }

    private fun extractChannelId(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return Regex("""channel/(UC[a-zA-Z0-9_-]+)""").find(url)?.groupValues?.getOrNull(1)
    }

    private fun formatSubscriberCount(count: Long): String {
        return when {
            count >= 1_000_000L -> String.format(java.util.Locale("id", "ID"), "%.1f jt subscriber", count / 1_000_000.0)
            count >= 1_000L -> String.format(java.util.Locale("id", "ID"), "%.0f rb subscriber", count / 1_000.0)
            else -> "$count subscriber"
        }
    }

    private fun searchInternal(
        query: String,
        contentFilter: String,
        limit: Int,
        albumLabel: String,
        genreLabel: String,
        minDurationSec: Long
    ): List<Track> {
        val service = ServiceList.YouTube
        val handler = service.searchQHFactory.fromQuery(
            query,
            listOf(contentFilter),
            ""
        )
        val info = SearchInfo.getInfo(service, handler)
        val items = info.relatedItems.filterIsInstance<StreamInfoItem>()
        return mapStreamItemsToTracks(
            items = items,
            limit = limit,
            albumLabel = albumLabel,
            genreLabel = genreLabel,
            minDurationSec = minDurationSec
        )
    }

    private fun mapStreamItemsToTracks(
        items: List<StreamInfoItem>,
        limit: Int,
        albumLabel: String,
        genreLabel: String,
        minDurationSec: Long
    ): List<Track> {
        return items
            .filter { item ->
                !item.url.isNullOrBlank() &&
                    !item.name.isNullOrBlank() &&
                    !item.isShortFormContent &&
                    item.duration >= minDurationSec
            }
            .distinctBy { normalizeToWatchUrl(it.url) }
            .take(limit)
            .map { item ->
                val videoUrl = normalizeToWatchUrl(item.url)
                val videoId = extractVideoId(videoUrl) ?: videoUrl.hashCode().toUInt().toString(16)
                val bestThumbnail = item.thumbnails
                    .maxByOrNull { it.height * it.width }
                    ?.url
                val uploader = item.uploaderName?.trim().orEmpty()
                    .removeSuffix(" - Topic")
                    .ifBlank { "Artis YouTube" }

                Track(
                    id = "yt_$videoId",
                    title = item.name.trim(),
                    artist = uploader,
                    album = albumLabel,
                    durationMs = if (item.duration > 0L) item.duration * 1000L else 0L,
                    mediaUri = videoUrl,
                    artworkUri = bestThumbnail,
                    source = TrackSource.STREAM,
                    genre = genreLabel
                )
            }
    }

    suspend fun enrichTrackDurations(tracks: List<Track>): List<Track> =
        InnerTubeXClient.enrichMissingDurations(tracks)

    private fun rankSpotifyCuratedTracks(tracks: List<Track>): List<Track> {
        return tracks.sortedByDescending { track ->
            val lower = track.title.lowercase()
            var score = 0
            if (lower.contains("official audio") || lower.contains("audio")) score += 3
            if (lower.contains("lyric")) score += 1
            if (lower.contains("live") || lower.contains("cover") || lower.contains("reaction")) score -= 3
            if (track.durationMs in 110_000L..360_000L) score += 2
            score
        }
    }

    private fun selectBestAudioStream(streams: List<AudioStream>): AudioStream? {
        val m4aStreams = streams.filter {
            it.format == MediaFormat.M4A || it.format == MediaFormat.MPEG_4
        }
        val opusStreams = streams.filter {
            it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.OPUS || it.format == MediaFormat.WEBMA
        }
        return m4aStreams.maxByOrNull { it.averageBitrate }
            ?: opusStreams.maxByOrNull { it.averageBitrate }
            ?: streams.maxByOrNull { it.averageBitrate }
    }

    private fun normalizeToWatchUrl(url: String): String {
        val id = extractVideoId(url) ?: return url
        return "https://www.youtube.com/watch?v=$id"
    }

    private fun extractVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})"""),
            Regex("""music\.youtube\.com/watch\?v=([a-zA-Z0-9_-]{11})""")
        )
        return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
    }

    private fun mapToFriendlyException(error: Throwable, fallback: String): UserFriendlyStreamException {
        if (error is UserFriendlyStreamException) return error
        if (isSignInConfirmNotBotException(error)) {
            return UserFriendlyStreamException(
                message = BOT_BLOCKED_MESSAGE,
                originalExceptionClass = "SignInConfirmNotBotException",
                cause = error,
                isBotBlocked = true
            )
        }
        val className = error::class.java.simpleName.ifBlank { error::class.java.name }
        val message = when (error) {
            is UnknownHostException -> "Tidak ada koneksi internet ($className)."
            is SocketTimeoutException -> "Koneksi waktu habis ($className)."
            is ReCaptchaException -> "Dibatasi sementara oleh YouTube ($className)."
            is IOException -> "Gagal terhubung ke server ($className)."
            is ExtractionException -> "Gagal ekstrak stream ($className)."
            else -> "$fallback ($className)."
        }
        return UserFriendlyStreamException(message, className, error)
    }

    companion object {
        const val TAG = "StreamExtractor"
        const val BOT_BLOCKED_MESSAGE = "YouTube sedang membatasi akses, coba lagi nanti atau ganti jaringan"

        fun isSignInConfirmNotBotException(error: Throwable?): Boolean {
            if (InnerTubeXClient.isBotBlockedError(error)) return true
            var current: Throwable? = error
            val visited = mutableSetOf<Throwable>()
            while (current != null && visited.add(current)) {
                if (current is UserFriendlyStreamException && current.isBotBlocked) {
                    return true
                }
                val simpleName = current::class.java.simpleName
                val fullName = current::class.java.name
                val msg = current.message.orEmpty()
                if (simpleName.equals("SignInConfirmNotBotException", ignoreCase = true) ||
                    fullName.endsWith(".SignInConfirmNotBotException", ignoreCase = true) ||
                    msg.contains("not a bot", ignoreCase = true) ||
                    msg.contains("LOGIN_REQUIRED", ignoreCase = true)
                ) {
                    return true
                }
                current = current.cause
            }
            return false
        }
    }
}
