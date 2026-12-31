package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.model.AppThemeMode
import com.example.model.DownloadInfo
import com.example.model.DownloadStatus
import com.example.model.PlaylistWithTracks
import com.example.model.Track
import com.example.model.TrackSource
import com.example.ui.theme.DarkBgTop
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.LightBgBottom
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.LocalResonysTokens
import com.example.ui.theme.SpotifyBgBottom
import com.example.ui.theme.SpotifyPrimary
import java.util.Locale

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale("id", "ID"), "%.1f MB", mb)
        else -> String.format(Locale("id", "ID"), "%.0f KB", kb.coerceAtLeast(1.0))
    }
}

@Composable
fun ResonysBackground(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val tokens = LocalResonysTokens.current
    val bgModifier = if (tokens.useAmbientGlow) {
        modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(tokens.bgTop, tokens.bgBottom)
                )
            )
            .drawBehind {
                val radiusPrimary = size.maxDimension * 0.58f
                val radiusSecondary = size.maxDimension * 0.50f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.glowPrimary, Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.08f),
                        radius = radiusPrimary
                    ),
                    radius = radiusPrimary,
                    center = Offset(size.width * 0.14f, size.height * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tokens.glowSecondary, Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.72f),
                        radius = radiusSecondary
                    ),
                    radius = radiusSecondary,
                    center = Offset(size.width * 0.90f, size.height * 0.72f)
                )
            }
    } else {
        modifier
            .fillMaxSize()
            .background(tokens.bgBottom)
    }

    Box(modifier = bgModifier) {
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = LocalResonysTokens.current.glassCard,
    shadowElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalResonysTokens.current
    val border = remember(tokens.isLiquidGlass, tokens.glassBorder, tokens.glassHairline) {
        if (tokens.isLiquidGlass) {
            BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(tokens.glassBorder, tokens.glassHairline)
                )
            )
        } else {
            BorderStroke(1.dp, tokens.glassHairline)
        }
    }
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        border = border,
        shadowElevation = shadowElevation,
        tonalElevation = 0.dp
    ) {
        Column(content = content)
    }
}

