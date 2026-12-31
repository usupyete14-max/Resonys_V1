package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.DownloadStatus
import com.example.model.Track
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.ConfirmDeleteDownloadDialog
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.FloatingNavTab
import com.example.ui.components.ResonysBackground
import com.example.ui.components.ResonysBottomDock
import com.example.ui.components.TrackActionsBottomSheet
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ResonysTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ResonysViewModelFactory
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
data object HomeRoute

@Serializable
data object SearchRoute

@Serializable
data object LibraryRoute

@Serializable
data object SettingsRoute

private data class TrackSheetRequest(
    val track: Track,
    val removeLabel: String? = null,
    val onRemove: (() -> Unit)? = null
)

// Kapsul tab utama berisi 3 tab; tombol Cari ditampilkan sebagai tombol bulat terpisah
private val bottomTabs = listOf(
    FloatingNavTab(
        label = "Beranda",
        route = HomeRoute,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home"
    ),
    FloatingNavTab(
        label = "Pustaka",
        route = LibraryRoute,
        selectedIcon = Icons.Rounded.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_library"
    ),
    FloatingNavTab(
        label = "Pengaturan",
        route = SettingsRoute,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
)

@Composable
fun ResonysApp() {
    val context = LocalContext.current
    val viewModel: MainViewModel = viewModel(factory = ResonysViewModelFactory(context))
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val surfaceStyle by viewModel.surfaceStyle.collectAsStateWithLifecycle()
    val glassIntensity by viewModel.glassIntensity.collectAsStateWithLifecycle()
    val ambientGlowEnabled by viewModel.ambientGlowEnabled.collectAsStateWithLifecycle()
    val magneticTabEnabled by viewModel.magneticTabEnabled.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val trendingTracks by viewModel.trendingTracks.collectAsStateWithLifecycle()
    val isLoadingTrending by viewModel.isLoadingTrending.collectAsStateWithLifecycle()
    val trendingError by viewModel.trendingError.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentTracks.collectAsStateWithLifecycle()
    val downloadsMap by viewModel.downloadsMap.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val downloadQueueItems by viewModel.downloadQueueItems.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val activeSearchState by viewModel.activeSearchState.collectAsStateWithLifecycle()
    val selectedArtist by viewModel.selectedArtist.collectAsStateWithLifecycle()
    val artistTracks by viewModel.artistTracks.collectAsStateWithLifecycle()
    val isLoadingArtistTracks by viewModel.isLoadingArtistTracks.collectAsStateWithLifecycle()
    val artistTracksError by viewModel.artistTracksError.collectAsStateWithLifecycle()
    val isScanningLocal by viewModel.isScanningLocal.collectAsStateWithLifecycle()

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            viewModel.refreshLocalMusic(showToast = false)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val grantedAudio = grants[audioPermission] == true
        hasAudioPermission = grantedAudio
        if (grantedAudio) {
            viewModel.refreshLocalMusic(showToast = true)
        }
    }

    val requestLocalAudioPermissions: () -> Unit = {
        val perms = buildList {
            add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    var showFullPlayer by remember { mutableStateOf(false) }
    var trackSheetRequest by remember { mutableStateOf<TrackSheetRequest?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistForTrack by remember { mutableStateOf<Track?>(null) }
    var trackToDeleteDownload by remember { mutableStateOf<Track?>(null) }

    val handleDownloadClick: (Track) -> Unit = { track ->
        val status = downloadsMap[track.id]?.status
        if (status == DownloadStatus.COMPLETED) {
            trackToDeleteDownload = track
        } else {
            viewModel.onDownloadAction(track)
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isSearchSelected = currentDestination?.hasRoute(SearchRoute::class) == true
    val selectedTabIndex = bottomTabs.indexOfFirst { tab ->
        currentDestination?.hasRoute(tab.route::class) == true
    }

    val homeListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val collapseThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }
    val expandThresholdPx = remember(density) { with(density) { 18.dp.toPx() } }
    var isNavCollapsed by remember { mutableStateOf(false) }
    var scrollAccumDelta by remember { mutableFloatStateOf(0f) }

    val isHomeAtTop by remember {
        derivedStateOf {
            homeListState.firstVisibleItemIndex == 0 && homeListState.firstVisibleItemScrollOffset < 24
        }
    }

    LaunchedEffect(isHomeAtTop, currentDestination?.route) {
        if (currentDestination?.hasRoute(HomeRoute::class) == true && isHomeAtTop) {
            isNavCollapsed = false
            scrollAccumDelta = 0f
        }
    }

    LaunchedEffect(currentDestination?.route) {
        focusManager.clearFocus()
        keyboardController?.hide()
        isNavCollapsed = false
        scrollAccumDelta = 0f
    }

    val dockScrollConnection = remember(collapseThresholdPx, expandThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = consumed.y
                if (abs(dy) < 1f) return Offset.Zero
                // Reset akumulasi saat arah scroll berubah agar responsif
                if ((scrollAccumDelta > 0f && dy < 0f) || (scrollAccumDelta < 0f && dy > 0f)) {
                    scrollAccumDelta = 0f
                }
                scrollAccumDelta += dy
                if (!isNavCollapsed && scrollAccumDelta < -collapseThresholdPx) {
                    isNavCollapsed = true
                    scrollAccumDelta = 0f
                } else if (isNavCollapsed && scrollAccumDelta > expandThresholdPx) {
                    isNavCollapsed = false
                    scrollAccumDelta = 0f
                }
                return Offset.Zero
            }
        }
    }

    val navigateToRoute: (Any) -> Unit = { route ->
        focusManager.clearFocus()
        keyboardController?.hide()
        isNavCollapsed = false
        scrollAccumDelta = 0f
        val isAlreadySelected = currentDestination?.hasRoute(route::class) == true
        if (!isAlreadySelected) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val contentBottomPadding = if (playbackState.currentTrack != null) 144.dp else 88.dp

    ResonysTheme(
        themeMode = themeMode,
        surfaceStyle = surfaceStyle,
        glassIntensity = glassIntensity,
        ambientGlowEnabled = ambientGlowEnabled,
        magneticTabEnabled = magneticTabEnabled
    ) {
        val hazeState = rememberHazeState()
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(dockScrollConnection)
            ) {
                ResonysBackground(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = hazeState)
                ) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0)
                    ) { _ ->
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBars)
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    trendingTracks = trendingTracks,
                                    isLoadingTrending = isLoadingTrending,
                                    trendingError = trendingError,
                                    localTracks = localTracks,
                                    recentTracks = recentTracks,
                                    downloadsMap = downloadsMap,
                                    playbackState = playbackState,
                                    hasAudioPermission = hasAudioPermission,
                                    isScanningLocal = isScanningLocal,
                                    bottomPadding = PaddingValues(bottom = contentBottomPadding + 16.dp),
                                    onRefreshTrending = { viewModel.refreshTrendingIndonesia(showToast = true) },
                                    onShufflePlay = viewModel::playShuffled,
                                    onRequestLocalMusic = requestLocalAudioPermissions,
                                    onRefreshLocalMusic = { viewModel.refreshLocalMusic(showToast = true) },
                                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onMoreClick = { track -> trackSheetRequest = TrackSheetRequest(track) },
                                    listState = homeListState
                                )
                            }

                            composable<SearchRoute> {
                                SearchScreen(
                                    query = searchQuery,
                                    activeFilter = searchFilter,
                                    tabState = activeSearchState,
                                    selectedArtist = selectedArtist,
                                    artistTracks = artistTracks,
                                    isLoadingArtistTracks = isLoadingArtistTracks,
                                    artistTracksError = artistTracksError,
                                    downloadsMap = downloadsMap,
                                    playbackState = playbackState,
                                    bottomPadding = PaddingValues(bottom = contentBottomPadding + 16.dp),
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onSubmitSearch = { overrideQuery -> viewModel.submitSearch(overrideQuery) },
                                    onFilterChange = viewModel::updateSearchFilter,
                                    onArtistClick = viewModel::openArtist,
                                    onCloseArtist = viewModel::closeArtist,
                                    onRetryArtistTracks = viewModel::openArtist,
                                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                                    onMoreClick = { track -> trackSheetRequest = TrackSheetRequest(track) }
                                )
                            }

                            composable<LibraryRoute> {
                                LibraryScreen(
                                    favoriteTracks = favoriteTracks,
                                    recentTracks = recentTracks,
                                    downloadedTracks = downloadedTracks,
                                    downloadQueueItems = downloadQueueItems,
                                    downloadsMap = downloadsMap,
                                    localTracks = localTracks,
                                    playlists = playlists,
                                    playbackState = playbackState,
                                    hasAudioPermission = hasAudioPermission,
                                    bottomPadding = PaddingValues(bottom = contentBottomPadding + 16.dp),
                                    onRequestLocalMusic = requestLocalAudioPermissions,
                                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                                    onMoreClick = { track, removeLabel, onRemove ->
                                        trackSheetRequest = TrackSheetRequest(track, removeLabel, onRemove)
                                    },
                                    onRetryDownload = viewModel::retryDownloadFromEntity,
                                    onCancelDownload = viewModel::cancelDownload,
                                    onDismissFailedDownload = viewModel::dismissDownloadStatus,
                                    onRequestDeleteDownload = { track -> trackToDeleteDownload = track },
                                    onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onClearHistory = viewModel::clearHistory
                                )
                            }

                            composable<SettingsRoute> {
                                SettingsScreen(
                                    themeMode = themeMode,
                                    surfaceStyle = surfaceStyle,
                                    glassIntensity = glassIntensity,
                                    ambientGlowEnabled = ambientGlowEnabled,
                                    magneticTabEnabled = magneticTabEnabled,
                                    shuffleEnabled = playbackState.shuffleEnabled,
                                    repeatMode = playbackState.repeatMode,
                                    hasAudioPermission = hasAudioPermission,
                                    localTrackCount = localTracks.size,
                                    recentCount = recentTracks.size,
                                    isLoadingTrending = isLoadingTrending,
                                    isScanningLocal = isScanningLocal,
                                    bottomPadding = PaddingValues(bottom = contentBottomPadding + 16.dp),
                                    onSelectTheme = viewModel::setThemeMode,
                                    onSelectSurfaceStyle = viewModel::setSurfaceStyle,
                                    onSelectGlassIntensity = viewModel::setGlassIntensity,
                                    onToggleAmbientGlow = viewModel::setAmbientGlowEnabled,
                                    onToggleMagneticTab = viewModel::setMagneticTabEnabled,
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onCycleRepeat = viewModel::cycleRepeatMode,
                                    onRefreshTrending = { viewModel.refreshTrendingIndonesia(showToast = true) },
                                    onScanLocalMusic = {
                                        if (hasAudioPermission) {
                                            viewModel.refreshLocalMusic(showToast = true)
                                        } else {
                                            requestLocalAudioPermissions()
                                        }
                                    },
                                    onClearHistory = viewModel::clearHistory
                                )
                            }
                        }
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            start = 12.dp,
                            end = 12.dp,
                            bottom = if (isNavCollapsed) 74.dp else contentBottomPadding
                        )
                )

                // Dock navigasi melayang bergaya iOS/iPadOS (blur asli Haze saat Liquid Glass, solid saat Flat)
                ResonysBottomDock(
                    tabs = bottomTabs,
                    selectedTabIndex = selectedTabIndex,
                    isSearchSelected = isSearchSelected,
                    isCollapsed = isNavCollapsed,
                    playbackState = playbackState,
                    positionMsFlow = viewModel.playbackPositionMs,
                    isCurrentFavorite = playbackState.currentTrack?.id in favoriteIds,
                    hazeState = hazeState,
                    onSelectTab = { tab -> navigateToRoute(tab.route) },
                    onSearchClick = { navigateToRoute(SearchRoute) },
                    onCompactHomeClick = {
                        isNavCollapsed = false
                        scrollAccumDelta = 0f
                        if (currentDestination?.hasRoute(HomeRoute::class) == true) {
                            coroutineScope.launch {
                                homeListState.animateScrollToItem(0)
                            }
                        } else {
                            navigateToRoute(HomeRoute)
                        }
                    },
                    onExpandPlayer = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        showFullPlayer = true
                    },
                    onToggleFavorite = {
                        playbackState.currentTrack?.let(viewModel::toggleFavorite)
                    },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::skipNext,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 10.dp)
                )
            }

            AnimatedVisibility(
                visible = showFullPlayer && playbackState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
            ) {
                val activeTrack = playbackState.currentTrack
                if (activeTrack != null) {
                    FullPlayerScreen(
                        playbackState = playbackState,
                        positionMsFlow = viewModel.playbackPositionMs,
                        lyricsState = lyricsState,
                        isFavorite = activeTrack.id in favoriteIds,
                        downloadInfo = downloadsMap[activeTrack.id],
                        onCollapse = { showFullPlayer = false },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::skipNext,
                        onPrevious = viewModel::skipPrevious,
                        onSeekTo = viewModel::seekTo,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onCycleRepeat = viewModel::cycleRepeatMode,
                        onToggleFavorite = { viewModel.toggleFavorite(activeTrack) },
                        onDownloadClick = { handleDownloadClick(activeTrack) },
                        onAddToPlaylist = { trackForPlaylistSheet = activeTrack },
                        onRetryLyrics = viewModel::retryLyrics
                    )
                }
            }
        }

        trackSheetRequest?.let { req ->
            TrackActionsBottomSheet(
                track = req.track,
                isFavorite = req.track.id in favoriteIds,
                downloadInfo = downloadsMap[req.track.id],
                onDownloadClick = { handleDownloadClick(req.track) },
                onToggleFavorite = { viewModel.toggleFavorite(req.track) },
                onAddToPlaylist = { trackForPlaylistSheet = req.track },
                removeLabel = req.removeLabel,
                onRemove = req.onRemove,
                onDismiss = { trackSheetRequest = null }
            )
        }

        trackForPlaylistSheet?.let { track ->
            AddToPlaylistSheet(
                track = track,
                playlists = playlists,
                onSelectPlaylist = { playlist -> viewModel.addTrackToPlaylist(playlist, track) },
                onCreateNewPlaylist = {
                    showCreatePlaylistForTrack = track
                    trackForPlaylistSheet = null
                },
                onDismiss = { trackForPlaylistSheet = null }
            )
        }

        showCreatePlaylistForTrack?.let { track ->
            CreatePlaylistDialog(
                onDismiss = { showCreatePlaylistForTrack = null },
                onConfirm = { name, desc ->
                    viewModel.createPlaylist(name, desc, initialTrack = track)
                    showCreatePlaylistForTrack = null
                }
            )
        }

        trackToDeleteDownload?.let { track ->
            ConfirmDeleteDownloadDialog(
                trackTitle = track.title,
                onDismiss = { trackToDeleteDownload = null },
                onConfirm = {
                    viewModel.deleteDownloadedTrack(track.id)
                    trackToDeleteDownload = null
                }
            )
        }
    }
}
