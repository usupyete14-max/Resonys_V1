package com.example.model

import androidx.annotation.DrawableRes

enum class TrackSource(val labelId: String) {
    LOCAL("Lokal"),
    STREAM("Online")
}

enum class SearchFilter(val label: String, val subtitle: String, val placeholder: String) {
    MUSIC(
        label = "Music",
        subtitle = "Lagu audio resmi dari YouTube Music",
        placeholder = "Cari judul lagu atau artis di Music..."
    ),
    YOUTUBE(
        label = "YouTube",
        subtitle = "Video musik, live session, cover & remix",
        placeholder = "Cari video, cover, atau live di YouTube..."
    ),
    SPOTIFY(
        label = "Spotify",
        subtitle = "Kurasi gaya Spotify • diputar via YouTube",
        placeholder = "Cari hits, playlist mood, atau artis..."
    ),
    ARTIST(
        label = "Artis",
        subtitle = "Profil artis & lagu populer dari YouTube Music",
        placeholder = "Cari nama artis favoritmu..."
    )
}

data class ArtistItemModel(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val artworkUri: String? = null
)

data class SearchTabState(
    val lastQuery: String = "",
    val results: List<Track> = emptyList(),
    val artistResults: List<ArtistItemModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

val SpotifyCuratedTopics = listOf(
    "Top Hits Indonesia",
    "Indo Pop Santai",
    "Viral TikTok Indonesia",
    "Akustik Malam",
    "Galau Indonesia",
    "Global Top 50"
)

enum class AppThemeMode(val displayName: String, val subtitle: String) {
    LIGHT_CLEAN("Putih Bersih", "Minimalis cerah dan lapang"),
    DARK_GLASS("Gelap", "Glassmorphism malam modern"),
    SPOTIFY("Spotify", "Arang pekat aksen hijau")
}

enum class AppSurfaceStyle(val displayName: String, val subtitle: String) {
    FLAT("Flat (Ringan)", "Warna solid tanpa efek kaca & bayangan"),
    LIQUID_GLASS("Liquid Glass", "Kaca tembus pandang, kilau & kedalaman")
}

enum class GlassIntensity(val displayName: String, val subtitle: String) {
    SOFT_TRANSLUCENT("Transparan Halus", "Kaca tembus pandang & ringan"),
    FROSTED_SOLID("Buram Pekat", "Kontras lebih tajam & solid")
}

enum class RepeatModeState {
    OFF, ALL, ONE
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mediaUri: String,
    val artworkUri: String? = null,
    @param:DrawableRes val localArtworkRes: Int? = null,
    val source: TrackSource = TrackSource.STREAM,
    val sampleLrc: String? = null,
    val genre: String = "Musik"
) {
    val durationSeconds: Int
        get() = (durationMs / 1000L).toInt().coerceAtLeast(1)
}

data class LyricLine(
    val timeMs: Long,
    val text: String
)

sealed interface LyricsState {
    data object Idle : LyricsState
    data object Loading : LyricsState
    data class Synced(
        val lines: List<LyricLine>,
        val isFromOnlineApi: Boolean
    ) : LyricsState
    data class Plain(
        val text: String,
        val isFromOnlineApi: Boolean
    ) : LyricsState
    data class Instrumental(val message: String = "Trek ini adalah musik instrumental.") : LyricsState
    data class Empty(val message: String = "Lirik belum tersedia untuk lagu ini.") : LyricsState
}

data class PlaylistWithTracks(
    val id: Long,
    val name: String,
    val description: String,
    val createdAt: Long,
    val tracks: List<Track>
)

enum class DownloadStatus {
    NOT_DOWNLOADED,
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED
}

data class DownloadInfo(
    val trackId: String,
    val status: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    val progressPercent: Int = 0,
    val localFilePath: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playbackError: String? = null,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val isConnected: Boolean = false
)