@Composable
fun TrackArtwork(
    track: Track?,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val sizePx = remember(size, density) { with(density) { size.roundToPx().coerceAtLeast(1) } }
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val previewPainter = if (LocalInspectionMode.current && track?.localArtworkRes != null) {
        painterResource(track.localArtworkRes)
    } else {
        null
    }
    val rawModel: Any? = track?.localArtworkRes ?: track?.artworkUri

    val imageRequest = remember(context, rawModel, sizePx) {
        if (rawModel == null) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(rawModel)
                .size(sizePx)
                .precision(Precision.EXACT)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = track?.let { "Sampul album ${it.title}" } ?: "Sampul album",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = "Tanpa sampul album",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

/**
 * Indikator bar equalizer ringan (tanpa infinite animation berulang agar scroll tetap hemat GPU).
 */
@Composable
fun PlayingBarsIndicator(
    color: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val heights = if (isPlaying) listOf(0.55f, 1.0f, 0.7f) else listOf(0.32f, 0.50f, 0.32f)
    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp * frac)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun DownloadStatusIconButton(
    downloadInfo: DownloadInfo?,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 20.dp
) {
    val status = downloadInfo?.status ?: DownloadStatus.NOT_DOWNLOADED
    IconButton(
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        when (status) {
            DownloadStatus.QUEUED -> {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = "Dalam antrean unduhan, ketuk untuk batal",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(iconSize)
                )
            }

            DownloadStatus.DOWNLOADING -> {
                val progress = downloadInfo?.progressPercent ?: 0
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                    if (progress in 1..99) {
                        CircularProgressIndicator(
                            progress = { progress / 100f },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outlineVariant,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            DownloadStatus.COMPLETED -> {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Sudah diunduh",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(iconSize)
                )
            }

            DownloadStatus.FAILED -> {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Unduhan gagal, ketuk untuk coba lagi",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(iconSize)
                )
            }

            DownloadStatus.NOT_DOWNLOADED -> {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = "Unduh lagu",
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
fun TrackRowItem(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloadInfo: DownloadInfo? = null,
    extraSubtitle: String? = null,
    rank: Int? = null
) {
    val tokens = LocalResonysTokens.current
    val rowBg = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.45f else 0.6f)
    } else {
        Color.Transparent
    }

    val statusSuffix = when (downloadInfo?.status) {
        DownloadStatus.QUEUED -> " • Antre"
        DownloadStatus.DOWNLOADING -> if (downloadInfo.progressPercent > 0) " • ${downloadInfo.progressPercent}%" else " • Mengunduh"
        DownloadStatus.COMPLETED -> if (extraSubtitle == null) " • Tersimpan" else ""
        DownloadStatus.FAILED -> " • Gagal"
        else -> ""
    }

    val durationText = extraSubtitle ?: track.durationMs.takeIf { it > 1_000L }?.let(::formatDuration)
    val metaLine = buildString {
        if (!durationText.isNullOrBlank()) append(durationText)
        append(statusSuffix)
    }.removePrefix(" • ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .clickable(onClick = onPlay)
            .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
            .testTag("track_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3 || isCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .width(24.dp)
                    .padding(end = 2.dp),
                textAlign = TextAlign.Center
            )
        }

        Box(contentAlignment = Alignment.Center) {
            TrackArtwork(track = track, size = 50.dp, cornerRadius = 11.dp)
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    PlayingBarsIndicator(
                        color = Color.White,
                        isPlaying = isPlaying
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (metaLine.isNotEmpty()) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (downloadInfo?.status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1
                    )
                }
            }
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.testTag("track_more_btn_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Menu aksi lagu ${track.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsBottomSheet(
    track: Track,
    isFavorite: Boolean,
    downloadInfo: DownloadInfo?,
    onDownloadClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null
) {
    val canShowDownload = track.source == TrackSource.STREAM || downloadInfo?.status == DownloadStatus.COMPLETED
    val status = downloadInfo?.status ?: DownloadStatus.NOT_DOWNLOADED

    val (downloadTitle, downloadSubtitle, downloadIcon, downloadTint) = when (status) {
        DownloadStatus.QUEUED -> ActionRowSpec(
            title = "Batalkan Antrean Unduhan",
            subtitle = "Menunggu giliran unduhan",
            icon = Icons.Rounded.Schedule,
            tint = MaterialTheme.colorScheme.primary
        )
        DownloadStatus.DOWNLOADING -> ActionRowSpec(
            title = "Batalkan Unduhan",
            subtitle = if ((downloadInfo?.progressPercent ?: 0) > 0) {
                "Mengunduh ${downloadInfo?.progressPercent}%"
            } else {
                "Sedang mengunduh..."
            },
            icon = Icons.Outlined.Download,
            tint = MaterialTheme.colorScheme.primary
        )
        DownloadStatus.COMPLETED -> ActionRowSpec(
            title = "Hapus Unduhan Offline",
            subtitle = buildString {
                append("Berhasil tersimpan")
                if ((downloadInfo?.fileSizeBytes ?: 0L) > 0L) {
                    append(" • ")
                    append(formatFileSize(downloadInfo?.fileSizeBytes ?: 0L))
                }
            },
            icon = Icons.Rounded.DownloadDone,
            tint = MaterialTheme.colorScheme.primary
        )
        DownloadStatus.FAILED -> ActionRowSpec(
            title = "Coba Unduh Ulang",
            subtitle = "Gagal: ${downloadInfo?.errorMessage ?: "Terjadi kesalahan"}",
            icon = Icons.Rounded.ErrorOutline,
            tint = MaterialTheme.colorScheme.error
        )
        DownloadStatus.NOT_DOWNLOADED -> ActionRowSpec(
            title = "Unduh Lagu",
            subtitle = "Simpan offline ke perangkat",
            icon = Icons.Outlined.Download,
            tint = MaterialTheme.colorScheme.onSurface
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                TrackArtwork(track = track, size = 50.dp, cornerRadius = 12.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(6.dp))

            if (canShowDownload) {
                SheetActionRow(
                    icon = downloadIcon,
                    iconTint = downloadTint,
                    title = downloadTitle,
                    subtitle = downloadSubtitle,
                    subtitleIsError = status == DownloadStatus.FAILED,
                    testTag = "sheet_download_btn_${track.id}",
                    onClick = {
                        onDismiss()
                        onDownloadClick()
                    }
                )
            }

            SheetActionRow(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                iconTint = if (isFavorite) LocalResonysTokens.current.heartColor else MaterialTheme.colorScheme.onSurface,
                title = if (isFavorite) "Hapus dari Favorit" else "Tambahkan ke Favorit",
                subtitle = if (isFavorite) "Lagu ada di daftar favorit" else "Simpan ke daftar favorit Anda",
                testTag = "sheet_fav_btn_${track.id}",
                onClick = {
                    onDismiss()
                    onToggleFavorite()
                }
            )

            SheetActionRow(
                icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                iconTint = MaterialTheme.colorScheme.onSurface,
                title = "Tambah ke Playlist",
                subtitle = "Masukkan lagu ke koleksi playlist",
                testTag = "sheet_playlist_btn_${track.id}",
                onClick = {
                    onDismiss()
                    onAddToPlaylist()
                }
            )

            if (onRemove != null && !removeLabel.isNullOrBlank()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
                SheetActionRow(
                    icon = if (removeLabel.contains("unduh", ignoreCase = true)) {
                        Icons.Rounded.DeleteOutline
                    } else {
                        Icons.Rounded.RemoveCircleOutline
                    },
                    iconTint = MaterialTheme.colorScheme.error,
                    title = removeLabel,
                    subtitle = null,
                    testTag = "sheet_remove_btn_${track.id}",
                    onClick = {
                        onDismiss()
                        onRemove()
                    }
                )
            }
        }
    }
}

private data class ActionRowSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color
)

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String?,
    testTag: String,
    onClick: () -> Unit,
    subtitleIsError: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (subtitleIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ConfirmDeleteDownloadDialog(
    trackTitle: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Unduhan?") },
        text = {
            Text("File offline \"$trackTitle\" akan dihapus dari perangkat ini. Anda tetap bisa memutar atau mengunduhnya lagi saat online.")
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_download_btn")
            ) {
                Text("Hapus")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePickerSheet(
    currentMode: AppThemeMode,
    onSelectMode: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalResonysTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Pilih Tema Tampilan",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Pilihan tema tersimpan otomatis di perangkat Anda.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            AppThemeMode.entries.forEach { mode ->
                val isSelected = mode == currentMode
                val (swatchBg, swatchAccent) = when (mode) {
                    AppThemeMode.LIGHT_CLEAN -> LightBgBottom to LightPrimary
                    AppThemeMode.DARK_GLASS -> DarkBgTop to DarkPrimary
                    AppThemeMode.SPOTIFY -> SpotifyBgBottom to SpotifyPrimary
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            onSelectMode(mode)
                            onDismiss()
                        }
                        .testTag("theme_option_${mode.name.lowercase()}"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else tokens.glassHairline
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(swatchBg)
                                .border(1.dp, Color.Gray.copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(swatchAccent)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Tema aktif",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    initialName: String = "",
    initialDescription: String = "",
    titleText: String = "Buat Playlist Baru",
    confirmLabel: String = "Simpan",
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = titleText, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        showError = false
                    },
                    label = { Text("Nama playlist") },
                    placeholder = { Text("Contoh: Fokus Malam") },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("Nama playlist tidak boleh kosong") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi (opsional)") },
                    placeholder = { Text("Suasana atau cerita playlist") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        showError = true
                    } else {
                        onConfirm(name.trim(), description.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_playlist_button")
            ) {
                Text(confirmLabel)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: Track,
    playlists: List<PlaylistWithTracks>,
    onSelectPlaylist: (PlaylistWithTracks) -> Unit,
    onCreateNewPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Tambah ke Playlist",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${track.title} • ${track.artist}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onCreateNewPlaylist)
                    .testTag("create_playlist_from_sheet"),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Buat Playlist Baru",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            if (playlists.isEmpty()) {
                Text(
                    text = "Belum ada playlist. Buat playlist pertamamu di atas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((playlists.size.coerceAtMost(5) * 64).dp)
                ) {
                    items(
                        items = playlists,
                        key = { it.id },
                        contentType = { "playlist_sheet_item" }
                    ) { playlist ->
                        val contains = playlist.tracks.any { it.id == track.id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelectPlaylist(playlist)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    text = "${playlist.tracks.size} lagu",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (contains) {
                                Text(
                                    text = "Ada",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
