package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadedTrackEntity
import com.example.model.DownloadInfo
import com.example.model.DownloadStatus
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithTracks
import com.example.model.Track
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalResonysTokens

private sealed interface LibraryDetailView {
    data object Root : LibraryDetailView
    data object Favorites : LibraryDetailView
    data object Recent : LibraryDetailView
    data object Downloads : LibraryDetailView
    data object Local : LibraryDetailView
    data class PlaylistDetail(val playlistId: Long) : LibraryDetailView
}

@Composable
fun LibraryScreen(
    favoriteTracks: List<Track>,
    recentTracks: List<Track>,
    downloadedTracks: List<Track>,
    downloadQueueItems: List<DownloadedTrackEntity>,
    downloadsMap: Map<String, DownloadInfo>,
    localTracks: List<Track>,
    playlists: List<PlaylistWithTracks>,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    bottomPadding: PaddingValues,
    onRequestLocalMusic: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track, String?, (() -> Unit)?) -> Unit,
    onRetryDownload: (DownloadedTrackEntity) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDismissFailedDownload: (String) -> Unit,
    onRequestDeleteDownload: (Track) -> Unit,
    onCreatePlaylist: (name: String, description: String) -> Unit,
    onRenamePlaylist: (playlistId: Long, name: String, description: String) -> Unit,
    onDeletePlaylist: (playlistId: Long) -> Unit,
    onRemoveTrackFromPlaylist: (playlistId: Long, trackId: String) -> Unit,
    onClearHistory: () -> Unit
) {
    val tokens = LocalResonysTokens.current
    var detailView by remember { mutableStateOf<LibraryDetailView>(LibraryDetailView.Root) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<PlaylistWithTracks?>(null) }

    val totalDownloadBytes = remember(downloadsMap, downloadedTracks) {
        val validIds = downloadedTracks.mapTo(mutableSetOf()) { it.id }
        downloadsMap.values
            .filter { it.status == DownloadStatus.COMPLETED && it.trackId in validIds }
            .sumOf { it.fileSizeBytes }
    }

    val activeQueueCount = remember(downloadQueueItems) {
        downloadQueueItems.count {
            it.status == DownloadStatus.QUEUED.name || it.status == DownloadStatus.DOWNLOADING.name
        }
    }

    if (detailView != LibraryDetailView.Root) {
        BackHandler { detailView = LibraryDetailView.Root }
    }

    when (val currentView = detailView) {
        LibraryDetailView.Root -> {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("library_screen"),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 12.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "library_header", contentType = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pustaka",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Favorit, unduhan, riwayat, dan playlist",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("new_playlist_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Playlist")
                        }
                    }
                }

                item(key = "library_summary_row_1", contentType = "summary_grid") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LibrarySummaryCard(
                            title = "Favorit",
                            subtitle = "${favoriteTracks.size} lagu",
                            icon = Icons.Rounded.Favorite,
                            iconTint = tokens.heartColor,
                            onClick = { detailView = LibraryDetailView.Favorites },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_favorites_card")
                        )
                        LibrarySummaryCard(
                            title = "Baru Diputar",
                            subtitle = "${recentTracks.size} riwayat",
                            icon = Icons.Rounded.History,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = { detailView = LibraryDetailView.Recent },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_recent_card")
                        )
                    }
                }

                item(key = "library_summary_row_2", contentType = "summary_grid") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val downloadsSubtitle = when {
                            activeQueueCount > 0 -> "${downloadedTracks.size} selesai • $activeQueueCount proses"
                            downloadedTracks.isEmpty() -> "Belum ada lagu"
                            else -> "${downloadedTracks.size} lagu • ${formatFileSize(totalDownloadBytes)}"
                        }
                        LibrarySummaryCard(
                            title = "Unduhan",
                            subtitle = downloadsSubtitle,
                            icon = Icons.Rounded.DownloadDone,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = { detailView = LibraryDetailView.Downloads },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_downloads_card")
                        )
                        LibrarySummaryCard(
                            title = "Musik Lokal",
                            subtitle = if (hasAudioPermission) {
                                "${localTracks.size} file"
                            } else {
                                "Ketuk untuk izin"
                            },
                            icon = Icons.Rounded.FolderOpen,
                            iconTint = MaterialTheme.colorScheme.secondary,
                            onClick = {
                                if (hasAudioPermission) {
                                    detailView = LibraryDetailView.Local
                                } else {
                                    onRequestLocalMusic()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_local_card")
                        )
                    }
                }

                item(key = "library_playlists_title", contentType = "section_title") {
                    Text(
                        text = "Playlist Saya (${playlists.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (playlists.isEmpty()) {
                    item(key = "library_playlists_empty", contentType = "empty_card") {
                        GlassCard(
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Belum ada playlist",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Tekan tombol + Playlist untuk membuat koleksi pribadimu.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist_card" }
                    ) { playlist ->
                        GlassCard(
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { detailView = LibraryDetailView.PlaylistDetail(playlist.id) }
                                .testTag("playlist_card_${playlist.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(
                                    track = playlist.tracks.firstOrNull(),
                                    size = 56.dp,
                                    cornerRadius = 14.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${playlist.tracks.size} lagu" +
                                            if (playlist.description.isNotBlank()) " • ${playlist.description}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { editingPlaylist = playlist },
                                    modifier = Modifier.testTag("edit_playlist_${playlist.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Ubah playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        LibraryDetailView.Favorites -> {
            TrackCollectionDetailView(
                title = "Lagu Favorit",
                subtitle = "${favoriteTracks.size} lagu disimpan",
                emptyMessage = "Belum ada lagu favorit. Buka menu titik 3 pada lagu untuk menyimpannya di sini.",
                tracks = favoriteTracks,
                downloadsMap = downloadsMap,
                playbackState = playbackState,
                bottomPadding = bottomPadding,
                onBack = { detailView = LibraryDetailView.Root },
                onPlayTrack = onPlayTrack,
                onMoreClick = { track -> onMoreClick(track, null, null) }
            )
        }

        LibraryDetailView.Recent -> {
            TrackCollectionDetailView(
                title = "Baru Diputar",
                subtitle = "${recentTracks.size} riwayat terakhir",
                emptyMessage = "Belum ada riwayat putar. Mulai dengarkan lagu dari Beranda.",
                tracks = recentTracks,
                downloadsMap = downloadsMap,
                playbackState = playbackState,
                bottomPadding = bottomPadding,
                trailingHeaderAction = if (recentTracks.isNotEmpty()) {
                    {
                        TextButton(onClick = onClearHistory) {
                            Text("Hapus")
                        }
                    }
                } else null,
                onBack = { detailView = LibraryDetailView.Root },
                onPlayTrack = onPlayTrack,
                onMoreClick = { track -> onMoreClick(track, null, null) }
            )
        }

        LibraryDetailView.Downloads -> {
            DownloadsDetailView(
                downloadedTracks = downloadedTracks,
                downloadQueueItems = downloadQueueItems,
                downloadsMap = downloadsMap,
                totalDownloadBytes = totalDownloadBytes,
                playbackState = playbackState,
                bottomPadding = bottomPadding,
                onBack = { detailView = LibraryDetailView.Root },
                onPlayTrack = onPlayTrack,
                onMoreClick = { track ->
                    onMoreClick(
                        track,
                        "Hapus Unduhan Offline"
                    ) { onRequestDeleteDownload(track) }
                },
                onRetryDownload = onRetryDownload,
                onCancelDownload = onCancelDownload,
                onDismissFailedDownload = onDismissFailedDownload
            )
        }

        LibraryDetailView.Local -> {
            TrackCollectionDetailView(
                title = "Musik Lokal",
                subtitle = "${localTracks.size} file audio perangkat",
                emptyMessage = "Tidak ada file musik lokal yang ditemukan di perangkat ini.",
                tracks = localTracks,
                downloadsMap = downloadsMap,
                playbackState = playbackState,
                bottomPadding = bottomPadding,
                onBack = { detailView = LibraryDetailView.Root },
                onPlayTrack = onPlayTrack,
                onMoreClick = { track -> onMoreClick(track, null, null) }
            )
        }

        is LibraryDetailView.PlaylistDetail -> {
            val playlist = playlists.firstOrNull { it.id == currentView.playlistId }
            if (playlist == null) {
                detailView = LibraryDetailView.Root
            } else {
                TrackCollectionDetailView(
                    title = playlist.name,
                    subtitle = playlist.description.ifBlank { "${playlist.tracks.size} lagu" },
                    emptyMessage = "Playlist ini masih kosong. Buka menu titik 3 pada lagu untuk menambahkannya.",
                    tracks = playlist.tracks,
                    downloadsMap = downloadsMap,
                    playbackState = playbackState,
                    bottomPadding = bottomPadding,
                    trailingHeaderAction = {
                        Row {
                            IconButton(onClick = { editingPlaylist = playlist }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Ubah playlist"
                                )
                            }
                            IconButton(onClick = {
                                onDeletePlaylist(playlist.id)
                                detailView = LibraryDetailView.Root
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Hapus playlist"
                                )
                            }
                        }
                    },
                    onBack = { detailView = LibraryDetailView.Root },
                    onPlayTrack = onPlayTrack,
                    onMoreClick = { track ->
                        onMoreClick(
                            track,
                            "Keluarkan dari Playlist"
                        ) { onRemoveTrackFromPlaylist(playlist.id, track.id) }
                    }
                )
            }
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreateDialog = false
            }
        )
    }

    editingPlaylist?.let { pl ->
        CreatePlaylistDialog(
            initialName = pl.name,
            initialDescription = pl.description,
            titleText = "Ubah Playlist",
            confirmLabel = "Perbarui",
            onDismiss = { editingPlaylist = null },
            onConfirm = { name, desc ->
                onRenamePlaylist(pl.id, name, desc)
                editingPlaylist = null
            }
        )
    }
}

@Composable
private fun DownloadsDetailView(
    downloadedTracks: List<Track>,
    downloadQueueItems: List<DownloadedTrackEntity>,
    downloadsMap: Map<String, DownloadInfo>,
    totalDownloadBytes: Long,
    playbackState: PlaybackUiState,
    bottomPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track) -> Unit,
    onRetryDownload: (DownloadedTrackEntity) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDismissFailedDownload: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("downloads_screen"),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "downloads_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Unduhan",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (downloadedTracks.isEmpty()) {
                            "Hanya lagu tersimpan penuh yang tampil di sini"
                        } else {
                            "${downloadedTracks.size} lagu • ${formatFileSize(totalDownloadBytes)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (downloadQueueItems.isNotEmpty()) {
            item(key = "downloads_queue_title", contentType = "section_title") {
                Text(
                    text = "Status Unduhan (${downloadQueueItems.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            items(
                items = downloadQueueItems,
                key = { "dl_status_${it.trackId}" },
                contentType = { "download_status_card" }
            ) { item ->
                DownloadStatusRowCard(
                    item = item,
                    onRetry = { onRetryDownload(item) },
                    onCancel = { onCancelDownload(item.trackId) },
                    onDismiss = { onDismissFailedDownload(item.trackId) }
                )
            }
        }

        item(key = "downloads_saved_title", contentType = "section_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tersimpan Offline (${downloadedTracks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (downloadedTracks.isNotEmpty()) {
                    TextButton(onClick = { onPlayTrack(downloadedTracks.first(), downloadedTracks) }) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Putar Semua")
                    }
                }
            }
        }

        if (downloadedTracks.isEmpty()) {
            item(key = "downloads_empty", contentType = "empty_card") {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                ) {
                    Text(
                        text = "Belum ada file lagu yang tersimpan penuh di perangkat. Tekan menu titik 3 pada lagu lalu pilih Unduh Lagu.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(22.dp)
                    )
                }
            }
        } else {
            items(
                items = downloadedTracks,
                key = { "dl_done_${it.id}" },
                contentType = { "track_row" }
            ) { track ->
                val info = downloadsMap[track.id]
                val sizeLabel = if (info != null && info.fileSizeBytes > 0L) {
                    formatFileSize(info.fileSizeBytes)
                } else {
                    "Tersimpan"
                }
                TrackRowItem(
                    track = track,
                    isCurrent = playbackState.currentTrack?.id == track.id,
                    isPlaying = playbackState.currentTrack?.id == track.id && playbackState.isPlaying,
                    downloadInfo = info,
                    extraSubtitle = sizeLabel,
                    onPlay = { onPlayTrack(track, downloadedTracks) },
                    onMoreClick = { onMoreClick(track) }
                )
            }
        }
    }
}

