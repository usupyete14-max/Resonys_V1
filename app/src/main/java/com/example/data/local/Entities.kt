package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.Track
import com.example.model.TrackSource

@Entity(tableName = "cached_tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mediaUri: String,
    val artworkUri: String?,
    val localArtworkRes: Int?,
    val source: String,
    val sampleLrc: String?,
    val genre: String
) {
    fun toDomain(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        mediaUri = mediaUri,
        artworkUri = artworkUri,
        localArtworkRes = localArtworkRes,
        source = when (source) {
            TrackSource.LOCAL.name -> TrackSource.LOCAL
            else -> TrackSource.STREAM
        },
        sampleLrc = sampleLrc,
        genre = genre
    )

    companion object {
        fun fromDomain(track: Track): TrackEntity = TrackEntity(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            mediaUri = track.mediaUri,
            artworkUri = track.artworkUri,
            localArtworkRes = track.localArtworkRes,
            source = track.source.name,
            sampleLrc = track.sampleLrc,
            genre = track.genre
        )
    }
}

@Entity(tableName = "favorite_tracks")
data class FavoriteEntity(
    @PrimaryKey val trackId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_history")
data class RecentHistoryEntity(
    @PrimaryKey val trackId: String,
    val playedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"]), Index(value = ["trackId"])]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String?,
    val mediaUri: String,
    val localFilePath: String,
    val mimeType: String?,
    val fileSizeBytes: Long,
    val status: String,
    val progressPercent: Int,
    val errorMessage: String?,
    val workRequestId: String?,
    val downloadedAt: Long
) {
    fun toDownloadInfo(): com.example.model.DownloadInfo = com.example.model.DownloadInfo(
        trackId = trackId,
        status = runCatching { com.example.model.DownloadStatus.valueOf(status) }
            .getOrDefault(com.example.model.DownloadStatus.FAILED),
        progressPercent = progressPercent.coerceIn(0, 100),
        localFilePath = localFilePath.takeIf { it.isNotBlank() },
        fileSizeBytes = fileSizeBytes,
        errorMessage = errorMessage
    )

    fun toOfflineTrack(): Track = Track(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        mediaUri = mediaUri,
        artworkUri = artworkUri,
        localArtworkRes = null,
        source = TrackSource.LOCAL,
        genre = "Offline"
    )
}
