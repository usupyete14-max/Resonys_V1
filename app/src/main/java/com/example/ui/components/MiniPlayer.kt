package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.PlaybackUiState
import com.example.ui.theme.LocalResonysTokens
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Mini player bergaya kaca frosted iOS 27 (bebas artefak shadow/oktagon)
 * yang dapat ditarik ke atas untuk membuka Full Player secara interaktif.
 */
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    isFavorite: Boolean,
    onExpand: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val track = playbackState.currentTrack ?: return
    val tokens = LocalResonysTokens.current
    val cardShape = remember { RoundedCornerShape(22.dp) }
    val border = rememberFrostedSurfaceBorder()
    val density = LocalDensity.current
    val expandThresholdPx = remember(density) { with(density) { 44.dp.toPx() } }
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }

    FrostedGlassContainer(
        shape = cardShape,
        tintColor = tokens.miniPlayerBg,
        hazeState = hazeState,
        border = border,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .graphicsLayer {
                val drag = dragOffsetY.value
                translationY = drag * 0.48f
                val progress = ((-drag) / expandThresholdPx).coerceIn(0f, 1f)
                val s = 1f + progress * 0.025f
                scaleX = s
                scaleY = s
            }
            .pointerInput(expandThresholdPx, onExpand) {
                var totalUp = 0f
                detectVerticalDragGestures(
                    onDragStart = { totalUp = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        val next = (totalUp + dragAmount).coerceIn(-expandThresholdPx * 2f, 0f)
                        totalUp = next
                        coroutineScope.launch {
                            dragOffsetY.snapTo(next)
                        }
                    },
                    onDragCancel = {
                        totalUp = 0f
                        coroutineScope.launch {
                            dragOffsetY.animateTo(
                                0f,
                                spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                    },
                    onDragEnd = {
                        val shouldExpand = -totalUp >= expandThresholdPx * 0.85f
                        totalUp = 0f
                        coroutineScope.launch {
                            dragOffsetY.animateTo(
                                0f,
                                spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                        if (shouldExpand) onExpand()
                    }
                )
            }
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Indikator grabber halus untuk gestur tarik ke atas
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 5.dp)
                    .width(30.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtwork(
                    track = track,
                    size = 42.dp,
                    cornerRadius = 11.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playbackState.playbackError ?: track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (playbackState.playbackError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("mini_fav_btn")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Hapus dari favorit" else "Simpan ke favorit",
                        tint = if (isFavorite) tokens.heartColor else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("mini_play_pause_btn")
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Jeda" else "Putar",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.testTag("mini_next_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Lagu berikutnya",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            MiniPlayerProgressBar(
                positionMsFlow = positionMsFlow,
                durationMs = playbackState.durationMs.coerceAtLeast(track.durationMs)
            )
        }
    }
}

@Composable
fun MiniPlayerProgressBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    LinearProgressIndicator(
        progress = { progress },
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
        strokeCap = StrokeCap.Round,
        drawStopIndicator = {},
        gapSize = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = 5.dp)
            .height(2.5.dp)
            .clip(RoundedCornerShape(50))
    )
}
