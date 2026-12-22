package com.kronometro.musik.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.remote.ApiConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackUiState(
    val currentSongId: Int? = null,
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val isOfflinePlayback: Boolean = false
)

class PlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val songMap = mutableMapOf<Int, SongEntity>()

    var onHostPlayerChanged: (() -> Unit)? = null

    init {
        connect()
    }

    private fun connect() {
        val sessionToken = SessionToken(context, ComponentName(context, MusikPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                mc.addListener(playerListener)
                syncFromPlayer(mc)
                startPositionTicker()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_PLAYBACK_STATE_CHANGED
                )
            ) {
                onHostPlayerChanged?.invoke()
            }
        }
    }

    private fun syncFromPlayer(player: Player) {
        val currentItem = player.currentMediaItem
        val songId = currentItem?.mediaId?.toIntOrNull()
        val song = songId?.let { songMap[it] }
        val metadata = currentItem?.mediaMetadata
        val isOffline = currentItem?.localConfiguration?.uri?.scheme == "file"

        _state.update {
            it.copy(
                currentSongId = songId,
                title = metadata?.title?.toString() ?: song?.titulo.orEmpty(),
                artist = metadata?.artist?.toString() ?: song?.artista.orEmpty(),
                artworkUrl = song?.takeIf { s -> s.tienePortada }?.urlPortada?.let { u -> ApiConfig.resolveUrl(u) }
                    ?: metadata?.artworkUri?.toString(),
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.takeIf { d -> d > 0L } ?: 0L,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                hasNext = player.hasNextMediaItem(),
                hasPrevious = player.hasPreviousMediaItem(),
                isOfflinePlayback = isOffline
            )
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null && mc.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.takeIf { d -> d > 0L } ?: it.durationMs
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private fun buildMediaItem(song: SongEntity): MediaItem? {
        val uri = if (song.isDownloaded && song.localFilePath != null) {
            Uri.fromFile(File(song.localFilePath))
        } else {
            val streamUrl = ApiConfig.resolveUrl(song.urlStream) ?: return null
            Uri.parse(streamUrl)
        }

        val artworkUri = if (song.tienePortada) {
            ApiConfig.resolveUrl(song.urlPortada)?.let { Uri.parse(it) }
        } else null

        val metadata = MediaMetadata.Builder()
            .setTitle(song.titulo)
            .setArtist(song.artista)
            .setArtworkUri(artworkUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val mc = controller ?: run {
            connect()
            return
        }

        songs.forEach { songMap[it.id] = it }

        val items = songs.mapNotNull { buildMediaItem(it) }

        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        mc.setPlaybackSpeed(1.0f)
        mc.setMediaItems(items, safeIndex, 0L)
        mc.prepare()
        mc.play()
    }

    fun appendSongToQueue(song: SongEntity) {
        val mc = controller ?: run {
            connect()
            return
        }
        songMap[song.id] = song
        val item = buildMediaItem(song) ?: return
        if (mc.mediaItemCount == 0) {
            mc.setPlaybackSpeed(1.0f)
            mc.setMediaItems(listOf(item), 0, 0L)
            mc.prepare()
            mc.play()
        } else {
            mc.addMediaItem(item)
        }
        onHostPlayerChanged?.invoke()
    }

    fun playQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekToDefaultPosition(index)
            mc.playWhenReady = true
            if (mc.playbackState == Player.STATE_IDLE) {
                mc.prepare()
            }
        }
    }

    fun getQueueSongs(): List<SongEntity> {
        val mc = controller ?: return emptyList()
        val list = mutableListOf<SongEntity>()
        for (i in 0 until mc.mediaItemCount) {
            val id = mc.getMediaItemAt(i).mediaId.toIntOrNull() ?: continue
            val song = songMap[id]
            if (song != null) {
                list.add(song)
            } else {
                val meta = mc.getMediaItemAt(i).mediaMetadata
                list.add(
                    SongEntity(
                        id = id,
                        titulo = meta.title?.toString() ?: "Canción #$id",
                        artista = meta.artist?.toString() ?: "",
                        archivoNombre = "",
                        formato = "mp3",
                        tamanoBytes = 0L,
                        tienePortada = meta.artworkUri != null,
                        esFavorita = false,
                        urlStream = "/musik/api.php?accion=stream&id=$id",
                        urlDescarga = "/musik/api.php?accion=descargar&id=$id",
                        urlPortada = meta.artworkUri?.toString()
                    )
                )
            }
        }
        return list
    }

    fun getCurrentQueueIndex(): Int = controller?.currentMediaItemIndex ?: 0

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else {
            mc.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun stopAndClear() {
        controller?.setPlaybackSpeed(1.0f)
        controller?.stop()
        controller?.clearMediaItems()
        _state.value = PlaybackUiState()
    }

    fun playSingleSongForJam(song: SongEntity, positionMs: Long, playWhenReady: Boolean) {
        val mc = controller ?: run {
            connect()
            return
        }
        songMap[song.id] = song
        val item = buildMediaItem(song) ?: return

        mc.setPlaybackSpeed(1.0f)
        mc.setMediaItem(item, positionMs.coerceAtLeast(0L))
        mc.playWhenReady = playWhenReady
        mc.prepare()
    }

    /**
     * Precarga la canción con playWhenReady = false para que el buffer Wi-Fi termine
     * antes de iniciar la reproducción en unísono.
     */
    fun prepareSingleSongForJam(song: SongEntity, initialPositionMs: Long) {
        val mc = controller ?: run {
            connect()
            return
        }
        songMap[song.id] = song
        val item = buildMediaItem(song) ?: return

        mc.setPlaybackSpeed(1.0f)
        mc.playWhenReady = false
        mc.setMediaItem(item, initialPositionMs.coerceAtLeast(0L))
        mc.prepare()
    }

    fun isPlayerBuffering(): Boolean = controller?.playbackState == Player.STATE_BUFFERING

    fun getCurrentPlaybackSpeed(): Float = controller?.playbackParameters?.speed ?: 1.0f

    fun setPlayWhenReady(play: Boolean) {
        val mc = controller ?: return
        mc.playWhenReady = play
    }

    fun setPlaybackSpeed(speed: Float) {
        val mc = controller ?: return
        if (mc.playbackParameters.speed != speed) {
            mc.setPlaybackSpeed(speed)
        }
    }

    fun getCurrentSongId(): Int? = controller?.currentMediaItem?.mediaId?.toIntOrNull()

    fun getCurrentSongEntity(): SongEntity? = getCurrentSongId()?.let { songMap[it] }

    fun getRawPositionMs(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    fun isPlayWhenReady(): Boolean = controller?.playWhenReady == true

    fun isPlayerReady(): Boolean = controller?.playbackState == Player.STATE_READY
}
