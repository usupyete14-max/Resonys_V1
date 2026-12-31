package com.example.data.local

import com.example.data.download.DownloadHelper
import com.example.data.remote.DefaultPassThroughStreamExtractor
import com.example.data.remote.ExtractedStream
import com.example.data.remote.LrclibApiService
import com.example.data.remote.StreamExtractor
import com.example.data.remote.YouTubeStreamExtractor
import com.example.model.DownloadInfo
import com.example.model.DownloadStatus
import com.example.model.LyricsState
import com.example.model.PlaylistWithTracks
import com.example.model.SearchFilter
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Kontrak repositori musik untuk sumber online (YouTube / NewPipeExtractor),
 * unduhan offline (WorkManager + penyimpanan internal), musik lokal (MediaStore),
 * dan penyimpanan Room (Favorit, Riwayat, Playlist, Unduhan).
 */
interface MusicRepository {
    val localTracks: StateFlow<List<Track>>
    val favoriteIds: Flow<Set<String>>
    val favoriteTracks: Flow<List<Track>>
    val recentTracks: Flow<List<Track>>
    val playlists: Flow<List<PlaylistWithTracks>>
    val downloadsMap: Flow<Map<String, DownloadInfo>>
    val downloadedTracks: Flow<List<Track>>
    val downloadQueueItems: Flow<List<DownloadedTrackEntity>>

    suspend fun cleanupLegacyPreviewData()
    suspend fun cleanupOrphanedDownloads()
    suspend fun refreshLocalMusic(): Int
    suspend fun getTrendingMusicIndonesia(): Result<List<Track>>
    suspend fun enrichTrackDurations(tracks: List<Track>): List<Track>
    suspend fun searchOnline(query: String, filter: SearchFilter): Result<List<Track>>
    suspend fun searchArtists(query: String): Result<List<com.example.model.ArtistItemModel>>
    suspend fun getArtistTopTracks(artist: com.example.model.ArtistItemModel): Result<List<Track>>
    suspend fun resolveStream(track: Track, skipInnerTubeX: Boolean = false): Result<ExtractedStream>
    suspend fun getOfflinePlayableUri(trackId: String): String?
    suspend fun startDownload(track: Track)
    suspend fun cancelDownload(trackId: String)
    suspend fun dismissDownloadStatus(trackId: String)
    suspend fun deleteDownload(trackId: String)
    suspend fun fetchLyrics(track: Track): LyricsState
    suspend fun toggleFavorite(track: Track)
    suspend fun recordRecentPlay(track: Track)
    suspend fun clearHistory()
    suspend fun createPlaylist(name: String, description: String): Long
    suspend fun renamePlaylist(playlistId: Long, name: String, description: String)
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addTrackToPlaylist(playlistId: Long, track: Track)
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
}

