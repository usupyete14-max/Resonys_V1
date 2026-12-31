package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("SELECT * FROM cached_tracks")
    fun observeAllCachedTracks(): Flow<List<TrackEntity>>

    // Favorit
    @Query("SELECT trackId FROM favorite_tracks ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query(
        """
        SELECT c.* FROM cached_tracks c
        INNER JOIN favorite_tracks f ON c.id = f.trackId
        ORDER BY f.addedAt DESC
        """
    )
    fun observeFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun checkFavorite(trackId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorite_tracks WHERE trackId = :trackId")
    suspend fun deleteFavorite(trackId: String)

    // Riwayat baru diputar
    @Query(
        """
        SELECT c.* FROM cached_tracks c
        INNER JOIN recent_history r ON c.id = r.trackId
        ORDER BY r.playedAt DESC
        LIMIT 25
        """
    )
    fun observeRecentTracks(): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecent(recent: RecentHistoryEntity)

    @Query("DELETE FROM recent_history")
    suspend fun clearHistory()

    // Playlist
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_track_cross_ref ORDER BY addedAt ASC")
    fun observeAllPlaylistRefs(): Flow<List<PlaylistTrackCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, description = :description WHERE id = :playlistId")
    suspend fun updatePlaylist(playlistId: Long, name: String, description: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackIntoPlaylist(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

    @Query("SELECT COUNT(*) FROM playlists")
    suspend fun getPlaylistCount(): Int

    @Transaction
    suspend fun recordPlayedTrack(track: TrackEntity, playedAt: Long = System.currentTimeMillis()) {
        upsertTrack(track)
        upsertRecent(RecentHistoryEntity(trackId = track.id, playedAt = playedAt))
    }

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: Long, track: TrackEntity) {
        upsertTrack(track)
        insertTrackIntoPlaylist(PlaylistTrackCrossRef(playlistId = playlistId, trackId = track.id))
    }

    @Query("DELETE FROM favorite_tracks WHERE trackId IN (SELECT id FROM cached_tracks WHERE source = 'PREVIEW' OR id LIKE 'preview_%')")
    suspend fun deletePreviewFavorites()

    @Query("DELETE FROM recent_history WHERE trackId IN (SELECT id FROM cached_tracks WHERE source = 'PREVIEW' OR id LIKE 'preview_%')")
    suspend fun deletePreviewRecentHistory()

    @Query("DELETE FROM playlist_track_cross_ref WHERE trackId IN (SELECT id FROM cached_tracks WHERE source = 'PREVIEW' OR id LIKE 'preview_%')")
    suspend fun deletePreviewPlaylistRefs()

    @Query("DELETE FROM cached_tracks WHERE source = 'PREVIEW' OR id LIKE 'preview_%'")
    suspend fun deletePreviewCachedTracks()

    @Query(
        """
        DELETE FROM playlists
        WHERE name = 'Pilihan Santai'
          AND description = 'Koleksi awal untuk menemani waktu istirahat'
          AND NOT EXISTS (SELECT 1 FROM playlist_track_cross_ref r WHERE r.playlistId = playlists.id)
        """
    )
    suspend fun deleteEmptyLegacyDefaultPlaylist()

    @Transaction
    suspend fun purgeLegacyPreviewTracks() {
        deletePreviewFavorites()
        deletePreviewRecentHistory()
        deletePreviewPlaylistRefs()
        deletePreviewCachedTracks()
        deleteEmptyLegacyDefaultPlaylist()
    }

    // Unduhan offline
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getDownloadById(trackId: String): DownloadedTrackEntity?

    @Query("SELECT * FROM downloaded_tracks WHERE status = :status")
    suspend fun getDownloadsByStatus(status: String): List<DownloadedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadedTrackEntity)

    @Query("UPDATE downloaded_tracks SET status = :status, progressPercent = :progress, errorMessage = :errorMessage WHERE trackId = :trackId")
    suspend fun updateDownloadProgress(
        trackId: String,
        status: String,
        progress: Int,
        errorMessage: String? = null
    )

    @Query("DELETE FROM downloaded_tracks WHERE trackId = :trackId")
    suspend fun deleteDownloadById(trackId: String)

    @Query("DELETE FROM downloaded_tracks WHERE status = 'FAILED'")
    suspend fun deleteFailedDownloads()
}
