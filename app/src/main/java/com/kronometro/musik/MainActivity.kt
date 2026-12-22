package com.kronometro.musik

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
import com.kronometro.musik.ui.MusikViewModel
import com.kronometro.musik.ui.components.MiniPlayerBar
import com.kronometro.musik.ui.components.NowPlayingSheet
import com.kronometro.musik.ui.navigation.MusikRoutes
import com.kronometro.musik.ui.screens.AdvancedFeaturesScreen
import com.kronometro.musik.ui.screens.JamScreen
import com.kronometro.musik.ui.screens.LibraryScreen
import com.kronometro.musik.ui.screens.LoginScreen
import com.kronometro.musik.ui.screens.PlaylistsScreen
import com.kronometro.musik.ui.screens.RegisterScreen
import com.kronometro.musik.ui.screens.SettingsScreen
import com.kronometro.musik.ui.screens.SongDetailScreen
import com.kronometro.musik.ui.screens.YoutubeAdminScreen
import com.kronometro.musik.ui.theme.MusikTheme

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer
        get() = (application as MusikApplication).container

    private val viewModel: MusikViewModel by viewModels {
        MusikViewModel.Factory(appContainer)
    }

    private var notificationsGrantedState by mutableStateOf(true)

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsGrantedState = granted
        }

    private fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !checkNotificationPermission()) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        notificationsGrantedState = checkNotificationPermission()
        requestNotificationsIfNeeded()

        setContent {
            MusikTheme {
                MusikRoot(
                    viewModel = viewModel,
                    container = appContainer,
                    notificationsGranted = notificationsGrantedState,
                    onRequestNotifications = ::requestNotificationsIfNeeded
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusikRoot(
    viewModel: MusikViewModel,
    container: AppContainer,
    notificationsGranted: Boolean,
    onRequestNotifications: () -> Unit
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val isLoggingIn by viewModel.isLoggingIn.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val isRegistering by viewModel.isRegistering.collectAsStateWithLifecycle()
    val registerError by viewModel.registerError.collectAsStateWithLifecycle()

    if (session == null) {
        val authNavController = rememberNavController()
        NavHost(
            navController = authNavController,
            startDestination = MusikRoutes.LOGIN
        ) {
            composable(MusikRoutes.LOGIN) {
                LoginScreen(
                    isLoading = isLoggingIn,
                    errorMessage = loginError,
                    onLogin = viewModel::login,
                    onNavigateToRegister = {
                        viewModel.clearAuthErrors()
                        authNavController.navigate(MusikRoutes.REGISTER)
                    }
                )
            }
            composable(MusikRoutes.REGISTER) {
                RegisterScreen(
                    isLoading = isRegistering,
                    errorMessage = registerError,
                    onRegister = viewModel::register,
                    onNavigateToLogin = {
                        viewModel.clearAuthErrors()
                        authNavController.popBackStack()
                    }
                )
            }
        }
        return
    }

    val activeSession = session!!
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
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeSession.username.take(1).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Musik",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = activeSession.username,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (activeSession.isAdmin) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "ADMIN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showLogoutConfirm = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Cerrar sesión"
                        )
                    }
                }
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
        val customPlaylists = playlists.filter { !it.esFavoritos }
        AlertDialog(
            onDismissRequest = { songToAddToPlaylist = null },
            title = { Text("Añadir a playlist") },
            text = {
                if (customPlaylists.isEmpty()) {
                    Text("No tienes playlists personalizadas. Crea una primero en la pestaña Playlists.")
                } else {
                    LazyColumn {
                        items(customPlaylists, key = { it.id }) { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.addSongToPlaylist(pl.id, targetSong.id)
                                        songToAddToPlaylist = null
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null)
                                Spacer(Modifier.width(12.dp))
                                Text(pl.nombre, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { songToAddToPlaylist = null }) { Text("Cerrar") }
            }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Cerrar sesión") },
            text = { Text("Se cerrará la sesión de este dispositivo.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        viewModel.logout()
                    }
                ) {
                    Text("Cerrar sesión")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancelar") }
            }
        )
    }
}