@Composable
private fun DownloadStatusRowCard(
    item: DownloadedTrackEntity,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.FAILED)
    GlassCard(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .testTag("download_status_card_${item.trackId}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (status) {
                        DownloadStatus.QUEUED -> Icons.Rounded.Schedule
                        DownloadStatus.DOWNLOADING -> Icons.Rounded.DownloadDone
                        DownloadStatus.FAILED -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.DownloadDone
                    },
                    contentDescription = null,
                    tint = if (status == DownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (status) {
                            DownloadStatus.QUEUED -> "Status: Dalam antrean menunggu jaringan"
                            DownloadStatus.DOWNLOADING -> if (item.progressPercent > 0) {
                                "Status: Mengunduh ${item.progressPercent}%"
                            } else {
                                "Status: Menyiapkan unduhan..."
                            }
                            DownloadStatus.FAILED -> "Gagal: ${item.errorMessage ?: "Kesalahan tidak diketahui"}"
                            DownloadStatus.COMPLETED -> "Berhasil tersimpan offline"
                            DownloadStatus.NOT_DOWNLOADED -> "Belum diunduh"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.testTag("cancel_dl_${item.trackId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Batalkan unduhan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    DownloadStatus.FAILED -> {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("retry_dl_${item.trackId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Coba unduh lagi",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("dismiss_dl_${item.trackId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus status gagal",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    else -> Unit
                }
            }

            if (status == DownloadStatus.DOWNLOADING) {
                Spacer(modifier = Modifier.height(8.dp))
                if (item.progressPercent > 0) {
                    LinearProgressIndicator(
                        progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                        gapSize = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                    )
                } else {
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
        }
    }
}

@Composable
private fun LibrarySummaryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Surface(
                shape = CircleShape,
                color = iconTint.copy(alpha = 0.14f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrackCollectionDetailView(
    title: String,
    subtitle: String,
    emptyMessage: String,
    tracks: List<Track>,
    downloadsMap: Map<String, DownloadInfo>,
    playbackState: PlaybackUiState,
    bottomPadding: PaddingValues,
    trailingHeaderAction: (@Composable () -> Unit)? = null,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "collection_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                trailingHeaderAction?.invoke()
            }
        }

        if (tracks.isNotEmpty()) {
            item(key = "collection_play_all", contentType = "action_row") {
                Button(
                    onClick = { onPlayTrack(tracks.first(), tracks) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Putar Semua")
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "collection_empty", contentType = "empty_card") {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = emptyMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(
                items = tracks,
                key = { it.id },
                contentType = { "track_row" }
            ) { track ->
                TrackRowItem(
                    track = track,
                    isCurrent = playbackState.currentTrack?.id == track.id,
                    isPlaying = playbackState.currentTrack?.id == track.id && playbackState.isPlaying,
                    downloadInfo = downloadsMap[track.id],
                    onPlay = { onPlayTrack(track, tracks) },
                    onMoreClick = { onMoreClick(track) }
                )
            }
        }
    }
}
