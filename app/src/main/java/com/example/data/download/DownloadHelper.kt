package com.example.data.download

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.local.DownloadedTrackEntity
import com.example.data.local.MusicDao
import com.example.model.DownloadStatus
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Pengelola unduhan offline berbasis WorkManager dan penyimpanan internal khusus aplikasi.
 * Semua operasi file dan database dijalankan di Dispatchers.IO.
 */
class DownloadHelper(
    private val context: Context,
    private val dao: MusicDao
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    suspend fun enqueueDownload(track: Track) = withContext(Dispatchers.IO) {
        if (track.source != TrackSource.STREAM) return@withContext
        val existing = dao.getDownloadById(track.id)
        if (existing != null &&
            existing.status == DownloadStatus.COMPLETED.name &&
            hasValidFile(existing.localFilePath)
        ) {
            return@withContext
        }

        val input = workDataOf(
            AudioDownloadWorker.KEY_TRACK_ID to track.id,
            AudioDownloadWorker.KEY_TITLE to track.title,
            AudioDownloadWorker.KEY_ARTIST to track.artist,
            AudioDownloadWorker.KEY_ALBUM to track.album,
            AudioDownloadWorker.KEY_DURATION_MS to track.durationMs,
            AudioDownloadWorker.KEY_ARTWORK_URI to track.artworkUri,
            AudioDownloadWorker.KEY_MEDIA_URI to track.mediaUri
        )

        val request = OneTimeWorkRequestBuilder<AudioDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setInputData(input)
            .addTag(uniqueWorkName(track.id))
            .build()

        // Status awal selalu QUEUED sampai Worker benar-benar mulai berjalan
        dao.upsertDownload(
            DownloadedTrackEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                artworkUri = track.artworkUri,
                mediaUri = track.mediaUri,
                localFilePath = "",
                mimeType = null,
                fileSizeBytes = 0L,
                status = DownloadStatus.QUEUED.name,
                progressPercent = 0,
                errorMessage = null,
                workRequestId = request.id.toString(),
                downloadedAt = System.currentTimeMillis()
            )
        )

        val policy = if (existing?.status == DownloadStatus.FAILED.name) {
            ExistingWorkPolicy.REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }

        workManager.enqueueUniqueWork(
            uniqueWorkName(track.id),
            policy,
            request
        )
    }

    suspend fun cancelDownload(trackId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val partFile = File(getDownloadsDir(appContext), "$safeName.part")
        if (partFile.exists()) {
            partFile.delete()
        }
        dao.deleteDownloadById(trackId)
    }

    suspend fun dismissDownloadStatus(trackId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getDownloadById(trackId) ?: return@withContext
        if (existing.status == DownloadStatus.FAILED.name) {
            dao.deleteDownloadById(trackId)
        }
    }

    suspend fun deleteDownload(trackId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        val existing = dao.getDownloadById(trackId)
        if (existing != null && existing.localFilePath.isNotBlank()) {
            val file = File(existing.localFilePath)
            if (file.exists()) file.delete()
        }
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(getDownloadsDir(appContext), "$safeName.part").takeIf { it.exists() }?.delete()
        dao.deleteDownloadById(trackId)
    }

    /**
     * Mengembalikan URI file lokal (file://...) jika lagu sudah diunduh lengkap dan file ada.
     */
    suspend fun getOfflinePlayableUri(trackId: String): String? = withContext(Dispatchers.IO) {
        val entity = dao.getDownloadById(trackId) ?: return@withContext null
        if (entity.status != DownloadStatus.COMPLETED.name || entity.localFilePath.isBlank()) {
            return@withContext null
        }
        val file = File(entity.localFilePath)
        if (file.exists() && file.isFile && file.length() > 0L) {
            Uri.fromFile(file).toString()
        } else {
            // File hilang dari penyimpanan -> bersihkan entri yatim
            dao.deleteDownloadById(trackId)
            null
        }
    }

    /**
     * Membersihkan file sementara .part dan entri COMPLETED yang filenya hilang/kosong.
     * Entri FAILED dipertahankan agar alasan kegagalan tetap bisa dilihat pengguna sampai dicoba ulang/dihapus.
     */
    suspend fun cleanupOrphanedDownloads() = withContext(Dispatchers.IO) {
        val dir = getDownloadsDir(appContext)
        dir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part") && file.isFile) {
                file.delete()
            }
        }

        val completed = dao.getDownloadsByStatus(DownloadStatus.COMPLETED.name)
        completed.forEach { entity ->
            if (!hasValidFile(entity.localFilePath)) {
                dao.deleteDownloadById(entity.trackId)
            }
        }
    }

    companion object {
        private fun uniqueWorkName(trackId: String): String = "download_track_$trackId"

        fun hasValidFile(localFilePath: String?): Boolean {
            if (localFilePath.isNullOrBlank()) return false
            val file = File(localFilePath)
            return file.exists() && file.isFile && file.length() > 0L
        }

        fun getDownloadsDir(context: Context): File {
            val dir = File(context.applicationContext.filesDir, "resonys_downloads")
            if (!dir.exists()) {
                dir.mkdirs()
            }
            return dir
        }
    }
}
