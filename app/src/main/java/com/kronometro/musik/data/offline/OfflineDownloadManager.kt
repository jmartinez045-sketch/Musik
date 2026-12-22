package com.kronometro.musik.data.offline

import android.content.Context
import com.kronometro.musik.data.local.MusikDao
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.remote.ApiConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

sealed interface DownloadState {
    data object Queued : DownloadState
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : DownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Failed(val message: String) : DownloadState
}

class OfflineDownloadManager(
    context: Context,
    private val okHttpClient: OkHttpClient,
    private val dao: MusikDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val offlineDir = File(context.filesDir, "offline_songs").apply { mkdirs() }

    private val _downloads = MutableStateFlow<Map<Int, DownloadState>>(emptyMap())
    val downloads: StateFlow<Map<Int, DownloadState>> = _downloads.asStateFlow()

    private val queue = Channel<SongEntity>(Channel.UNLIMITED)
    private var activeSongId: Int? = null
    private var activeJob: Job? = null
    private val queuedIds = mutableSetOf<Int>()

    init {
        scope.launch {
            for (song in queue) {
                if (!queuedIds.remove(song.id)) continue
                activeSongId = song.id
                activeJob = launch {
                    performDownload(song)
                }
                activeJob?.join()
                activeSongId = null
                activeJob = null
            }
        }
    }

    fun enqueueSong(song: SongEntity) {
        if (song.isDownloaded) return
        if (_downloads.value[song.id] is DownloadState.Downloading || queuedIds.contains(song.id)) return
        queuedIds.add(song.id)
        _downloads.update { it + (song.id to DownloadState.Queued) }
        queue.trySend(song)
    }

    fun enqueuePlaylist(songs: List<SongEntity>) {
        songs.filter { !it.isDownloaded }.forEach { enqueueSong(it) }
    }

    fun cancelDownload(songId: Int) {
        queuedIds.remove(songId)
        if (activeSongId == songId) {
            activeJob?.cancel()
        }
        _downloads.update { it - songId }
    }

    suspend fun deleteOfflineSong(songId: Int) {
        cancelDownload(songId)
        val song = dao.getSongById(songId)
        if (song?.localFilePath != null) {
            runCatching { File(song.localFilePath).delete() }
        }
        offlineDir.listFiles { file -> file.name.startsWith("${songId}.") }?.forEach { it.delete() }
        dao.updateLocalFilePath(songId, null)
    }

    private suspend fun performDownload(song: SongEntity) {
        val ext = song.formato.ifBlank { "mp3" }.lowercase()
        val targetFile = File(offlineDir, "${song.id}.$ext")
        val partFile = File(offlineDir, "${song.id}.$ext.part")

        if (targetFile.exists() && targetFile.length() > 0L) {
            dao.updateLocalFilePath(song.id, targetFile.absolutePath)
            _downloads.update { it - song.id }
            return
        }

        val url = ApiConfig.resolveUrl(song.urlDescarga) ?: run {
            _downloads.update { it + (song.id to DownloadState.Failed("URL de descarga inválida")) }
            return
        }

        try {
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val requestBuilder = Request.Builder().url(url)
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    _downloads.update {
                        it + (song.id to DownloadState.Failed("Error HTTP ${response.code}"))
                    }
                    return
                }

                val body = response.body ?: run {
                    _downloads.update {
                        it + (song.id to DownloadState.Failed("Respuesta vacía"))
                    }
                    return
                }

                val isPartial = response.code == 206
                val startOffset = if (isPartial) existingBytes else 0L
                val contentLength = body.contentLength()
                val totalBytes = if (contentLength > 0L) startOffset + contentLength else song.tamanoBytes

                var downloaded = startOffset
                _downloads.update { it + (song.id to DownloadState.Downloading(downloaded, totalBytes)) }

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                lastEmit = now
                                _downloads.update {
                                    it + (song.id to DownloadState.Downloading(downloaded, totalBytes))
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                dao.updateLocalFilePath(song.id, targetFile.absolutePath)
                _downloads.update { it - song.id }
            }
        } catch (ce: CancellationException) {
            _downloads.update { it - song.id }
            throw ce
        } catch (e: Exception) {
            _downloads.update {
                it + (song.id to DownloadState.Failed(e.message ?: "Error al descargar"))
            }
        }
    }
}
