package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GlassIntensity
import com.example.model.PlaybackUiState
import com.example.ui.theme.LocalResonysTokens
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class FloatingNavTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Menghasilkan border specular hairline tipis untuk permukaan kaca frosted atau garis datar mode Flat.
 */
@Composable
fun rememberFrostedSurfaceBorder(
    isSelected: Boolean = false,
    accentBorderColor: Color = MaterialTheme.colorScheme.primary
): BorderStroke {
    val tokens = LocalResonysTokens.current
    return remember(
        tokens.isLiquidGlass,
        tokens.isDark,
        tokens.floatingPillBorderTop,
        tokens.floatingPillBorderBottom,
        isSelected,
        accentBorderColor
    ) {
        when {
            isSelected -> BorderStroke(
                width = 1.dp,
                color = accentBorderColor.copy(alpha = if (tokens.isLiquidGlass) 0.56f else 0.45f)
            )
            tokens.isLiquidGlass -> BorderStroke(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        tokens.floatingPillBorderTop,
                        tokens.floatingPillBorderBottom
                    )
                )
            )
            else -> BorderStroke(1.dp, tokens.floatingPillBorderTop)
        }
    }
}

/**
 * Kontainer kaca frosted iOS 27 bebas artefak shadow/oktagon:
 * Mengisolasi layer `hazeBlur` (HazePerformanceMode.Performance, radius blur lebih tebal)
 * di dalam child `Box(matchParentSize())` yang sudah ter-clip bersih ke `shape`,
 * tanpa menggunakan transparent `Surface` dengan `shadowElevation`.
 */
@Composable
fun FrostedGlassContainer(
    shape: Shape,
    tintColor: Color,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    border: BorderStroke = rememberFrostedSurfaceBorder(),
    blurRadius: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalResonysTokens.current
    val useRealBlur = tokens.isLiquidGlass && hazeState != null
    val isFrosted = tokens.glassIntensity == GlassIntensity.FROSTED_SOLID
    val resolvedRadius = blurRadius ?: if (isFrosted) 40.dp else 28.dp
    val resolvedNoise = if (isFrosted) 0.06f else 0.045f

    val hazeInput = remember(hazeState) {
        hazeState?.let { HazeInput.Sources(state = it) }
    }
    val blurStyle = remember(tintColor, resolvedRadius, resolvedNoise) {
        HazeBlurStyle {
            blurEnabled(true)
            blurRadius(resolvedRadius)
            noiseFactor(resolvedNoise)
            backgroundColor(tintColor)
            colorEffects(
                listOf(HazeColorEffect.tint(tintColor, BlendMode.SrcOver))
            )
            fallbackColorEffect(
                HazeColorEffect.tint(
                    tintColor.copy(alpha = (tintColor.alpha + 0.24f).coerceAtMost(0.95f)),
                    BlendMode.SrcOver
                )
            )
        }
    }
    val specularBrush = remember(tokens.pillHighlightTop, tokens.pillHighlightBottom) {
        Brush.verticalGradient(
            colors = listOf(tokens.pillHighlightTop, tokens.pillHighlightBottom)
        )
    }

    // Ring luar sangat halus pada mode terang kaca sebagai pengganti shadow OEM yang sering cacat
    val outerRimColor = remember(tokens.isLiquidGlass, tokens.isDark) {
        if (tokens.isLiquidGlass && !tokens.isDark) Color.Black.copy(alpha = 0.06f) else Color.Transparent
    }

    Box(
        modifier = modifier
            .then(
                if (outerRimColor != Color.Transparent) {
                    Modifier.border(width = 0.75.dp, color = outerRimColor, shape = shape)
                } else {
                    Modifier
                }
            )
            .clip(shape)
    ) {
        if (useRealBlur && hazeInput != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .hazeBlur(
                        input = hazeInput,
                        style = blurStyle,
                        performanceMode = HazePerformanceMode.Performance
                    )
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(brush = specularBrush)
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(color = tintColor)
            )
        }

        content()

        Box(
            modifier = Modifier
                .matchParentSize()
                .border(border = border, shape = shape)
        )
    }
}

/**
 * Dock navigasi bawah bergaya iOS 27 dua mode:
 * - Mode penuh: Mini player di atas (bisa ditarik ke atas untuk membuka Full Player),
 *   diikuti kapsul tab (Beranda, Pustaka, Pengaturan) + tombol Cari bulat terpisah di kanan.
 * - Mode ringkas (saat scroll ke bawah): satu kapsul kompak berisi tombol Home,
 *   mini player (juga bisa ditarik ke atas), favorit, play/pause, dan next.
 */
