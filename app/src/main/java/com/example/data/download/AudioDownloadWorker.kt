package com.example.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.ResonysDatabase
import com.example.data.remote.NewPipeManager
import com.example.data.remote.NewPipeOkHttpDownloader
import com.example.data.remote.UserFriendlyStreamException
import com.example.data.remote.YouTubeStreamExtractor
import com.example.model.DownloadStatus
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Worker unduhan audio offline menggunakan WorkManager.
 * Siklus status di Room: QUEUED -> DOWNLOADING -> COMPLETED / FAILED (beserta alasan).
 * File hanya masuk status COMPLETED jika benar-benar tersimpan penuh dan berukuran > 0 byte.
 */
class AudioDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Lagu" }
        val artist = inputData.getString(KEY_ARTIST).orEmpty().ifBlank { "Artis" }
        val album = inputData.getString(KEY_ALBUM).orEmpty()
        val durationMs = inputData.getLong(KEY_DURATION_MS, 0L)
        val artworkUri = inputData.getString(KEY_ARTWORK_URI)
        val mediaUri = inputData.getString(KEY_MEDIA_URI) ?: return@withContext Result.failure()

        val dao = ResonysDatabase.getInstance(applicationContext).musicDao()
        val downloadsDir = DownloadHelper.getDownloadsDir(applicationContext)
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val partFile = File(downloadsDir, "$safeName.part")
        val notifId = NOTIFICATION_BASE_ID + (trackId.hashCode() and 0x7FFF)

        ensureNotificationChannel(applicationContext)

        try {
            dao.upsertDownload(
                DownloadedTrackEntity(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    artworkUri = artworkUri,
                    mediaUri = mediaUri,
                    localFilePath = "",
                    mimeType = null,
                    fileSizeBytes = 0L,
                    status = DownloadStatus.DOWNLOADING.name,
                    progressPercent = 0,
                    errorMessage = null,
                    workRequestId = id.toString(),
                    downloadedAt = System.currentTimeMillis()
                )
            )
            postProgressNotification(notifId, title, artist, 0, indeterminate = true)

            val track = Track(
                id = trackId,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                mediaUri = mediaUri,
                artworkUri = artworkUri,
                source = TrackSource.STREAM
            )

            // 1. Ambil URL audio baru tepat saat mengunduh
            val extractor = YouTubeStreamExtractor()
            val extracted = extractor.extractStream(track).getOrThrow()

            if (isStopped) {
                cleanupCanceled(dao, trackId, partFile, notifId)
                return@withContext Result.failure()
            }

            val ext = extensionFromMime(extracted.mimeType)
            val finalFile = File(downloadsDir, "$safeName.$ext")
            if (partFile.exists()) partFile.delete()

            val requestBuilder = Request.Builder()
                .url(extracted.streamUrl)
                .header("User-Agent", NewPipeOkHttpDownloader.DEFAULT_USER_AGENT)
            extracted.headers.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true)) {
                    requestBuilder.header(k, v)
                }
            }

            // 2. Stream audio ke file sementara .part
            var totalBytesRead = 0L
            NewPipeManager.okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Server menolak unduhan (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Respons audio kosong")
                val contentLength = body.contentLength()
                var lastReportedProgress = -1
                var lastReportTimeMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (isStopped) {
                                throw CancellationException("Unduhan dibatalkan pengguna")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalBytesRead += read

                            val now = System.currentTimeMillis()
                            val progress = if (contentLength > 0L) {
                                ((totalBytesRead * 100L) / contentLength).toInt().coerceIn(0, 99)
                            } else {
                                -1
                            }

                            val shouldReport = (progress >= 0 && progress - lastReportedProgress >= 5) ||
                                (now - lastReportTimeMs >= 500L)
                            if (shouldReport) {
                                lastReportedProgress = progress.coerceAtLeast(0)
                                lastReportTimeMs = now
                                val safeProgress = progress.coerceAtLeast(0)
                                setProgressAsync(workDataOf(KEY_PROGRESS to safeProgress))
                                dao.updateDownloadProgress(
                                    trackId = trackId,
                                    status = DownloadStatus.DOWNLOADING.name,
                                    progress = safeProgress,
                                    errorMessage = null
                                )
                                postProgressNotification(
                                    notifId = notifId,
                                    title = title,
                                    artist = artist,
                                    progress = safeProgress,
                                    indeterminate = progress < 0
                                )
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (totalBytesRead <= 0L || !partFile.exists() || partFile.length() <= 0L) {
                throw IOException("File unduhan kosong atau tidak lengkap")
            }

            // 3. Rename atomik .part -> file final setelah selesai penuh
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val savedSize = finalFile.length()
            if (!finalFile.exists() || savedSize <= 0L) {
                if (finalFile.exists()) finalFile.delete()
                throw IOException("Gagal menyimpan file ke penyimpanan aplikasi")
            }

            dao.upsertDownload(
                DownloadedTrackEntity(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    artworkUri = artworkUri,
                    mediaUri = mediaUri,
                    localFilePath = finalFile.absolutePath,
                    mimeType = extracted.mimeType,
                    fileSizeBytes = savedSize,
                    status = DownloadStatus.COMPLETED.name,
                    progressPercent = 100,
                    errorMessage = null,
                    workRequestId = null,
                    downloadedAt = System.currentTimeMillis()
                )
            )
            postCompleteNotification(notifId, title, artist)
            Result.success()
        } catch (ce: CancellationException) {
            Log.i(TAG, "Unduhan dibatalkan: $title ($trackId)")
            cleanupCanceled(dao, trackId, partFile, notifId)
            Result.failure()
        } catch (e: Exception) {
            val failureReason = resolveFailureReason(e)
            Log.e(
                TAG,
                "Gagal unduh lagu: $title | URL: $mediaUri | Exception: ${e::class.java.name} | Alasan: $failureReason",
                e
            )
            if (partFile.exists()) {
                partFile.delete()
            }
            // Simpan status FAILED beserta alasannya agar pengguna bisa melihat dan mencoba ulang
            dao.upsertDownload(
                DownloadedTrackEntity(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    artworkUri = artworkUri,
                    mediaUri = mediaUri,
                    localFilePath = "",
                    mimeType = null,
                    fileSizeBytes = 0L,
                    status = DownloadStatus.FAILED.name,
                    progressPercent = 0,
                    errorMessage = failureReason,
                    workRequestId = null,
                    downloadedAt = System.currentTimeMillis()
                )
            )
            postFailureNotification(notifId, title, failureReason)
            Result.failure(workDataOf(KEY_ERROR to failureReason))
        }
    }

    private fun resolveFailureReason(error: Throwable): String {
        if (YouTubeStreamExtractor.isSignInConfirmNotBotException(error)) {
            return YouTubeStreamExtractor.BOT_BLOCKED_MESSAGE
        }
        val friendlyMsg = error.message
        if (error is UserFriendlyStreamException && !friendlyMsg.isNullOrBlank()) {
            return friendlyMsg
        }
        val className = error::class.java.simpleName.ifBlank { error::class.java.name }
        val detail = friendlyMsg?.takeIf { it.isNotBlank() }
        return if (detail != null) "$detail ($className)" else "Gagal mengunduh ($className)"
    }

    private suspend fun cleanupCanceled(
        dao: com.example.data.local.MusicDao,
        trackId: String,
        partFile: File,
        notifId: Int
    ) {
        if (partFile.exists()) {
            partFile.delete()
        }
        dao.deleteDownloadById(trackId)
        NotificationManagerCompat.from(applicationContext).cancel(notifId)
    }

    private fun extensionFromMime(mimeType: String?): String {
        val lower = mimeType?.lowercase().orEmpty()
        return when {
            lower.contains("mp4") || lower.contains("m4a") || lower.contains("aac") -> "m4a"
            lower.contains("opus") -> "opus"
            lower.contains("webm") -> "webm"
            lower.contains("mpeg") || lower.contains("mp3") -> "mp3"
            else -> "m4a"
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postProgressNotification(
        notifId: Int,
        title: String,
        artist: String,
        progress: Int,
        indeterminate: Boolean
    ) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_resonys_bars)
            .setContentTitle("Mengunduh: $title")
            .setContentText(if (indeterminate) artist else "$artist • $progress%")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress.coerceIn(0, 100), indeterminate)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
    }

    private fun postCompleteNotification(notifId: Int, title: String, artist: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_resonys_bars)
            .setContentTitle("Unduhan selesai")
            .setContentText("$title • $artist")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
    }

    private fun postFailureNotification(notifId: Int, title: String, reason: String) {
        if (!canPostNotifications()) return
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_resonys_bars)
            .setContentTitle("Unduhan gagal: $title")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
    }

    companion object {
        const val TAG = "StreamExtractor"
        const val CHANNEL_ID = "resonys_downloads"
        const val NOTIFICATION_BASE_ID = 4200
        const val KEY_TRACK_ID = "track_id"
        const val KEY_TITLE = "title"
        const val KEY_ARTIST = "artist"
        const val KEY_ALBUM = "album"
        const val KEY_DURATION_MS = "duration_ms"
        const val KEY_ARTWORK_URI = "artwork_uri"
        const val KEY_MEDIA_URI = "media_uri"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Unduhan Lagu",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progres dan status unduhan lagu offline Resonys"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
