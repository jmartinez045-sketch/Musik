package com.kronometro.musik.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kronometro.musik.di.AppContainer
import com.kronometro.musik.data.MusikRepository
import com.kronometro.musik.data.RepoResult
import com.kronometro.musik.data.auth.AuthSession
import com.kronometro.musik.data.local.PlaylistEntity
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.offline.DownloadState
import com.kronometro.musik.data.offline.OfflineDownloadManager
import com.kronometro.musik.data.remote.YoutubeDownloadItemDto
import com.kronometro.musik.jam.JamManager
import com.kronometro.musik.jam.JamUiState
import com.kronometro.musik.player.PlaybackUiState
import com.kronometro.musik.player.PlayerController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SortOrder(val apiValue: String, val label: String) {
    TITLE_ASC("titulo-asc", "Título (A-Z)"),
    TITLE_DESC("titulo-desc", "Título (Z-A)"),
    ARTIST_ASC("artista-asc", "Artista (A-Z)"),
    ARTIST_DESC("artista-desc", "Artista (Z-A)")
}

class MusikViewModel(
    private val repository: MusikRepository,
    private val downloadManager: OfflineDownloadManager,
    val playerController: PlayerController,
    val jamManager: JamManager
) : ViewModel() {

    val session: StateFlow<AuthSession?> = repository.session
    val playbackState: StateFlow<PlaybackUiState> = playerController.state
    val jamState: StateFlow<JamUiState> = jamManager.state
    val downloads: StateFlow<Map<Int, DownloadState>> = downloadManager.downloads

    val allSongs: StateFlow<List<SongEntity>> = repository.observeSongs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.TITLE_ASC)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    private val _offlineOnly = MutableStateFlow(false)
    val offlineOnly: StateFlow<Boolean> = _offlineOnly.asStateFlow()

    val filteredSongs: StateFlow<List<SongEntity>> = combine(
        allSongs,
        _searchQuery,
        _sortOrder,
        _offlineOnly
    ) { songs, query, sort, offline ->
        val q = query.trim().lowercase()
        val filtered = songs.filter { song ->
            val matchesQuery = q.isEmpty() ||
                song.titulo.lowercase().contains(q) ||
                song.artista.lowercase().contains(q)
            val matchesOffline = !offline || song.isDownloaded
            matchesQuery && matchesOffline
        }
        when (sort) {
            SortOrder.TITLE_ASC -> filtered.sortedBy { it.titulo.lowercase() }
            SortOrder.TITLE_DESC -> filtered.sortedByDescending { it.titulo.lowercase() }
            SortOrder.ARTIST_ASC -> filtered.sortedBy { it.artista.lowercase() }
            SortOrder.ARTIST_DESC -> filtered.sortedByDescending { it.artista.lowercase() }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _isRegistering = MutableStateFlow(false)
    val isRegistering: StateFlow<Boolean> = _isRegistering.asStateFlow()

    private val _registerError = MutableStateFlow<String?>(null)
    val registerError: StateFlow<String?> = _registerError.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _youtubeQueue = MutableStateFlow<List<YoutubeDownloadItemDto>>(emptyList())
    val youtubeQueue: StateFlow<List<YoutubeDownloadItemDto>> = _youtubeQueue.asStateFlow()

    private val _isYoutubeBusy = MutableStateFlow(false)
    val isYoutubeBusy: StateFlow<Boolean> = _isYoutubeBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var youtubePollJob: Job? = null

    init {
        jamManager.setSongLookup { id -> allSongs.value.find { it.id == id } }
        viewModelScope.launch {
            if (session.value != null) {
                verifyAndSync()
            }
        }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _loginError.value = "Introduce usuario y contraseña."
            return
        }
        viewModelScope.launch {
            _isLoggingIn.value = true
            _loginError.value = null
            when (val res = repository.login(username, password)) {
                is RepoResult.Success -> {
                    syncLibrary()
                }
                is RepoResult.Error -> {
                    _loginError.value = res.message
                }
            }
            _isLoggingIn.value = false
        }
    }

    fun register(username: String, email: String, password: String, confirmPassword: String) {
        if (username.isBlank() || email.isBlank() || password.isBlank()) {
            _registerError.value = "Completa todos los campos."
            return
        }
        if (password != confirmPassword) {
            _registerError.value = "Las contraseñas no coinciden."
            return
        }
        viewModelScope.launch {
            _isRegistering.value = true
            _registerError.value = null
            when (val res = repository.register(username, email, password)) {
                is RepoResult.Success -> {
                    _messages.tryEmit("Cuenta creada. ¡Bienvenido, ${res.data.username}!")
                    syncLibrary()
                }
                is RepoResult.Error -> {
                    _registerError.value = res.message
                }
            }
            _isRegistering.value = false
        }
    }

    fun clearAuthErrors() {
        _loginError.value = null
        _registerError.value = null
    }

    fun logout() {
        viewModelScope.launch {
            youtubePollJob?.cancel()
            jamManager.stopJam()
            jamManager.stopDiscovery()
            playerController.stopAndClear()
            repository.logout()
        }
    }

    private suspend fun verifyAndSync() {
        when (val res = repository.verifySession()) {
            is RepoResult.Success -> {
                if (res.data) syncLibrary()
            }
            is RepoResult.Error -> {
                _messages.tryEmit("Modo offline: ${res.message}")
            }
        }
    }

    fun syncLibrary() {
        viewModelScope.launch {
            _isRefreshing.value = true
            val songsRes = repository.refreshSongs(_sortOrder.value.apiValue)
            val playlistsRes = repository.refreshPlaylists()
            if (songsRes is RepoResult.Error) {
                _messages.tryEmit(songsRes.message)
            } else if (playlistsRes is RepoResult.Error) {
                _messages.tryEmit(playlistsRes.message)
            }
            _isRefreshing.value = false
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
    }

    fun toggleOfflineOnly() {
        _offlineOnly.value = !_offlineOnly.value
    }

    fun playSong(song: SongEntity, queue: List<SongEntity>) {
        if (jamState.value.role == com.kronometro.musik.jam.JamRole.CLIENT) {
            if (jamState.value.mode == com.kronometro.musik.jam.JamMode.SHARED_PLAYLIST) {
                addSongToJam(song)
            } else {
                _messages.tryEmit("En Modo Altavoz el Host controla la reproducción.")
            }
            return
        }
        val index = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playerController.playQueue(queue, index)
    }

    fun togglePlayPause() {
        val jam = jamState.value
        if (jam.role == com.kronometro.musik.jam.JamRole.CLIENT &&
            jam.mode == com.kronometro.musik.jam.JamMode.SPEAKER
        ) {
            _messages.tryEmit("Modo Altavoz: el Host controla la reproducción.")
            return
        }
        jamManager.requestTogglePlayPause()
    }

    fun skipNext() {
        val jam = jamState.value
        if (jam.role == com.kronometro.musik.jam.JamRole.CLIENT &&
            jam.mode == com.kronometro.musik.jam.JamMode.SPEAKER
        ) {
            _messages.tryEmit("Modo Altavoz: el Host controla la reproducción.")
            return
        }
        jamManager.requestNext()
    }

    fun skipPrevious() {
        val jam = jamState.value
        if (jam.role == com.kronometro.musik.jam.JamRole.CLIENT &&
            jam.mode == com.kronometro.musik.jam.JamMode.SPEAKER
        ) {
            _messages.tryEmit("Modo Altavoz: el Host controla la reproducción.")
            return
        }
        jamManager.requestPrevious()
    }

    fun seekTo(positionMs: Long) {
        val jam = jamState.value
        if (jam.role == com.kronometro.musik.jam.JamRole.CLIENT &&
            jam.mode == com.kronometro.musik.jam.JamMode.SPEAKER
        ) {
            return
        }
        jamManager.requestSeekTo(positionMs)
    }

    fun addSongToJam(song: SongEntity) {
        jamManager.requestAddSongToJam(song)
        _messages.tryEmit("Añadida «${song.titulo}» a la cola de la Jam")
    }

    fun playPlaylist(playlist: PlaylistEntity) {
        val byId = allSongs.value.associateBy { it.id }
        val songs = playlist.cancionIds().mapNotNull { byId[it] }
        if (songs.isEmpty()) {
            _messages.tryEmit("La playlist está vacía.")
            return
        }
        playerController.playQueue(songs, 0)
    }

    fun toggleFavorite(songId: Int) {
        viewModelScope.launch {
            when (val res = repository.toggleFavorite(songId)) {
                is RepoResult.Success -> {
                    _messages.tryEmit(if (res.data) "Añadida a Favoritos" else "Quitada de Favoritos")
                }
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun downloadSong(song: SongEntity) {
        downloadManager.enqueueSong(song)
        _messages.tryEmit("Descargando «${song.titulo}»...")
    }

    fun cancelDownload(songId: Int) {
        downloadManager.cancelDownload(songId)
    }

    fun deleteOfflineSong(songId: Int) {
        viewModelScope.launch {
            downloadManager.deleteOfflineSong(songId)
            _messages.tryEmit("Descarga offline eliminada")
        }
    }

    fun downloadPlaylist(playlist: PlaylistEntity) {
        val byId = allSongs.value.associateBy { it.id }
        val songs = playlist.cancionIds().mapNotNull { byId[it] }
        val pending = songs.filter { !it.isDownloaded }
        if (pending.isEmpty()) {
            _messages.tryEmit("Todas las canciones ya están descargadas.")
        } else {
            downloadManager.enqueuePlaylist(pending)
            _messages.tryEmit("Descargando ${pending.size} canciones de «${playlist.nombre}»...")
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            when (val res = repository.createPlaylist(name)) {
                is RepoResult.Success -> _messages.tryEmit("Playlist «${res.data.nombre}» creada")
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun renamePlaylist(playlistId: Int, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            when (val res = repository.renamePlaylist(playlistId, newName)) {
                is RepoResult.Success -> _messages.tryEmit("Playlist renombrada")
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun deletePlaylist(playlistId: Int) {
        viewModelScope.launch {
            when (val res = repository.deletePlaylist(playlistId)) {
                is RepoResult.Success -> _messages.tryEmit("Playlist eliminada")
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun addSongToPlaylist(playlistId: Int, songId: Int) {
        viewModelScope.launch {
            when (val res = repository.addSongToPlaylist(playlistId, songId)) {
                is RepoResult.Success -> _messages.tryEmit(res.data)
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun removeSongFromPlaylist(playlistId: Int, songId: Int) {
        viewModelScope.launch {
            when (val res = repository.removeSongFromPlaylist(playlistId, songId)) {
                is RepoResult.Success -> _messages.tryEmit(res.data)
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    fun enqueueYoutubeLinks(rawText: String) {
        val links = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(20)
        if (links.isEmpty()) {
            _messages.tryEmit("Pega al menos un enlace de YouTube.")
            return
        }
        viewModelScope.launch {
            _isYoutubeBusy.value = true
            when (val res = repository.enqueueYoutubeLinks(links)) {
                is RepoResult.Success -> {
                    val data = res.data
                    _messages.tryEmit(
                        "Encoladas: ${data.encoladas}" +
                            if (data.enlacesInvalidos > 0) " (inválidos: ${data.enlacesInvalidos})" else ""
                    )
                    refreshYoutubeStatus()
                    startYoutubePolling()
                }
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
            _isYoutubeBusy.value = false
        }
    }

    fun refreshYoutubeStatus() {
        viewModelScope.launch {
            val previousDone = _youtubeQueue.value.count { it.estado == "lista" }
            when (val res = repository.getYoutubeStatus()) {
                is RepoResult.Success -> {
                    _youtubeQueue.value = res.data
                    val nowDone = res.data.count { it.estado == "lista" }
                    if (nowDone > previousDone) {
                        repository.refreshSongs(_sortOrder.value.apiValue)
                    }
                }
                is RepoResult.Error -> _messages.tryEmit(res.message)
            }
        }
    }

    private fun startYoutubePolling() {
        youtubePollJob?.cancel()
        youtubePollJob = viewModelScope.launch {
            while (isActive) {
                delay(3_000L)
                val previousDone = _youtubeQueue.value.count { it.estado == "lista" }
                when (val res = repository.getYoutubeStatus()) {
                    is RepoResult.Success -> {
                        _youtubeQueue.value = res.data
                        val nowDone = res.data.count { it.estado == "lista" }
                        if (nowDone > previousDone) {
                            repository.refreshSongs(_sortOrder.value.apiValue)
                        }
                        val hasPending = res.data.any { it.estado == "pendiente" || it.estado == "descargando" }
                        if (!hasPending) break
                    }
                    is RepoResult.Error -> break
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MusikViewModel(
                repository = container.repository,
                downloadManager = container.downloadManager,
                playerController = container.playerController,
                jamManager = container.jamManager
            ) as T
        }
    }
}
