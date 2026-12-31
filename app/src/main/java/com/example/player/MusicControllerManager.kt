package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.remote.ExtractedStream
import com.example.data.remote.InnerTubeXClient
import com.example.data.remote.StreamHeaderRegistry
import com.example.model.PlaybackUiState
import com.example.model.RepeatModeState
import com.example.model.Track
import com.example.model.TrackSource
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicControllerManager(
    private val context: Context,
    private val onTrackChanged: (Track) -> Unit,
    private val onTrackEnded: () -> Unit = {},
    private val onPlaybackErrorDetail: (track: Track?, lastPositionMs: Long, error: PlaybackException) -> Boolean = { _, _, _ -> false },
    private val onNeedsStreamResolution: (Track, List<Track>, Long) -> Unit = { _, _, _ -> }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null

    private val trackLookup = mutableMapOf<String, Track>()
    private var lastReportedTrackId: String? = null
    private var singleStreamMode: Boolean = false
    private var lastResolvedStreamUrl: String? = null
    private var lastStreamEngineName: String? = null

    // Mencegah state lagu lama menimpa lagu baru saat perpindahan & mencegah stuck paused di STATE_READY
    private var pendingTrackId: String? = null
    private var pendingAutoPlay: Boolean = false
    private var pendingPlayAction: ((MediaController) -> Unit)? = null

    // State jarang berubah (aman untuk layar daftar & mini player)
    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    // State posisi lagu terpisah (hanya dikonsumsi progress bar / seekbar / lirik)
    private val _playbackPositionMs = MutableStateFlow(0L)
    val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val controller = mediaController
            if (isPlaying && controller != null && controller.currentMediaItem?.mediaId == pendingTrackId) {
                pendingAutoPlay = false
                pendingTrackId = null
            }
            syncFromController()
            if (isPlaying) startPositionTicker() else stopPositionTicker()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController
            if (playbackState == Player.STATE_READY &&
                controller != null &&
                pendingAutoPlay &&
                controller.currentMediaItem?.mediaId == pendingTrackId &&
                !controller.playWhenReady
            ) {
                controller.playWhenReady = true
                controller.play()
            }
            syncFromController()
            if (playbackState == Player.STATE_ENDED &&
                singleStreamMode &&
                (pendingTrackId == null || controller?.currentMediaItem?.mediaId == pendingTrackId)
            ) {
                onTrackEnded()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId
            if (pendingTrackId != null && id != pendingTrackId) {
                // Abaikan transisi sisa dari lagu sebelumnya
                return
            }
            syncFromController()
            if (id != null && id != lastReportedTrackId) {
                lastReportedTrackId = id
                trackLookup[id]?.let(onTrackChanged)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPositionTicker()
            val controller = mediaController
            val failingMediaId = controller?.currentMediaItem?.mediaId
            if (pendingTrackId != null && failingMediaId != null && failingMediaId != pendingTrackId) {
                // Error berasal dari lagu lama yang sudah ditinggalkan
                return
            }

            val currentTrack = _playbackState.value.currentTrack
            val lastPos = (controller?.currentPosition ?: _playbackPositionMs.value).coerceAtLeast(0L)
            val rootCause = error.cause ?: error
            val urlInfo = lastResolvedStreamUrl ?: currentTrack?.mediaUri.orEmpty()
            val httpCode = (rootCause as? HttpDataSource.InvalidResponseCodeException)?.responseCode

            Log.e(
                TAG,
                "ExoPlayer gagal memutar | Judul: ${currentTrack?.title} | Engine: ${lastStreamEngineName ?: "Local/Unknown"} | HTTP: ${httpCode ?: "-"} | URL: $urlInfo | Exception: ${rootCause::class.java.name} | Pesan: ${error.message}",
                error
            )

            // Beri kesempatan MainViewModel melakukan auto-retry dengan mesin alternatif / URL baru
            val willRetry = onPlaybackErrorDetail(currentTrack, lastPos, error)
            if (willRetry) {
                return
            }

            pendingAutoPlay = false
            pendingTrackId = null
            val className = rootCause::class.java.simpleName.ifBlank { error::class.java.simpleName }
            val friendlyMessage = when (httpCode) {
                403 -> "Koneksi audio ditolak server (HTTP 403). Coba putar ulang."
                410 -> "Tautan audio sudah kedaluwarsa (HTTP 410). Coba putar ulang."
                429 -> "Terlalu banyak permintaan ke server audio (HTTP 429)."
                null -> "Gagal memutar audio ($className)."
                else -> "Gagal memuat audio dari server (HTTP $httpCode)."
            }
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = friendlyMessage
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                controller.addListener(playerListener)
                _playbackState.update { it.copy(isConnected = true) }
                val deferred = pendingPlayAction
                pendingPlayAction = null
                if (deferred != null) {
                    deferred(controller)
                } else {
                    syncFromController()
                    if (controller.isPlaying) {
                        startPositionTicker()
                    }
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        stopPositionTicker()
        pendingPlayAction = null
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    fun registerTracks(tracks: List<Track>) {
        tracks.forEach { trackLookup[it.id] = it }
    }

    fun lastStreamEngine(): String? = lastStreamEngineName

    fun invalidateLastStreamHeaders() {
        StreamHeaderRegistry.invalidate(lastResolvedStreamUrl)
    }

    /**
     * Langsung menampilkan judul, artis, dan sampul di Mini Player saat lagu ditekan
     * sekaligus menghentikan lagu lama agar callback-nya tidak menimpa state lagu baru.
     */
    fun showTrackImmediately(track: Track, queue: List<Track>) {
        registerTracks(queue)
        singleStreamMode = true
        pendingTrackId = track.id
        pendingAutoPlay = true
        lastReportedTrackId = track.id
        lastResolvedStreamUrl = null
        lastStreamEngineName = null
        stopPositionTicker()

        mediaController?.let { controller ->
            if (controller.isPlaying || controller.playWhenReady || controller.playbackState != Player.STATE_IDLE) {
                controller.stop()
            }
            controller.clearMediaItems()
        }

        _playbackPositionMs.value = 0L
        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = queue,
                durationMs = track.durationMs,
                isPlaying = false,
                isBuffering = false,
                playbackError = null
            )
        }
        onTrackChanged(track)
    }

    fun setPlaybackError(message: String?) {
        pendingAutoPlay = false
        pendingTrackId = null
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                playbackError = message
            )
        }
    }

    /**
     * Memutar lagu online hasil ekstraksi dinamis (atau melanjutkan dari startPositionMs saat retry).
     */
    fun playResolvedTrack(
        track: Track,
        queue: List<Track>,
        extractedStream: ExtractedStream,
        startPositionMs: Long = 0L
    ) {
        registerTracks(queue)
        singleStreamMode = true
        StreamHeaderRegistry.register(extractedStream)
        lastResolvedStreamUrl = extractedStream.streamUrl
        lastStreamEngineName = extractedStream.engineName.ifBlank { null }
        pendingTrackId = track.id
        pendingAutoPlay = true
        val safeStart = startPositionMs.coerceAtLeast(0L)

        val mediaItem = buildMediaItem(track, extractedStream.streamUrl, extractedStream.mimeType)
        lastReportedTrackId = track.id
        _playbackPositionMs.value = safeStart
        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = queue,
                durationMs = track.durationMs,
                isBuffering = true,
                playbackError = null
            )
        }

        val startBlock: (MediaController) -> Unit = { controller ->
            controller.stop()
            controller.setMediaItem(mediaItem, safeStart)
            controller.playWhenReady = true
            controller.prepare()
            controller.play()
            startPositionTicker()
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlayAction = startBlock
            connect()
        } else {
            startBlock(controller)
        }
    }

    /**
     * Memutar lagu dari file lokal/unduhan offline sambil mempertahankan antrean penuh.
     */
    fun playLocalTrackInMixedQueue(
        track: Track,
        playableUri: String,
        fullQueue: List<Track>,
        startPositionMs: Long = 0L
    ) {
        registerTracks(fullQueue)
        singleStreamMode = true
        lastResolvedStreamUrl = playableUri
        lastStreamEngineName = "Local"
        pendingTrackId = track.id
        pendingAutoPlay = true
        val safeStart = startPositionMs.coerceAtLeast(0L)
        val mediaItem = buildMediaItem(track, playableUri, null)
        lastReportedTrackId = track.id
        _playbackPositionMs.value = safeStart
        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = fullQueue,
                durationMs = track.durationMs,
                isBuffering = true,
                playbackError = null
            )
        }
        onTrackChanged(track)

        val startBlock: (MediaController) -> Unit = { controller ->
            controller.stop()
            controller.setMediaItem(mediaItem, safeStart)
            controller.playWhenReady = true
            controller.prepare()
            controller.play()
            startPositionTicker()
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlayAction = startBlock
            connect()
        } else {
            startBlock(controller)
        }
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0
    ) {
        if (tracks.isEmpty()) return
        registerTracks(tracks)
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val targetTrack = tracks[safeIndex]

        if (targetTrack.source == TrackSource.STREAM) {
            onNeedsStreamResolution(targetTrack, tracks, 0L)
            return
        }

        if (tracks.any { it.source == TrackSource.STREAM }) {
            playLocalTrackInMixedQueue(targetTrack, targetTrack.mediaUri, tracks)
            return
        }

        singleStreamMode = false
        lastResolvedStreamUrl = targetTrack.mediaUri
        lastStreamEngineName = "Local"
        pendingTrackId = targetTrack.id
        pendingAutoPlay = true
        val mediaItems = tracks.map { track ->
            buildMediaItem(track, track.mediaUri, null)
        }

        lastReportedTrackId = targetTrack.id
        _playbackPositionMs.value = 0L
        _playbackState.update {
            it.copy(
                currentTrack = targetTrack,
                queue = tracks,
                durationMs = targetTrack.durationMs,
                isBuffering = true,
                playbackError = null
            )
        }
        onTrackChanged(targetTrack)

        val startBlock: (MediaController) -> Unit = { controller ->
            controller.stop()
            controller.setMediaItems(mediaItems, safeIndex, 0L)
            controller.playWhenReady = true
            controller.prepare()
            controller.play()
            startPositionTicker()
        }

        val controller = mediaController
        if (controller == null) {
            pendingPlayAction = startBlock
            connect()
        } else {
            startBlock(controller)
        }
    }

    fun togglePlayPause() {
        val controller = mediaController
        val current = _playbackState.value.currentTrack
        if (controller == null) {
            connect()
            return
        }
        if (controller.mediaItemCount == 0 && current != null) {
            val queue = _playbackState.value.queue.ifEmpty { listOf(current) }
            onNeedsStreamResolution(current, queue, _playbackPositionMs.value)
            return
        }
        if (controller.isPlaying || (pendingAutoPlay && controller.playbackState == Player.STATE_BUFFERING)) {
            pendingAutoPlay = false
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
                _playbackPositionMs.value = 0L
            }
            if (current != null && controller.playerError != null) {
                onNeedsStreamResolution(
                    current,
                    _playbackState.value.queue.ifEmpty { listOf(current) },
                    _playbackPositionMs.value
                )
                return
            }
            pendingAutoPlay = true
            pendingTrackId = controller.currentMediaItem?.mediaId ?: current?.id
            controller.playWhenReady = true
            if (controller.playbackState == Player.STATE_IDLE) {
                controller.prepare()
            }
            controller.play()
            startPositionTicker()
        }
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(safePos)
        _playbackPositionMs.value = safePos
    }

    fun isSingleStreamMode(): Boolean = singleStreamMode

    fun currentPositionMs(): Long = mediaController?.currentPosition ?: _playbackPositionMs.value

    fun skipNextLocal() {
        val controller = mediaController ?: return
        pendingAutoPlay = true
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
        pendingTrackId = controller.currentMediaItem?.mediaId
        controller.playWhenReady = true
        controller.play()
    }

    fun skipPreviousLocal() {
        val controller = mediaController ?: return
        pendingAutoPlay = true
        if (controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(controller.mediaItemCount - 1, 0L)
        }
        pendingTrackId = controller.currentMediaItem?.mediaId
        controller.playWhenReady = true
        controller.play()
    }

    fun toggleShuffle(desired: Boolean? = null): Boolean {
        val controller = mediaController
        val next = desired ?: !_playbackState.value.shuffleEnabled
        controller?.shuffleModeEnabled = next
        _playbackState.update { it.copy(shuffleEnabled = next) }
        return next
    }

    fun setRepeatMode(mode: RepeatModeState) {
        val media3Mode = when (mode) {
            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        }
        mediaController?.repeatMode = media3Mode
        _playbackState.update { it.copy(repeatMode = mode) }
    }

    fun cycleRepeatMode(): RepeatModeState {
        val next = when (_playbackState.value.repeatMode) {
            RepeatModeState.OFF -> RepeatModeState.ALL
            RepeatModeState.ALL -> RepeatModeState.ONE
            RepeatModeState.ONE -> RepeatModeState.OFF
        }
        setRepeatMode(next)
        return next
    }

    private fun buildMediaItem(
        track: Track,
        streamUri: String,
        mimeType: String?
    ): MediaItem {
        val artworkUri: Uri? = when {
            !track.artworkUri.isNullOrBlank() -> Uri.parse(track.artworkUri)
            track.localArtworkRes != null -> Uri.parse("android.resource://${context.packageName}/${track.localArtworkRes}")
            else -> null
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(artworkUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(streamUri)
            .apply {
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType)
                }
            }
            .setMediaMetadata(metadata)
            .build()
    }

    private fun syncFromController() {
        val controller = mediaController ?: return
        val currentId = controller.currentMediaItem?.mediaId
        val activePendingId = pendingTrackId

        // Jangan biarkan callback lagu lama menimpa UI lagu baru yang sedang dipersiapkan
        if (activePendingId != null && currentId != activePendingId) {
            return
        }

        val matchedTrack = currentId?.let { trackLookup[it] } ?: _playbackState.value.currentTrack
        val controllerDur = controller.duration.takeIf { it > 1_000L }
        if (controllerDur != null && matchedTrack != null) {
            InnerTubeXClient.cacheKnownDuration(matchedTrack.id, controllerDur)
        }
        val duration = controllerDur ?: matchedTrack?.durationMs ?: 0L
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val repeat = when (controller.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }

        _playbackPositionMs.value = pos
        _playbackState.update {
            it.copy(
                currentTrack = matchedTrack,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                durationMs = duration,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = repeat
            )
        }
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    _playbackPositionMs.value = pos
                    val dur = controller.duration.takeIf { it > 1_000L }
                    if (dur != null && dur != _playbackState.value.durationMs) {
                        _playbackState.value.currentTrack?.let { current ->
                            InnerTubeXClient.cacheKnownDuration(current.id, dur)
                        }
                        _playbackState.update { state -> state.copy(durationMs = dur) }
                    }
                }
                delay(300L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    companion object {
        const val TAG = "StreamExtractor"
    }
}
