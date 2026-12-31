package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.data.remote.NewPipeOkHttpDownloader
import com.example.data.remote.StreamHeaderRegistry

/**
 * DataSource HTTP dinamis yang menyuntikkan header HTTP per-URL dari [StreamHeaderRegistry]
 * (User-Agent, Origin, Referer, Cookie, dll.) dan menghormati batas range chunk dari InnerTubeX
 * untuk mencegah error HTTP 403 (HttpDataSourceException) dari CDN YouTube.
 */
@OptIn(UnstableApi::class)
private class DynamicHeaderHttpDataSource(
    private val baseFactory: DefaultHttpDataSource.Factory
) : DataSource {

    private var delegate: DefaultHttpDataSource? = null
    private var lastTransferListener: TransferListener? = null
    private var activeUri: Uri? = null
    private var remainingBytes: Long = C.LENGTH_UNSET.toLong()
    private var currentDataSpec: DataSpec? = null
    private var chunkSizeLimit: Long = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        lastTransferListener = transferListener
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        close()
        currentDataSpec = dataSpec
        val url = dataSpec.uri.toString()
        val entry = StreamHeaderRegistry.get(url)

        val headers = buildMap {
            entry?.headers?.forEach { (k, v) ->
                if (k.isNotBlank() &&
                    !k.equals("Range", ignoreCase = true) &&
                    !k.equals("Host", ignoreCase = true) &&
                    !k.equals("Content-Length", ignoreCase = true)
                ) {
                    put(k, v)
                }
            }
        }
        val userAgent = headers.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
            ?: NewPipeOkHttpDownloader.DEFAULT_USER_AGENT

        val effectiveHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val httpDataSource = baseFactory
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(effectiveHeaders)
            .createDataSource()
        lastTransferListener?.let { httpDataSource.addTransferListener(it) }
        delegate = httpDataSource

        val boundedChunk = if (entry?.requireBoundedRange == true) {
            entry.rangeChunkSizeBytes.takeIf { it > 64_000L } ?: DEFAULT_BOUNDED_CHUNK_BYTES
        } else {
            0L
        }
        chunkSizeLimit = boundedChunk

        val specToOpen = if (boundedChunk > 0L) {
            val targetLength = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, boundedChunk)
            } else {
                boundedChunk
            }
            dataSpec.buildUpon().setLength(targetLength).build()
        } else {
            dataSpec
        }

        return try {
            val openedLength = httpDataSource.open(specToOpen)
            activeUri = httpDataSource.uri ?: dataSpec.uri
            remainingBytes = openedLength
            if (boundedChunk > 0L && entry?.contentLengthBytes != null && dataSpec.length == C.LENGTH_UNSET.toLong()) {
                (entry.contentLengthBytes - dataSpec.position).coerceAtLeast(0L)
            } else {
                openedLength
            }
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            Log.w(
                TAG,
                "HTTP ${e.responseCode} saat membuka stream (${entry?.engineName ?: "Default"}) | URL: ${url.take(96)}"
            )
            throw e
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val currentDelegate = delegate ?: return C.RESULT_END_OF_INPUT
        val readCount = currentDelegate.read(buffer, offset, length)
        if (readCount != C.RESULT_END_OF_INPUT) {
            if (remainingBytes != C.LENGTH_UNSET.toLong()) {
                remainingBytes -= readCount
            }
            currentDataSpec = currentDataSpec?.let { spec ->
                val nextLen = if (spec.length != C.LENGTH_UNSET.toLong()) {
                    (spec.length - readCount).coerceAtLeast(0L)
                } else {
                    C.LENGTH_UNSET.toLong()
                }
                spec.buildUpon()
                    .setPosition(spec.position + readCount)
                    .setLength(nextLen)
                    .build()
            }
            return readCount
        }

        // Untuk mode bounded range chunk, otomatis buka chunk berikutnya hingga EOF sebenarnya
        if (chunkSizeLimit > 0L) {
            val nextSpec = currentDataSpec ?: return C.RESULT_END_OF_INPUT
            val entry = StreamHeaderRegistry.get(nextSpec.uri.toString())
            val totalSize = entry?.contentLengthBytes
            if (totalSize != null && nextSpec.position >= totalSize) {
                return C.RESULT_END_OF_INPUT
            }
            if (nextSpec.length != C.LENGTH_UNSET.toLong() && nextSpec.length <= 0L) {
                return C.RESULT_END_OF_INPUT
            }
            val chunkLen = if (nextSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(nextSpec.length, chunkSizeLimit)
            } else {
                chunkSizeLimit
            }
            if (chunkLen <= 0L) return C.RESULT_END_OF_INPUT
            return try {
                currentDelegate.close()
                val reopened = currentDelegate.open(nextSpec.buildUpon().setLength(chunkLen).build())
                if (reopened == 0L) {
                    C.RESULT_END_OF_INPUT
                } else {
                    remainingBytes = reopened
                    currentDelegate.read(buffer, offset, length)
                }
            } catch (_: Exception) {
                C.RESULT_END_OF_INPUT
            }
        }
        return C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeUri ?: delegate?.uri

    override fun close() {
        runCatching { delegate?.close() }
        delegate = null
        activeUri = null
        remainingBytes = C.LENGTH_UNSET.toLong()
        currentDataSpec = null
        chunkSizeLimit = 0L
    }

    companion object {
        private const val TAG = "StreamExtractor"
        private const val DEFAULT_BOUNDED_CHUNK_BYTES = 2 * 1024 * 1024L
    }
}

/**
 * Layanan pemutaran audio latar belakang berbasis AndroidX Media3.
 * Mendukung pemutaran file lokal (MediaStore), unduhan offline,
 * dan streaming HTTP/HTTPS hasil ekstraksi dinamis InnerTubeX + NewPipeExtractor
 * lengkap dengan injeksi header per-stream, bounded range, notifikasi media, dan kontrol layar kunci.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(NewPipeOkHttpDownloader.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)

        val dynamicHttpFactory = DataSource.Factory { DynamicHeaderHttpDataSource(httpFactory) }
        val dataSourceFactory = DefaultDataSource.Factory(this, dynamicHttpFactory)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(/* minimumLoadableRetryCount = */ 4))

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