@Composable
fun ResonysBottomDock(
    tabs: List<FloatingNavTab>,
    selectedTabIndex: Int,
    isSearchSelected: Boolean,
    isCollapsed: Boolean,
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    isCurrentFavorite: Boolean,
    onSelectTab: (FloatingNavTab) -> Unit,
    onSearchClick: () -> Unit,
    onCompactHomeClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val hasTrack = playbackState.currentTrack != null

    AnimatedContent(
        targetState = isCollapsed,
        transitionSpec = {
            (fadeIn(animationSpec = tween(190)) +
                scaleIn(
                    initialScale = 0.96f,
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
                ))
                .togetherWith(
                    fadeOut(animationSpec = tween(130)) +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(130))
                )
        },
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 14.dp),
        label = "bottom_dock_collapse"
    ) { collapsed ->
        if (collapsed) {
            CompactFloatingPill(
                playbackState = playbackState,
                positionMsFlow = positionMsFlow,
                isFavorite = isCurrentFavorite,
                isHomeActive = !isSearchSelected && selectedTabIndex == 0,
                hazeState = hazeState,
                onHomeClick = onCompactHomeClick,
                onSearchClick = onSearchClick,
                onExpandPlayer = onExpandPlayer,
                onToggleFavorite = onToggleFavorite,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (hasTrack) {
                    MiniPlayerBar(
                        playbackState = playbackState,
                        positionMsFlow = positionMsFlow,
                        isFavorite = isCurrentFavorite,
                        hazeState = hazeState,
                        onExpand = onExpandPlayer,
                        onToggleFavorite = onToggleFavorite,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FloatingGlassNavPill(
                        tabs = tabs,
                        selectedIndex = if (isSearchSelected) -1 else selectedTabIndex,
                        onSelectTab = onSelectTab,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f)
                    )

                    SearchCircleButton(
                        isSelected = isSearchSelected,
                        hazeState = hazeState,
                        onClick = onSearchClick
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactFloatingPill(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    isFavorite: Boolean,
    isHomeActive: Boolean,
    hazeState: HazeState?,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val tokens = LocalResonysTokens.current
    val pillShape = remember { RoundedCornerShape(50) }
    val track = playbackState.currentTrack
    val border = rememberFrostedSurfaceBorder()
    val density = LocalDensity.current
    val expandThresholdPx = remember(density) { with(density) { 42.dp.toPx() } }
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }

    FrostedGlassContainer(
        shape = pillShape,
        tintColor = tokens.floatingPillBg,
        hazeState = hazeState,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val drag = dragOffsetY.value
                translationY = drag * 0.45f
                val progress = ((-drag) / expandThresholdPx).coerceIn(0f, 1f)
                val s = 1f + progress * 0.025f
                scaleX = s
                scaleY = s
            }
            .then(
                if (track != null) {
                    Modifier.pointerInput(expandThresholdPx, onExpandPlayer) {
                        var totalUp = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalUp = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                val next = (totalUp + dragAmount).coerceIn(-expandThresholdPx * 1.8f, 0f)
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
                                if (shouldExpand) onExpandPlayer()
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("compact_bottom_pill")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onHomeClick,
                    modifier = Modifier.testTag("compact_home_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isHomeActive) tokens.floatingIndicatorBg else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isHomeActive) Icons.Rounded.Home else Icons.Outlined.Home,
                            contentDescription = "Beranda",
                            tint = if (isHomeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (track != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onExpandPlayer)
                            .padding(horizontal = 4.dp)
                            .testTag("compact_player_area"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            track = track,
                            size = 38.dp,
                            cornerRadius = 10.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = playbackState.playbackError ?: track.artist,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = if (playbackState.playbackError != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("compact_fav_btn")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Hapus dari favorit" else "Simpan ke favorit",
                            tint = if (isFavorite) tokens.heartColor else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("compact_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Jeda" else "Putar",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.testTag("compact_next_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Lagu berikutnya",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onHomeClick)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ketuk Beranda untuk navigasi penuh",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.testTag("compact_search_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari lagu",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (track != null) {
                MiniPlayerProgressBar(
                    positionMsFlow = positionMsFlow,
                    durationMs = playbackState.durationMs.coerceAtLeast(track.durationMs),
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchCircleButton(
    isSelected: Boolean,
    hazeState: HazeState?,
    onClick: () -> Unit
) {
    val tokens = LocalResonysTokens.current
    val tintColor = if (isSelected) tokens.floatingIndicatorBg else tokens.floatingPillBg
    val border = rememberFrostedSurfaceBorder(isSelected = isSelected)
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow),
        label = "search_circle_scale"
    )

    FrostedGlassContainer(
        shape = CircleShape,
        tintColor = tintColor,
        hazeState = hazeState,
        border = border,
        modifier = Modifier
            .size(62.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { selected = isSelected }
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag("nav_search")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.Search else Icons.Outlined.Search,
                contentDescription = "Cari",
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Kapsul tab bergaya iOS 27 (Beranda, Pustaka, Pengaturan) dengan:
 * - Translucent frosted glass backdrop blur lebih kuat (28–40dp) via HazePerformanceMode.Performance
 * - Hairline specular border bebas artefak oktagon
 * - Active tab lens capsule yang membesar & mengilap saat digeser (efek lensa iOS 27)
 * - Ikon SF Symbols-style (outline saat tidak aktif, filled saat aktif)
 * - Efek magnetic button opsional dari Pengaturan
 * - Transformasi posisi & skala seluruhnya di layer GPU (`graphicsLayer`) agar hemat CPU/recomposition
 */
@Composable
fun FloatingGlassNavPill(
    tabs: List<FloatingNavTab>,
    selectedIndex: Int,
    onSelectTab: (FloatingNavTab) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val tokens = LocalResonysTokens.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val hasActiveTab = selectedIndex in tabs.indices
    val safeIndex = if (hasActiveTab) selectedIndex else 0
    val pillShape = remember { RoundedCornerShape(50) }
    val border = rememberFrostedSurfaceBorder()
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    val slotCount = tabs.size.coerceAtLeast(1)
    val slotWidthPx = rowWidthPx.toFloat() / slotCount
    val slotWidthDp = remember(rowWidthPx, slotCount, density) {
        with(density) { (rowWidthPx / slotCount).toDp() }
    }

    var pointerPos by remember { mutableStateOf<Offset?>(null) }
    var isDragging by remember { mutableStateOf(false) }
    var isPressing by remember { mutableStateOf(false) }
    var tapPulse by remember { mutableFloatStateOf(0f) }

    val dragThresholdPx = remember(density) { with(density) { 8.dp.toPx() } }
    val maxPullXPx = remember(density) { with(density) { 6.dp.toPx() } }
    val maxPullYPx = remember(density) { with(density) { 3.dp.toPx() } }

    // Target posisi horizontal indikator kapsul (continuous mengikuti jari saat digeser)
    val indicatorTargetX = if (isDragging && pointerPos != null && slotWidthPx > 0f) {
        val raw = pointerPos!!.x - slotWidthPx / 2f
        raw.coerceIn(0f, (rowWidthPx - slotWidthPx).coerceAtLeast(0f))
    } else {
        slotWidthPx * safeIndex
    }

    val animIndicatorX by animateFloatAsState(
        targetValue = indicatorTargetX,
        animationSpec = spring(
            dampingRatio = if (isDragging) 0.85f else 0.62f,
            stiffness = if (isDragging) Spring.StiffnessHigh else Spring.StiffnessMediumLow
        ),
        label = "sliding_lens_x"
    )

    // Efek iOS 27 Liquid Glass Lens: kapsul seleksi membesar & sedikit terangkat saat disentuh/digeser
    val lensActive = isDragging || isPressing || tapPulse > 0f
    val targetLensScaleX = when {
        isDragging -> 1.15f
        isPressing -> 1.09f
        tapPulse > 0f -> 1.11f
        else -> 1f
    }
    val targetLensScaleY = when {
        isDragging -> 1.16f
        isPressing -> 1.10f
        tapPulse > 0f -> 1.12f
        else -> 1f
    }
    val lensScaleX by animateFloatAsState(
        targetValue = targetLensScaleX,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMediumLow),
        label = "lens_scale_x"
    )
    val lensScaleY by animateFloatAsState(
        targetValue = targetLensScaleY,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMediumLow),
        label = "lens_scale_y"
    )
    val lensLiftPx by animateFloatAsState(
        targetValue = if (lensActive) with(density) { (-1.5).dp.toPx() } else 0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "lens_lift"
    )

    val indicatorAlpha by animateFloatAsState(
        targetValue = if (hasActiveTab || isDragging) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "indicator_alpha"
    )

    val lensFillBrush = remember(tokens.isLiquidGlass, tokens.isDark, tokens.floatingIndicatorBg, lensActive) {
        if (tokens.isLiquidGlass) {
            if (lensActive) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.30f else 0.78f),
                        tokens.floatingIndicatorBg.copy(alpha = (tokens.floatingIndicatorBg.alpha + 0.10f).coerceAtMost(0.95f))
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (tokens.isDark) 0.14f else 0.34f),
                        tokens.floatingIndicatorBg
                    )
                )
            }
        } else {
            Brush.verticalGradient(listOf(tokens.floatingIndicatorBg, tokens.floatingIndicatorBg))
        }
    }

    val lensBorderBrush = remember(tokens.isLiquidGlass, tokens.isDark, tokens.floatingIndicatorBorder, lensActive) {
        if (!tokens.isLiquidGlass) {
            null
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (lensActive) 0.96f else if (tokens.isDark) 0.42f else 0.85f),
                    tokens.floatingIndicatorBorder.copy(alpha = if (lensActive) 0.75f else 0.45f)
                )
            )
        }
    }

    val triggerTapPulse: () -> Unit = {
        coroutineScope.launch {
            tapPulse = 1f
            delay(180L)
            tapPulse = 0f
        }
    }

    FrostedGlassContainer(
        shape = pillShape,
        tintColor = tokens.floatingPillBg,
        hazeState = hazeState,
        border = border,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(4.dp)
                .onSizeChanged {
                    rowWidthPx = it.width
                    rowHeightPx = it.height
                }
                .pointerInput(tokens.magneticTabEnabled, rowWidthPx, tabs, selectedIndex) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        val startX = down.position.x
                        pointerPos = down.position
                        isPressing = true
                        var dragged = false
                        isDragging = false

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val active = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (active == null || !active.pressed) {
                                if (dragged && rowWidthPx > 0 && tabs.isNotEmpty()) {
                                    val releaseX = (active?.position?.x ?: pointerPos?.x ?: startX)
                                        .coerceIn(0f, (rowWidthPx - 1).toFloat())
                                    val slotW = rowWidthPx.toFloat() / tabs.size.coerceAtLeast(1)
                                    val targetIdx = (releaseX / slotW).toInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    if (targetIdx != selectedIndex) {
                                        onSelectTab(tabs[targetIdx])
                                        triggerTapPulse()
                                    }
                                }
                                pointerPos = null
                                isDragging = false
                                isPressing = false
                                break
                            } else {
                                pointerPos = active.position
                                if (!dragged && abs(active.position.x - startX) > dragThresholdPx) {
                                    dragged = true
                                    isDragging = true
                                }
                            }
                        }
                    }
                }
        ) {
            // Indikator kapsul lensa iOS 27 (bergerak & membesar murni lewat GPU graphicsLayer)
            if (rowWidthPx > 0) {
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp, vertical = 1.dp)
                        .graphicsLayer {
                            translationX = animIndicatorX
                            translationY = lensLiftPx
                            scaleX = lensScaleX
                            scaleY = lensScaleY
                            alpha = indicatorAlpha
                        }
                        .clip(pillShape)
                        .background(brush = lensFillBrush)
                        .then(
                            if (lensBorderBrush != null) {
                                Modifier.border(
                                    width = if (lensActive) 1.2.dp else 0.85.dp,
                                    brush = lensBorderBrush,
                                    shape = pillShape
                                )
                            } else {
                                Modifier
                            }
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = index == selectedIndex
                    val activePos = pointerPos
                    val centerX = slotWidthPx * (index + 0.5f)
                    val centerY = rowHeightPx * 0.5f
                    val isHoveredDuringDrag = isDragging && activePos != null && slotWidthPx > 0f &&
                        abs(activePos.x - centerX) <= slotWidthPx * 0.55f

                    val visualSelected = if (isDragging) isHoveredDuringDrag else isSelected
                    val contentColor = if (visualSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    val magnetPos = if (tokens.magneticTabEnabled) activePos else null
                    val isMagnetTarget = magnetPos != null && slotWidthPx > 0f &&
                        abs(magnetPos.x - centerX) <= slotWidthPx * 0.72f

                    val targetTx = if (isMagnetTarget && magnetPos != null) {
                        val norm = ((magnetPos.x - centerX) / (slotWidthPx * 0.5f)).coerceIn(-1f, 1f)
                        norm * maxPullXPx
                    } else 0f
                    val targetTy = if (isMagnetTarget && magnetPos != null && rowHeightPx > 0) {
                        val norm = ((magnetPos.y - centerY) / (rowHeightPx * 0.5f)).coerceIn(-1f, 1f)
                        norm * maxPullYPx
                    } else 0f
                    val targetScale = when {
                        isHoveredDuringDrag -> 1.12f
                        isMagnetTarget -> 1.07f
                        visualSelected && lensActive -> 1.08f
                        tokens.magneticTabEnabled && isSelected -> 1.02f
                        else -> 1f
                    }

                    val animTx by animateFloatAsState(
                        targetValue = targetTx,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                        label = "mag_tx_$index"
                    )
                    val animTy by animateFloatAsState(
                        targetValue = targetTy,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                        label = "mag_ty_$index"
                    )
                    val animScale by animateFloatAsState(
                        targetValue = targetScale,
                        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow),
                        label = "mag_scale_$index"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .clip(pillShape)
                            .semantics { selected = isSelected }
                            .clickable(
                                role = Role.Tab,
                                onClick = {
                                    triggerTapPulse()
                                    onSelectTab(tab)
                                }
                            )
                            .testTag(tab.testTag),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .graphicsLayer {
                                    translationX = animTx
                                    translationY = animTy
                                    scaleX = animScale
                                    scaleY = animScale
                                }
                                .padding(horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (visualSelected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = tab.label,
                                color = contentColor,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = if (visualSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