class DefaultMusicRepository(
    private val dao: MusicDao,
    private val localScanner: LocalAudioScanner,
    private val lrclibApiService: LrclibApiService,
    private val downloadHelper: DownloadHelper,
    private val youTubeStreamExtractor: YouTubeStreamExtractor = YouTubeStreamExtractor(),
    private val streamExtractors: List<StreamExtractor> = listOf(
        youTubeStreamExtractor,
        DefaultPassThroughStreamExtractor()
    )
) : MusicRepository {

    private val _localTracks = MutableStateFlow<List<Track>>(emptyList())
    override val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()

    override val favoriteIds: Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }

    override val favoriteTracks: Flow<List<Track>> = dao.observeFavoriteTracks().map { list ->
        list.map { it.toDomain() }
    }

    override val recentTracks: Flow<List<Track>> = dao.observeRecentTracks().map { list ->
        list.map { it.toDomain() }
    }

    override val downloadsMap: Flow<Map<String, DownloadInfo>> = dao.observeDownloads().map { list ->
        list.associate { it.trackId to it.toDownloadInfo() }
    }.flowOn(Dispatchers.IO)

    override val downloadedTracks: Flow<List<Track>> = dao.observeDownloads().map { list ->
        list.filter {
            it.status == DownloadStatus.COMPLETED.name &&
                DownloadHelper.hasValidFile(it.localFilePath)
        }.map { it.toOfflineTrack() }
    }.flowOn(Dispatchers.IO)

    override val downloadQueueItems: Flow<List<DownloadedTrackEntity>> = dao.observeDownloads().map { list ->
        list.filter {
            it.status == DownloadStatus.QUEUED.name ||
                it.status == DownloadStatus.DOWNLOADING.name ||
                it.status == DownloadStatus.FAILED.name
        }
    }.flowOn(Dispatchers.IO)

    override val playlists: Flow<List<PlaylistWithTracks>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistRefs(),
        dao.observeAllCachedTracks(),
        _localTracks
    ) { playlistEntities, refs, cached, liveLocalTracks ->
        val trackMap = buildMap {
            cached.forEach { put(it.id, it.toDomain()) }
            liveLocalTracks.forEach { put(it.id, it) }
        }
        val groupedRefs = refs.groupBy { it.playlistId }
        playlistEntities.map { pl ->
            val tracks = groupedRefs[pl.id].orEmpty().mapNotNull { trackMap[it.trackId] }
            PlaylistWithTracks(
                id = pl.id,
                name = pl.name,
                description = pl.description,
                createdAt = pl.createdAt,
                tracks = tracks
            )
        }
    }

    override suspend fun cleanupLegacyPreviewData() {
        dao.purgeLegacyPreviewTracks()
    }

    override suspend fun cleanupOrphanedDownloads() {
        downloadHelper.cleanupOrphanedDownloads()
    }

    override suspend fun refreshLocalMusic(): Int {
        val scanned = localScanner.scanDeviceAudio()
        _localTracks.value = scanned
        if (scanned.isNotEmpty()) {
            dao.upsertTracks(scanned.map(TrackEntity::fromDomain))
        }
        return scanned.size
    }

    override suspend fun getTrendingMusicIndonesia(): Result<List<Track>> {
        return youTubeStreamExtractor.getTrendingMusicIndonesia()
    }

    override suspend fun enrichTrackDurations(tracks: List<Track>): List<Track> {
        return youTubeStreamExtractor.enrichTrackDurations(tracks)
    }

    override suspend fun searchOnline(query: String, filter: SearchFilter): Result<List<Track>> {
        return youTubeStreamExtractor.searchByFilter(query, filter)
    }

    override suspend fun searchArtists(query: String): Result<List<com.example.model.ArtistItemModel>> {
        return youTubeStreamExtractor.searchArtists(query)
    }

    override suspend fun getArtistTopTracks(artist: com.example.model.ArtistItemModel): Result<List<Track>> {
        return youTubeStreamExtractor.getArtistTopTracks(artist)
    }

    override suspend fun resolveStream(track: Track, skipInnerTubeX: Boolean): Result<ExtractedStream> {
        val extractor = streamExtractors.firstOrNull { it.canHandle(track) }
            ?: return Result.failure(IllegalStateException("Sumber audio tidak didukung."))
        return extractor.extractStream(track, skipInnerTubeX = skipInnerTubeX)
    }

    override suspend fun getOfflinePlayableUri(trackId: String): String? {
        return downloadHelper.getOfflinePlayableUri(trackId)
    }

    override suspend fun startDownload(track: Track) {
        downloadHelper.enqueueDownload(track)
    }

    override suspend fun cancelDownload(trackId: String) {
        downloadHelper.cancelDownload(trackId)
    }

    override suspend fun dismissDownloadStatus(trackId: String) {
        downloadHelper.dismissDownloadStatus(trackId)
    }

    override suspend fun deleteDownload(trackId: String) {
        downloadHelper.deleteDownload(trackId)
    }

    override suspend fun fetchLyrics(track: Track): LyricsState {
        return lrclibApiService.getLyrics(track)
    }

    override suspend fun toggleFavorite(track: Track) {
        dao.upsertTrack(TrackEntity.fromDomain(track))
        val isCurrentlyFavorite = dao.checkFavorite(track.id) > 0
        if (isCurrentlyFavorite) {
            dao.deleteFavorite(track.id)
        } else {
            dao.insertFavorite(FavoriteEntity(trackId = track.id))
        }
    }

    override suspend fun recordRecentPlay(track: Track) {
        dao.recordPlayedTrack(TrackEntity.fromDomain(track))
    }

    override suspend fun clearHistory() {
        dao.clearHistory()
    }

    override suspend fun createPlaylist(name: String, description: String): Long {
        return dao.insertPlaylist(PlaylistEntity(name = name.trim(), description = description.trim()))
    }

    override suspend fun renamePlaylist(playlistId: Long, name: String, description: String) {
        dao.updatePlaylist(playlistId, name.trim(), description.trim())
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        dao.addTrackToPlaylist(playlistId, TrackEntity.fromDomain(track))
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
    }
}
