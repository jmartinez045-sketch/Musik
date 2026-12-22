package com.kronometro.musik.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.di.AppContainer
import com.kronometro.musik.ui.components.AddToPlaylistDialog
import com.kronometro.musik.ui.components.LogoutConfirmDialog
import com.kronometro.musik.ui.components.MiniPlayerBar
import com.kronometro.musik.ui.components.MusikTopBar
import com.kronometro.musik.ui.components.NowPlayingSheet
import com.kronometro.musik.ui.navigation.AuthNavHost
import com.kronometro.musik.ui.navigation.MusikRoutes
import com.kronometro.musik.ui.screens.AdvancedFeaturesScreen
import com.kronometro.musik.ui.screens.JamScreen
import com.kronometro.musik.ui.screens.LibraryScreen
import com.kronometro.musik.ui.screens.PlaylistsScreen
import com.kronometro.musik.ui.screens.SettingsScreen
import com.kronometro.musik.ui.screens.SongDetailScreen
import com.kronometro.musik.ui.screens.YoutubeAdminScreen

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

/** Raíz de la interfaz: decide entre acceso y app principal, y define la navegación. */
@Composable
fun MusikApp(
    viewModel: MusikViewModel,
    container: AppContainer,
    notificationsGranted: Boolean,
    onRequestNotifications: () -> Unit
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val activeSession = session
    if (activeSession == null) {
        AuthNavHost(viewModel)
        return
    }

    val songs by viewModel.filteredSongs.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val jamState by viewModel.jamState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val offlineOnly by viewModel.offlineOnly.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val youtubeQueue by viewModel.youtubeQueue.collectAsStateWithLifecycle()
    val isYoutubeBusy by viewModel.isYoutubeBusy.collectAsStateWithLifecycle()
    val audioSettings by container.audioEffectsController.state.collectAsStateWithLifecycle()
    val sensorState by container.shakeDetector.state.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    val navItems = remember(activeSession.isAdmin) {
        buildList {
            add(NavDestinationItem(MusikRoutes.LIBRARY, "Biblioteca", Icons.Rounded.LibraryMusic))
            add(NavDestinationItem(MusikRoutes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Rounded.QueueMusic))
            add(NavDestinationItem(MusikRoutes.JAM, "Jam", Icons.Rounded.SpeakerGroup))
            add(NavDestinationItem(MusikRoutes.STATS, "Stats", Icons.Rounded.BarChart))
            if (activeSession.isAdmin) {
                add(NavDestinationItem(MusikRoutes.YOUTUBE, "YouTube", Icons.Rounded.CloudDownload))
            }
            add(NavDestinationItem(MusikRoutes.SETTINGS, "Perfil", Icons.Rounded.Settings))
        }
    }

    var showNowPlaying by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var songToAddToPlaylist by remember { mutableStateOf<SongEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val currentSong = remember(playbackState.currentSongId, allSongs) {
        allSongs.find { it.id == playbackState.currentSongId }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MusikTopBar(
                username = activeSession.username,
                isAdmin = activeSession.isAdmin,
                onLogoutClick = { showLogoutConfirm = true }
            )
        },
        bottomBar = {
            Column {
                MiniPlayerBar(
                    state = playbackState,
                    jamState = jamState,
                    onExpand = { showNowPlaying = true },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::skipNext
                )
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = {
                                    Text(
                                        text = item.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 10.sp
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isWideScreen) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    navItems.forEach { item ->
                        NavigationRailItem(
                            selected = currentRoute == item.route,
                            onClick = { navigateTopLevel(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) }
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = MusikRoutes.LIBRARY,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                composable(MusikRoutes.LIBRARY) {
                    LibraryScreen(
                        songs = songs,
                        currentSongId = playbackState.currentSongId,
                        downloads = downloads,
                        searchQuery = searchQuery,
                        sortOrder = sortOrder,
                        offlineOnly = offlineOnly,
                        isRefreshing = isRefreshing,
                        onSearchChange = viewModel::setSearchQuery,
                        onSortChange = viewModel::setSortOrder,
                        onToggleOfflineOnly = viewModel::toggleOfflineOnly,
                        onRefresh = viewModel::syncLibrary,
                        onPlaySong = viewModel::playSong,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDownloadSong = viewModel::downloadSong,
                        onCancelDownload = viewModel::cancelDownload,
                        onDeleteOffline = viewModel::deleteOfflineSong,
                        onRequestAddToPlaylist = { songToAddToPlaylist = it },
                        onOpenSongDetail = { songId ->
                            navController.navigate(MusikRoutes.songDetail(songId))
                        }
                    )
                }

                composable(MusikRoutes.PLAYLISTS) {
                    PlaylistsScreen(
                        playlists = playlists,
                        allSongs = allSongs,
                        currentSongId = playbackState.currentSongId,
                        downloads = downloads,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onRenamePlaylist = viewModel::renamePlaylist,
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onPlayPlaylist = viewModel::playPlaylist,
                        onDownloadPlaylist = viewModel::downloadPlaylist,
                        onPlaySong = viewModel::playSong,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDownloadSong = viewModel::downloadSong,
                        onCancelDownload = viewModel::cancelDownload,
                        onDeleteOffline = viewModel::deleteOfflineSong,
                        onRequestAddToPlaylist = { songToAddToPlaylist = it },
                        onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist
                    )
                }

                composable(MusikRoutes.JAM) {
                    JamScreen(
                        state = jamState,
                        playbackState = playbackState,
                        allSongs = allSongs,
                        userName = activeSession.username,
                        onStartHosting = viewModel.jamManager::startHosting,
                        onSwitchHostMode = viewModel.jamManager::switchHostMode,
                        onStartDiscovery = viewModel.jamManager::startDiscovery,
                        onStopDiscovery = viewModel.jamManager::stopDiscovery,
                        onJoinJam = viewModel.jamManager::joinJam,
                        onStopJam = viewModel.jamManager::stopJam,
                        onManualOffsetChange = viewModel.jamManager::setManualOffsetMs,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::skipNext,
                        onPrevious = viewModel::skipPrevious,
                        onAddSongToJam = viewModel::addSongToJam,
                        onPlayQueueIndex = viewModel.jamManager::requestPlayQueueIndex,
                        onClearError = viewModel.jamManager::clearError
                    )
                }

                composable(MusikRoutes.STATS) {
                    AdvancedFeaturesScreen(
                        songs = allSongs,
                        playlists = playlists,
                        sensorState = sensorState,
                        onStartSensorPreview = container.shakeDetector::startListening,
                        onStopSensorPreview = container.shakeDetector::stopListening,
                        onToggleShakeToSkip = container.shakeDetector::setShakeEnabled,
                        onSimulateShake = container.shakeDetector::triggerManualShake
                    )
                }

                composable(MusikRoutes.YOUTUBE) {
                    if (activeSession.isAdmin) {
                        YoutubeAdminScreen(
                            queue = youtubeQueue,
                            isBusy = isYoutubeBusy,
                            onEnqueue = viewModel::enqueueYoutubeLinks,
                            onRefreshStatus = viewModel::refreshYoutubeStatus
                        )
                    }
                }

                composable(MusikRoutes.SETTINGS) {
                    SettingsScreen(
                        username = activeSession.username,
                        isAdmin = activeSession.isAdmin,
                        isLocalMode = activeSession.token.startsWith("local:"),
                        totalSongs = allSongs.size,
                        favoriteSongs = allSongs.count { it.esFavorita },
                        downloadedSongs = allSongs.count { it.isDownloaded },
                        notificationsGranted = notificationsGranted,
                        onRequestNotifications = onRequestNotifications,
                        onLogout = { showLogoutConfirm = true },
                        state = audioSettings,
                        onRefreshDevices = container.audioEffectsController::refreshOutputDevices,
                        onSelectOutputDevice = container.audioEffectsController::selectOutputDevice,
                        onToggleBassBoost = container.audioEffectsController::setBassBoostEnabled,
                        onBassBoostStrengthChange = container.audioEffectsController::setBassBoostStrength,
                        onToggleEqualizer = container.audioEffectsController::setEqualizerEnabled,
                        onSelectPreset = container.audioEffectsController::selectPreset,
                        onBandLevelChange = container.audioEffectsController::setBandLevel,
                        onResetEqualizer = container.audioEffectsController::resetEqualizer
                    )
                }

                composable(
                    route = MusikRoutes.SONG_DETAIL,
                    arguments = listOf(navArgument("songId") { type = NavType.IntType })
                ) { backStackEntry ->
                    val songId = backStackEntry.arguments?.getInt("songId") ?: -1
                    val song = remember(songId, allSongs) {
                        allSongs.find { it.id == songId }
                    }
                    SongDetailScreen(
                        song = song,
                        isCurrent = song?.id == playbackState.currentSongId,
                        downloadState = downloads[songId],
                        onBack = { navController.popBackStack() },
                        onPlay = { target -> viewModel.playSong(target, allSongs) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDownload = viewModel::downloadSong,
                        onDeleteOffline = viewModel::deleteOfflineSong,
                        onAddToPlaylist = { songToAddToPlaylist = it }
                    )
                }
            }
        }
    }

    if (showNowPlaying && playbackState.currentSongId != null) {
        NowPlayingSheet(
            state = playbackState,
            currentSong = currentSong,
            onDismiss = { showNowPlaying = false },
            onTogglePlayPause = viewModel::togglePlayPause,
            onSeekTo = viewModel::seekTo,
            onPrevious = viewModel::skipPrevious,
            onNext = viewModel::skipNext,
            onToggleShuffle = { viewModel.playerController.toggleShuffle() },
            onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
            onToggleFavorite = viewModel::toggleFavorite,
            onDownload = viewModel::downloadSong
        )
    }

    songToAddToPlaylist?.let { targetSong ->
        AddToPlaylistDialog(
            playlists = playlists.filter { !it.esFavoritos },
            onSelectPlaylist = { playlistId ->
                viewModel.addSongToPlaylist(playlistId, targetSong.id)
                songToAddToPlaylist = null
            },
            onDismiss = { songToAddToPlaylist = null }
        )
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            onConfirm = {
                showLogoutConfirm = false
                viewModel.logout()
            },
            onDismiss = { showLogoutConfirm = false }
        )
    }
}
