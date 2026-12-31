package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.DownloadHelper
import com.example.data.local.DefaultMusicRepository
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.LocalAudioScanner
import com.example.data.local.MusicRepository
import com.example.data.local.ResonysDatabase
import com.example.data.local.ThemePreferences
import com.example.data.remote.LrclibApiService
import com.example.data.remote.UserFriendlyStreamException
import com.example.data.remote.YouTubeStreamExtractor
import com.example.model.AppSurfaceStyle
import com.example.model.AppThemeMode
import com.example.model.ArtistItemModel
import com.example.model.DownloadInfo
import com.example.model.DownloadStatus
import com.example.model.GlassIntensity
import com.example.model.LyricsState
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithTracks
import com.example.model.RepeatModeState
import com.example.model.SearchFilter
import com.example.model.SearchTabState
import com.example.model.Track
import com.example.model.TrackSource
import com.example.player.MusicControllerManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

class MainViewModel(
    appContext: Context,
    private val repository: MusicRepository,
    private val preferences: ThemePreferences
) : ViewModel() {

    private var lyricsJob: Job? = null
    private var trendingJob: Job? = null
    private var activeSearchJob: Job? = null
    private var artistTracksJob: Job? = null
    private var resolveStreamJob: Job? = null

    // Token pembatalan dan status retry pemulihan ExoPlayer (maksimal 2x dengan ganti mesin saat 403)
    private var activeRequestId: Long = 0L
    private var playbackRecoveryTrackId: String? = null
    private var playbackRecoveryAttempts: Int = 0

    private val controllerManager = MusicControllerManager(
        context = appContext,
        onTrackChanged = { track ->
            handleActiveTrackChanged(track)
        },
        onTrackEnded = {
            handleSingleStreamEnded()
        },
        onPlaybackErrorDetail = { track, lastPositionMs, error ->
            handleStreamPlaybackFailure(track, lastPositionMs, error)
        },
        onNeedsStreamResolution = { track, queue, startPos ->
            playTrack(track, queue, resumePositionMs = startPos)
        }
    )

    val themeMode: StateFlow<AppThemeMode> = preferences.themeModeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppThemeMode.LIGHT_CLEAN
    )

    val surfaceStyle: StateFlow<AppSurfaceStyle> = preferences.surfaceStyleFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSurfaceStyle.LIQUID_GLASS
    )

    val glassIntensity: StateFlow<GlassIntensity> = preferences.glassIntensityFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GlassIntensity.SOFT_TRANSLUCENT
    )

    val ambientGlowEnabled: StateFlow<Boolean> = preferences.ambientGlowFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    val magneticTabEnabled: StateFlow<Boolean> = preferences.magneticTabFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    val playbackState: StateFlow<PlaybackUiState> = controllerManager.playbackState

    // Posisi lagu terisolasi agar scroll daftar lagu tidak ikut recompose
    val playbackPositionMs: StateFlow<Long> = controllerManager.playbackPositionMs

    private val _lyricsState = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val lyricsState: StateFlow<LyricsState> = _lyricsState.asStateFlow()

    // Trending Musik Indonesia (YouTube Music)
    private val _trendingTracks = MutableStateFlow<List<Track>>(emptyList())
    val trendingTracks: StateFlow<List<Track>> = _trendingTracks.asStateFlow()

    private val _isLoadingTrending = MutableStateFlow(true)
    val isLoadingTrending: StateFlow<Boolean> = _isLoadingTrending.asStateFlow()

    private val _trendingError = MutableStateFlow<String?>(null)
    val trendingError: StateFlow<String?> = _trendingError.asStateFlow()

    val localTracks: StateFlow<List<Track>> = repository.localTracks

    val downloadsMap: StateFlow<Map<String, DownloadInfo>> = repository.downloadsMap.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyMap()
    )

    val downloadedTracks: StateFlow<List<Track>> = repository.downloadedTracks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val downloadQueueItems: StateFlow<List<DownloadedTrackEntity>> = repository.downloadQueueItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val favoriteIds: StateFlow<Set<String>> = repository.favoriteIds.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val favoriteTracks: StateFlow<List<Track>> = repository.favoriteTracks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val recentTracks: StateFlow<List<Track>> = repository.recentTracks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val playlists: StateFlow<List<PlaylistWithTracks>> = repository.playlists.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // State pencarian terpisah per filter (Music, YouTube, Spotify)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilter = MutableStateFlow(SearchFilter.MUSIC)
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()

    private val _searchStatesByFilter = MutableStateFlow<Map<SearchFilter, SearchTabState>>(
        SearchFilter.entries.associateWith { SearchTabState() }
    )

    val activeSearchState: StateFlow<SearchTabState> = combine(
        _searchFilter,
        _searchStatesByFilter
    ) { filter, map ->
        map[filter] ?: SearchTabState()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchTabState()
    )

    // Detail artis yang sedang dibuka dari tab pencarian Artis
    private val _selectedArtist = MutableStateFlow<ArtistItemModel?>(null)
    val selectedArtist: StateFlow<ArtistItemModel?> = _selectedArtist.asStateFlow()

    private val _artistTracks = MutableStateFlow<List<Track>>(emptyList())
    val artistTracks: StateFlow<List<Track>> = _artistTracks.asStateFlow()

    private val _isLoadingArtistTracks = MutableStateFlow(false)
    val isLoadingArtistTracks: StateFlow<Boolean> = _isLoadingArtistTracks.asStateFlow()

    private val _artistTracksError = MutableStateFlow<String?>(null)
    val artistTracksError: StateFlow<String?> = _artistTracksError.asStateFlow()

    private val _isScanningLocal = MutableStateFlow(false)
    val isScanningLocal: StateFlow<Boolean> = _isScanningLocal.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    init {
        controllerManager.connect()

        viewModelScope.launch {
            repository.cleanupLegacyPreviewData()
            repository.cleanupOrphanedDownloads()
            controllerManager.toggleShuffle(preferences.shuffleFlow.first())
            controllerManager.setRepeatMode(preferences.repeatFlow.first())
        }

        refreshTrendingIndonesia(showToast = false)
    }

    override fun onCleared() {
        resolveStreamJob?.cancel()
        activeSearchJob?.cancel()
        artistTracksJob?.cancel()
        trendingJob?.cancel()
        lyricsJob?.cancel()
        controllerManager.release()
        super.onCleared()
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun setSurfaceStyle(style: AppSurfaceStyle) {
        viewModelScope.launch {
            preferences.setSurfaceStyle(style)
        }
    }

    fun setGlassIntensity(intensity: GlassIntensity) {
        viewModelScope.launch {
            preferences.setGlassIntensity(intensity)
        }
    }

    fun setAmbientGlowEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAmbientGlowEnabled(enabled)
        }
    }

    fun setMagneticTabEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setMagneticTabEnabled(enabled)
        }
    }

    fun refreshTrendingIndonesia(showToast: Boolean = false) {
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            _isLoadingTrending.value = true
            _trendingError.value = null

            val result = repository.getTrendingMusicIndonesia()
            _isLoadingTrending.value = false

            result.onSuccess { tracks ->
                val knownDurations = buildMap {
                    downloadedTracks.value.forEach { if (it.durationMs > 1_000L) put(it.id, it.durationMs) }
                    localTracks.value.forEach { if (it.durationMs > 1_000L) put(it.id, it.durationMs) }
                    playbackState.value.currentTrack?.let { current ->
                        val pbDur = playbackState.value.durationMs
                        if (pbDur > 1_000L) put(current.id, pbDur)
                    }
                }
                val patched = tracks.map { track ->
                    if (track.durationMs > 1_000L) track
                    else knownDurations[track.id]?.let { track.copy(durationMs = it) } ?: track
                }
                _trendingTracks.value = patched
                controllerManager.registerTracks(patched)
                if (patched.isEmpty()) {
                    _trendingError.value = "Belum ada daftar lagu populer yang berhasil dimuat."
                } else {
                    if (showToast) {
                        _snackbarMessage.tryEmit("Trending Indonesia diperbarui (${patched.size} lagu)")
                    }
                    // Perkaya durasi asli secara paralel di latar belakang agar tampilan awal tetap instan
                    if (patched.any { it.durationMs <= 1_000L }) {
                        launch {
                            val enriched = repository.enrichTrackDurations(patched)
                            if (enriched != _trendingTracks.value) {
                                _trendingTracks.value = enriched
                                controllerManager.registerTracks(enriched)
                            }
                        }
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                val msg = error.message ?: "Gagal memuat lagu populer."
                _trendingError.value = msg
                if (showToast) {
                    _snackbarMessage.tryEmit(msg)
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            activeSearchJob?.cancel()
            _searchStatesByFilter.update { map ->
                map.mapValues { SearchTabState() }
            }
            return
        }

        val currentFilter = _searchFilter.value
        if (trimmed.length >= 3) {
            scheduleSearch(trimmed, currentFilter, delayMs = 600L)
        } else {
            activeSearchJob?.cancel()
            updateFilterState(currentFilter) { it.copy(isLoading = false, error = null) }
        }
    }

    fun updateSearchFilter(filter: SearchFilter) {
        if (_searchFilter.value == filter) return
        activeSearchJob?.cancel()
        closeArtist()
        _searchFilter.value = filter

        val trimmed = _searchQuery.value.trim()
        if (trimmed.isEmpty()) return

        val cached = _searchStatesByFilter.value[filter]
        val hasCachedData = cached != null && (cached.results.isNotEmpty() || cached.artistResults.isNotEmpty())
        if (trimmed.length >= 2 && (cached == null || cached.lastQuery != trimmed || (!hasCachedData && cached.error != null))) {
            scheduleSearch(trimmed, filter, delayMs = 0L)
        }
    }

    fun submitSearch(overrideQuery: String? = null) {
        val target = (overrideQuery ?: _searchQuery.value).trim()
        if (overrideQuery != null) {
            _searchQuery.value = overrideQuery
        }
        val currentFilter = _searchFilter.value
        if (target.isEmpty()) {
            updateFilterState(currentFilter) {
                it.copy(isLoading = false, error = "Ketik minimal 2 huruf judul lagu atau nama artis.")
            }
            return
        }
        if (target.length < 2) {
            updateFilterState(currentFilter) {
                it.copy(isLoading = false, error = "Kata kunci terlalu pendek. Ketik minimal 2 huruf.")
            }
            return
        }
        closeArtist()
        scheduleSearch(target, currentFilter, delayMs = 0L)
    }

    fun openArtist(artist: ArtistItemModel) {
        artistTracksJob?.cancel()
        _selectedArtist.value = artist
        _artistTracks.value = emptyList()
        _artistTracksError.value = null
        _isLoadingArtistTracks.value = true

        artistTracksJob = viewModelScope.launch {
            val result = repository.getArtistTopTracks(artist)
            _isLoadingArtistTracks.value = false
            result.onSuccess { tracks ->
                if (_selectedArtist.value?.id != artist.id) return@onSuccess
                _artistTracks.value = tracks
                controllerManager.registerTracks(tracks)
                if (tracks.isEmpty()) {
                    _artistTracksError.value = "Belum ada lagu populer untuk ${artist.name}."
                } else if (tracks.any { it.durationMs <= 1_000L }) {
                    launch {
                        val enriched = repository.enrichTrackDurations(tracks)
                        if (_selectedArtist.value?.id == artist.id && enriched != _artistTracks.value) {
                            _artistTracks.value = enriched
                            controllerManager.registerTracks(enriched)
                        }
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                if (_selectedArtist.value?.id != artist.id) return@onFailure
                _artistTracksError.value = error.message ?: "Gagal memuat lagu ${artist.name}."
            }
        }
    }

    fun closeArtist() {
        artistTracksJob?.cancel()
        _selectedArtist.value = null
        _artistTracks.value = emptyList()
        _artistTracksError.value = null
        _isLoadingArtistTracks.value = false
    }

    private fun scheduleSearch(query: String, filter: SearchFilter, delayMs: Long) {
        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            updateFilterState(filter) {
                it.copy(isLoading = true, error = null)
            }

            if (filter == SearchFilter.ARTIST) {
                val result = repository.searchArtists(query)
                result.onSuccess { artists ->
                    if (_searchQuery.value.trim() != query) return@onSuccess
                    updateFilterState(filter) {
                        SearchTabState(
                            lastQuery = query,
                            artistResults = artists,
                            isLoading = false,
                            error = if (artists.isEmpty()) {
                                "Tidak ada artis ditemukan untuk \"$query\"."
                            } else null
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException) return@onFailure
                    if (_searchQuery.value.trim() != query) return@onFailure
                    updateFilterState(filter) {
                        it.copy(
                            lastQuery = query,
                            isLoading = false,
                            error = error.message ?: "Pencarian artis gagal dimuat."
                        )
                    }
                }
                return@launch
            }

            val result = repository.searchOnline(query, filter)

            result.onSuccess { tracks ->
                if (_searchQuery.value.trim() != query) return@onSuccess
                controllerManager.registerTracks(tracks)
                updateFilterState(filter) {
                    SearchTabState(
                        lastQuery = query,
                        results = tracks,
                        isLoading = false,
                        error = if (tracks.isEmpty()) {
                            "Tidak ada hasil ${filter.label} ditemukan untuk \"$query\"."
                        } else null
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) return@onFailure
                if (_searchQuery.value.trim() != query) return@onFailure
                val msg = error.message ?: "Pencarian ${filter.label} gagal dimuat."
                updateFilterState(filter) {
                    it.copy(
                        lastQuery = query,
                        isLoading = false,
                        error = msg
                    )
                }
            }
        }
    }

    private fun updateFilterState(
        filter: SearchFilter,
        transform: (SearchTabState) -> SearchTabState
    ) {
        _searchStatesByFilter.update { map ->
            val current = map[filter] ?: SearchTabState()
            map + (filter to transform(current))
        }
    }

    fun refreshLocalMusic(showToast: Boolean = true) {
        if (_isScanningLocal.value) return
        viewModelScope.launch {
            _isScanningLocal.value = true
            val count = repository.refreshLocalMusic()
            controllerManager.registerTracks(repository.localTracks.value)
            _isScanningLocal.value = false
            if (showToast) {
                val msg = if (count > 0) {
                    "Ditemukan $count lagu lokal di perangkat"
                } else {
                    "Belum ada file musik lokal yang ditemukan"
                }
                _snackbarMessage.tryEmit(msg)
            }
        }
    }

    // --- Unduhan Offline (WorkManager) ---

    fun onDownloadAction(track: Track) {
        val currentInfo = downloadsMap.value[track.id]
        viewModelScope.launch {
            when (currentInfo?.status) {
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                    repository.cancelDownload(track.id)
                    _snackbarMessage.tryEmit("Unduhan dibatalkan")
                }
                DownloadStatus.COMPLETED -> {
                    _snackbarMessage.tryEmit("Lagu sudah tersimpan offline")
                }
                else -> {
                    if (track.source == TrackSource.LOCAL) {
                        _snackbarMessage.tryEmit("Lagu ini sudah tersimpan di perangkat")
                        return@launch
                    }
                    repository.startDownload(track)
                    _snackbarMessage.tryEmit("\"${track.title}\" masuk antrean unduhan")
                }
            }
        }
    }

    fun retryDownloadFromEntity(entity: DownloadedTrackEntity) {
        val track = Track(
            id = entity.trackId,
            title = entity.title,
            artist = entity.artist,
            album = entity.album,
            durationMs = entity.durationMs,
            mediaUri = entity.mediaUri,
            artworkUri = entity.artworkUri,
            source = TrackSource.STREAM
        )
        viewModelScope.launch {
            repository.startDownload(track)
            _snackbarMessage.tryEmit("Mengulang unduhan \"${entity.title}\"")
        }
    }

    fun cancelDownload(trackId: String) {
        viewModelScope.launch {
            repository.cancelDownload(trackId)
            _snackbarMessage.tryEmit("Unduhan dibatalkan")
        }
    }

    fun dismissDownloadStatus(trackId: String) {
        viewModelScope.launch {
            repository.dismissDownloadStatus(trackId)
        }
    }

    fun deleteDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            repository.deleteDownload(trackId)
            _snackbarMessage.tryEmit("Unduhan dihapus")
        }
    }

    // --- Pemutaran Audio + Offline First + Auto-Retry ---

    fun playTrack(
        track: Track,
        queue: List<Track>,
        resumePositionMs: Long = 0L,
        isPlaybackRecovery: Boolean = false,
        skipInnerTubeX: Boolean = false
    ) {
        val resolvedQueue = queue.ifEmpty { listOf(track) }
        val startIndex = resolvedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        // Batalkan percobaan ekstraksi lagu sebelumnya segera
        resolveStreamJob?.cancel()
        val requestId = ++activeRequestId
        if (!isPlaybackRecovery) {
            playbackRecoveryTrackId = null
            playbackRecoveryAttempts = 0
        }

        // Langsung tampilkan judul & sampul di Mini Player serta hentikan lagu lama
        if (!isPlaybackRecovery) {
            controllerManager.showTrackImmediately(track, resolvedQueue)
        }

        resolveStreamJob = viewModelScope.launch {
            // 1. Prioritaskan file unduhan offline jika tersedia
            val offlineUri = repository.getOfflinePlayableUri(track.id)
            if (requestId != activeRequestId) return@launch
            if (offlineUri != null) {
                controllerManager.playLocalTrackInMixedQueue(
                    track = track,
                    playableUri = offlineUri,
                    fullQueue = resolvedQueue,
                    startPositionMs = resumePositionMs
                )
                return@launch
            }

            // 2. Lagu lokal MediaStore murni
            if (track.source == TrackSource.LOCAL) {
                if (resolvedQueue.any { it.source == TrackSource.STREAM }) {
                    controllerManager.playLocalTrackInMixedQueue(
                        track = track,
                        playableUri = track.mediaUri,
                        fullQueue = resolvedQueue,
                        startPositionMs = resumePositionMs
                    )
                } else {
                    controllerManager.playQueue(resolvedQueue, startIndex)
                }
                return@launch
            }

            // 3. Streaming online dengan auto-retry maksimal 2 kali (jeda 1.2 detik)
            val maxRetries = 2
            var lastFailure: Throwable? = null
            for (attempt in 0..maxRetries) {
                if (requestId != activeRequestId) return@launch

                val useSkipItx = skipInnerTubeX && attempt == 0
                val result = repository.resolveStream(track, skipInnerTubeX = useSkipItx)
                if (requestId != activeRequestId) return@launch

                if (result.isSuccess) {
                    val extracted = result.getOrThrow()
                    controllerManager.playResolvedTrack(
                        track = track,
                        queue = resolvedQueue,
                        extractedStream = extracted,
                        startPositionMs = resumePositionMs
                    )
                    return@launch
                }

                lastFailure = result.exceptionOrNull()
                val isBotBlocked = YouTubeStreamExtractor.isSignInConfirmNotBotException(lastFailure)

                // Jangan retry otomatis jika terkena SignInConfirmNotBotException
                if (isBotBlocked) {
                    val botMsg = YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE
                    Log.w(
                        STREAM_TAG,
                        "Ekstraksi dihentikan tanpa retry otomatis (botBlocked=true) | Judul: ${track.title} | URL: ${track.mediaUri} | Pesan: $botMsg"
                    )
                    controllerManager.setPlaybackError(botMsg)
                    _snackbarMessage.tryEmit(botMsg)
                    return@launch
                }

                Log.w(
                    STREAM_TAG,
                    "Percobaan ekstrak ${attempt + 1}/${maxRetries + 1} gagal | Judul: ${track.title} | skipITX=$useSkipItx | Exception: ${lastFailure?.let { it::class.java.name }} | Pesan: ${lastFailure?.message}"
                )

                if (attempt < maxRetries) {
                    delay(1_200L)
                }
            }

            if (requestId != activeRequestId) return@launch

            val shortError = if (YouTubeStreamExtractor.isSignInConfirmNotBotException(lastFailure)) {
                YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE
            } else {
                val exceptionClass = when (lastFailure) {
                    is UserFriendlyStreamException -> lastFailure.originalExceptionClass
                    null -> "UnknownException"
                    else -> lastFailure::class.java.simpleName.ifBlank { lastFailure::class.java.name }
                }
                "Gagal ekstrak stream ($exceptionClass)."
            }
            controllerManager.setPlaybackError(shortError)
            _snackbarMessage.tryEmit(shortError)
        }
    }

    /**
     * Jika ExoPlayer gagal memutar URL online (misal HTTP 403 atau URL kedaluwarsa),
     * hapus header lama lalu coba mesin alternatif (NewPipe jika InnerTubeX gagal) maksimal 2 kali.
     */
    private fun handleStreamPlaybackFailure(
        track: Track?,
        lastPositionMs: Long,
        error: Throwable?
    ): Boolean {
        if (track == null || track.source != TrackSource.STREAM) return false
        if (YouTubeStreamExtractor.isSignInConfirmNotBotException(error)) {
            controllerManager.setPlaybackError(YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE)
            _snackbarMessage.tryEmit(YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE)
            return true
        }
        val attemptsForTrack = if (playbackRecoveryTrackId == track.id) playbackRecoveryAttempts else 0
        if (attemptsForTrack >= 2) return false

        val previousEngine = controllerManager.lastStreamEngine().orEmpty()
        controllerManager.invalidateLastStreamHeaders()
        val switchAwayFromItx = attemptsForTrack == 0 && previousEngine.startsWith("InnerTubeX", ignoreCase = true)

        playbackRecoveryTrackId = track.id
        playbackRecoveryAttempts = attemptsForTrack + 1
        Log.w(
            STREAM_TAG,
            "Pemulihan ExoPlayer (${playbackRecoveryAttempts}/2) | Judul: ${track.title} | PrevEngine: $previousEngine | skipITX=$switchAwayFromItx | Posisi: ${lastPositionMs}ms"
        )
        val queue = playbackState.value.queue.ifEmpty { listOf(track) }
        playTrack(
            track = track,
            queue = queue,
            resumePositionMs = lastPositionMs,
            isPlaybackRecovery = true,
            skipInnerTubeX = switchAwayFromItx
        )
        return true
    }

    fun togglePlayPause() {
        val state = playbackState.value
        val current = state.currentTrack
        if (current != null && current.source == TrackSource.STREAM && state.playbackError != null) {
            playTrack(current, state.queue, resumePositionMs = controllerManager.currentPositionMs())
            return
        }
        controllerManager.togglePlayPause()
    }

    fun skipNext() {
        val state = playbackState.value
        if (!controllerManager.isSingleStreamMode()) {
            controllerManager.skipNextLocal()
            return
        }
        val queue = state.queue
        val current = state.currentTrack
        if (queue.isEmpty() || current == null) return
        val nextTrack = pickNextTrack(queue, current, state.shuffleEnabled, wrapAround = true) ?: return
        playTrack(nextTrack, queue)
    }

    fun playShuffled() {
        val pool = when {
            _trendingTracks.value.isNotEmpty() -> _trendingTracks.value
            recentTracks.value.isNotEmpty() -> recentTracks.value
            localTracks.value.isNotEmpty() -> localTracks.value
            else -> emptyList()
        }
        if (pool.isEmpty()) {
            _snackbarMessage.tryEmit("Belum ada lagu tersedia untuk diputar acak")
            return
        }
        if (!playbackState.value.shuffleEnabled) {
            controllerManager.toggleShuffle(true)
            viewModelScope.launch { preferences.setShuffle(true) }
        }
        val currentId = playbackState.value.currentTrack?.id
        val candidates = if (pool.size > 1 && currentId != null) {
            pool.filter { it.id != currentId }
        } else {
            pool
        }
        val picked = candidates.randomOrNull() ?: pool.first()
        playTrack(picked, pool.shuffled())
        _snackbarMessage.tryEmit("Memutar acak: ${picked.title}")
    }

    fun skipPrevious() {
        val state = playbackState.value
        if (!controllerManager.isSingleStreamMode()) {
            controllerManager.skipPreviousLocal()
            return
        }
        if (controllerManager.currentPositionMs() > 3_000L) {
            controllerManager.seekTo(0L)
            return
        }
        val queue = state.queue
        val current = state.currentTrack
        if (queue.isEmpty() || current == null) return
        val idx = queue.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        val prevIdx = if (idx > 0) idx - 1 else queue.lastIndex
        playTrack(queue[prevIdx], queue)
    }

    private fun handleSingleStreamEnded() {
        val state = playbackState.value
        val current = state.currentTrack ?: return
        val queue = state.queue
        when (state.repeatMode) {
            RepeatModeState.ONE -> playTrack(current, queue)
            RepeatModeState.ALL -> {
                val next = pickNextTrack(queue, current, state.shuffleEnabled, wrapAround = true) ?: return
                playTrack(next, queue)
            }
            RepeatModeState.OFF -> {
                val next = pickNextTrack(queue, current, state.shuffleEnabled, wrapAround = false)
                if (next != null) {
                    playTrack(next, queue)
                }
            }
        }
    }

    private fun pickNextTrack(
        queue: List<Track>,
        current: Track,
        shuffle: Boolean,
        wrapAround: Boolean
    ): Track? {
        if (queue.isEmpty()) return null
        if (queue.size == 1) return if (wrapAround) queue.first() else null
        if (shuffle) {
            val candidates = queue.filter { it.id != current.id }
            return candidates.getOrNull(Random.nextInt(candidates.size))
        }
        val currentIndex = queue.indexOfFirst { it.id == current.id }
        return when {
            currentIndex < 0 -> queue.first()
            currentIndex < queue.lastIndex -> queue[currentIndex + 1]
            wrapAround -> queue.first()
            else -> null
        }
    }

    fun seekTo(positionMs: Long) {
        controllerManager.seekTo(positionMs)
    }

    fun toggleShuffle() {
        val next = controllerManager.toggleShuffle()
        viewModelScope.launch { preferences.setShuffle(next) }
        _snackbarMessage.tryEmit(if (next) "Mode acak aktif" else "Mode acak dimatikan")
    }

    fun cycleRepeatMode() {
        val next = controllerManager.cycleRepeatMode()
        viewModelScope.launch { preferences.setRepeatMode(next) }
        val label = when (next) {
            RepeatModeState.OFF -> "Mode ulang dimatikan"
            RepeatModeState.ALL -> "Ulangi semua lagu"
            RepeatModeState.ONE -> "Ulangi satu lagu"
        }
        _snackbarMessage.tryEmit(label)
    }

    fun retryLyrics() {
        val current = playbackState.value.currentTrack ?: return
        loadLyricsFor(current)
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            val wasFav = track.id in favoriteIds.value
            repository.toggleFavorite(track)
            _snackbarMessage.tryEmit(
                if (wasFav) "Dihapus dari favorit" else "Disimpan ke lagu favorit"
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _snackbarMessage.tryEmit("Riwayat putar dibersihkan")
        }
    }

    fun createPlaylist(name: String, description: String, initialTrack: Track? = null) {
        viewModelScope.launch {
            val id = repository.createPlaylist(name, description)
            if (initialTrack != null) {
                repository.addTrackToPlaylist(id, initialTrack)
                _snackbarMessage.tryEmit("Playlist \"$name\" dibuat & lagu ditambahkan")
            } else {
                _snackbarMessage.tryEmit("Playlist \"$name\" berhasil dibuat")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, name: String, description: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name, description)
            _snackbarMessage.tryEmit("Playlist diperbarui")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackbarMessage.tryEmit("Playlist dihapus")
        }
    }

    fun addTrackToPlaylist(playlist: PlaylistWithTracks, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlist.id, track)
            _snackbarMessage.tryEmit("Ditambahkan ke \"${playlist.name}\"")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            _snackbarMessage.tryEmit("Lagu dikeluarkan dari playlist")
        }
    }

    private fun handleActiveTrackChanged(track: Track) {
        viewModelScope.launch {
            repository.recordRecentPlay(track)
        }
        loadLyricsFor(track)
    }

    private fun loadLyricsFor(track: Track) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _lyricsState.value = LyricsState.Loading
            _lyricsState.value = repository.fetchLyrics(track)
        }
    }

    companion object {
        private const val STREAM_TAG = "StreamExtractor"
    }
}

class ResonysViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val appContext = context.applicationContext
        val database = ResonysDatabase.getInstance(appContext)
        val dao = database.musicDao()
        val downloadHelper = DownloadHelper(appContext, dao)
        val repository = DefaultMusicRepository(
            dao = dao,
            localScanner = LocalAudioScanner(appContext),
            lrclibApiService = LrclibApiService(),
            downloadHelper = downloadHelper,
            youTubeStreamExtractor = YouTubeStreamExtractor()
        )
        val preferences = ThemePreferences(appContext)
        return MainViewModel(appContext, repository, preferences) as T
    }
}
