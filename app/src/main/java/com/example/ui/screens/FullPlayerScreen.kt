package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.LrcParser
import com.example.model.DownloadInfo
import com.example.model.DownloadStatus
import com.example.model.LyricLine
import com.example.model.LyricsState
import com.example.model.PlaybackUiState
import com.example.model.RepeatModeState
import com.example.model.Track
import com.example.model.TrackSource
import com.example.ui.components.DownloadStatusIconButton
import com.example.ui.components.ResonysBackground
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalResonysTokens
import kotlinx.coroutines.flow.StateFlow

@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsState,
    isFavorite: Boolean,
    downloadInfo: DownloadInfo?,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRetryLyrics: () -> Unit
) {
    BackHandler(onBack = onCollapse)

    val track = playbackState.currentTrack ?: return
    val tokens = LocalResonysTokens.current
    var showLyrics by remember(track.id) { mutableStateOf(false) }

    val durationMs = maxOf(playbackState.durationMs, track.durationMs)
    val canDownload = track.source == TrackSource.STREAM || downloadInfo?.status == DownloadStatus.COMPLETED

    ResonysBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 22.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header atas (mendukung tarik ke bawah untuk menutup pemutar penuh)
            val density = LocalDensity.current
            val collapseThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(collapseThresholdPx, onCollapse) {
                        var totalDown = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDown = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount > 0f) totalDown += dragAmount
                            },
                            onDragEnd = {
                                if (totalDown >= collapseThresholdPx) onCollapse()
                                totalDown = 0f
                            },
                            onDragCancel = { totalDown = 0f }
                        )
                    }
                    .padding(top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("collapse_player_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Tutup pemutar penuh",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "SEDANG DIPUTAR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = track.album,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.testTag("full_player_add_playlist_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                        contentDescription = "Tambah ke playlist",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            // Segmented toggle bergaya iOS dengan indikator kapsul bergeser halus
            CoverLyricsSegmentedToggle(
                showLyrics = showLyrics,
                onSelect = { showLyrics = it },
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // Area konten utama: Cover <-> Lirik Tersinkronisasi
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = showLyrics,
                    transitionSpec = {
                        (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                            .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.96f))
                    },
                    label = "cover_lyrics_toggle"
                ) { isLyricsVisible ->
                    if (isLyricsVisible) {
                        SyncedLyricsPanel(
                            track = track,
                            lyricsState = lyricsState,
                            positionMsFlow = positionMsFlow,
                            onSeekTo = onSeekTo,
                            onRetry = onRetryLyrics
                        )
                    } else {
                        CoverShowcasePanel(
                            track = track,
                            isPlaying = playbackState.isPlaying,
                            hasSyncedLyrics = lyricsState is LyricsState.Synced,
                            onOpenLyrics = { showLyrics = true }
                        )
                    }
                }
            }

            // Info lagu + Tombol Unduh + Favorit
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (playbackState.playbackError != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = playbackState.playbackError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (canDownload) {
                    DownloadStatusIconButton(
                        downloadInfo = downloadInfo,
                        onClick = onDownloadClick,
                        testTag = "full_player_download_btn",
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconSize = 26.dp
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("full_player_fav_btn")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambahkan ke favorit",
                        tint = if (isFavorite) tokens.heartColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Seekbar terisolasi agar posisi lagu tidak me-recompose seluruh layar
            FullPlayerSeekSection(
                positionMsFlow = positionMsFlow,
                durationMs = durationMs,
                onSeekTo = onSeekTo
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Kontrol Transport Utama
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleShuffle,
                    modifier = Modifier.testTag("shuffle_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Mode acak",
                        tint = if (playbackState.shuffleEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.testTag("prev_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Sebelumnya",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("full_play_pause_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Jeda" else "Putar",
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.testTag("next_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Berikutnya",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = onCycleRepeat,
                    modifier = Modifier.testTag("repeat_btn")
                ) {
                    Icon(
                        imageVector = if (playbackState.repeatMode == RepeatModeState.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Mode ulang",
                        tint = if (playbackState.repeatMode != RepeatModeState.OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FullPlayerSeekSection(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    onSeekTo: (Long) -> Unit
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    var isSeeking by remember { mutableStateOf(false) }
    var sliderDragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationMs.takeIf { it > 1_000L } ?: 0L
    val currentFraction = if (safeDuration > 0L) {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val displayFraction = if (isSeeking) sliderDragFraction else currentFraction
    val displayPositionMs = if (isSeeking && safeDuration > 0L) {
        (sliderDragFraction * safeDuration).toLong()
    } else {
        positionMs
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = displayFraction,
            enabled = safeDuration > 0L,
            onValueChange = { fraction ->
                isSeeking = true
                sliderDragFraction = fraction
            },
            onValueChangeFinished = {
                if (safeDuration > 0L) {
                    onSeekTo((sliderDragFraction * safeDuration).toLong())
                }
                isSeeking = false
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_seekbar")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(displayPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (safeDuration > 0L) formatDuration(safeDuration) else "--:--",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CoverLyricsSegmentedToggle(
    showLyrics: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalResonysTokens.current
    val density = LocalDensity.current
    val pillShape = remember { RoundedCornerShape(50) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    val slotWidthPx = containerWidthPx / 2f
    val slotWidthDp = remember(containerWidthPx, density) {
        with(density) { (containerWidthPx / 2).toDp() }
    }
    val indicatorX by animateFloatAsState(
        targetValue = if (showLyrics) slotWidthPx else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "cover_lyrics_indicator_x"
    )
    val trackBg = if (tokens.isDark) {
        Color.White.copy(alpha = if (tokens.isLiquidGlass) 0.08f else 0.06f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }

    Box(
        modifier = modifier
            .width(228.dp)
            .height(44.dp)
            .clip(pillShape)
            .background(trackBg)
            .border(1.dp, tokens.glassHairline, pillShape)
            .padding(4.dp)
            .onSizeChanged { containerWidthPx = it.width }
    ) {
        if (containerWidthPx > 0) {
            Box(
                modifier = Modifier
                    .width(slotWidthDp)
                    .fillMaxSize()
                    .graphicsLayer { translationX = indicatorX }
                    .clip(pillShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            SegmentedToggleItem(
                label = "Sampul",
                icon = Icons.Rounded.Album,
                isSelected = !showLyrics,
                onClick = { onSelect(false) },
                testTag = "toggle_cover_btn",
                modifier = Modifier.weight(1f)
            )
            SegmentedToggleItem(
                label = "Lirik",
                icon = Icons.Rounded.Lyrics,
                isSelected = showLyrics,
                onClick = { onSelect(true) },
                testTag = "toggle_lyrics_btn",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentedToggleItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(50))
            .semantics { selected = isSelected }
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun CoverShowcasePanel(
    track: Track,
    isPlaying: Boolean,
    hasSyncedLyrics: Boolean,
    onOpenLyrics: () -> Unit
) {
    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessLow),
        label = "art_scale"
    )
    val tokens = LocalResonysTokens.current

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, tokens.glassBorder),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f)
                .scale(artScale)
        ) {
            TrackArtwork(
                track = track,
                size = 320.dp,
                cornerRadius = 28.dp,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (hasSyncedLyrics) {
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                onClick = onOpenLyrics,
                shape = RoundedCornerShape(50),
                color = tokens.glassCard,
                border = BorderStroke(1.dp, tokens.glassHairline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Lirik tersinkronisasi tersedia",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsPanel(
    track: Track,
    lyricsState: LyricsState,
    positionMsFlow: StateFlow<Long>,
    onSeekTo: (Long) -> Unit,
    onRetry: () -> Unit
) {
    val tokens = LocalResonysTokens.current

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lyrics_panel"),
        shape = RoundedCornerShape(24.dp),
        color = tokens.glassCard,
        border = BorderStroke(1.dp, tokens.glassHairline)
    ) {
        when (lyricsState) {
            is LyricsState.Idle, is LyricsState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Mengambil lirik tersinkronisasi...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is LyricsState.Synced -> {
                val positionState = positionMsFlow.collectAsStateWithLifecycle()
                val activeIndex by remember(lyricsState.lines) {
                    derivedStateOf { LrcParser.findActiveLineIndex(lyricsState.lines, positionState.value) }
                }
                val listState = rememberLazyListState()

                LaunchedEffect(activeIndex) {
                    if (activeIndex >= 0 && activeIndex < lyricsState.lines.size) {
                        listState.animateScrollToItem(
                            index = (activeIndex - 2).coerceAtLeast(0)
                        )
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LRCLIB Tersinkronisasi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Ketuk baris untuk lompat",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 48.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                items = lyricsState.lines,
                                key = { idx, line -> "${idx}_${line.timeMs}" },
                                contentType = { _, _ -> "lyric_line" }
                            ) { index, line: LyricLine ->
                                val isActive = index == activeIndex
                                val textScale by animateFloatAsState(
                                    targetValue = if (isActive) 1.03f else 0.98f,
                                    label = "lyric_scale"
                                )
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = if (isActive) 22.sp else 18.sp,
                                        lineHeight = if (isActive) 30.sp else 25.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isActive) tokens.lyricsActive else tokens.lyricsInactive,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            scaleX = textScale
                                            scaleY = textScale
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSeekTo(line.timeMs) }
                                        .padding(vertical = 4.dp)
                                        .testTag("lyric_line_$index")
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(listOf(tokens.glassCard, Color.Transparent))
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(listOf(Color.Transparent, tokens.glassCard))
                                )
                        )
                    }
                }
            }

            is LyricsState.Plain -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp)
                ) {
                    Text(
                        text = "Lirik Teks (LRCLIB)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = lyricsState.text,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            is LyricsState.Instrumental -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = lyricsState.message,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is LyricsState.Empty -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = lyricsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    TextButton(
                        onClick = onRetry,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Coba Muat Ulang")
                    }
                    Text(
                        text = "${track.title} • ${track.artist}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
