package com.kronometro.musik.data

import android.os.Build
import com.kronometro.musik.data.auth.AuthSession
import com.kronometro.musik.data.auth.TokenStore
import com.kronometro.musik.data.local.LocalUserEntity
import com.kronometro.musik.data.local.MusikDao
import com.kronometro.musik.data.local.PlaylistEntity
import com.kronometro.musik.data.local.SongEntity
import com.kronometro.musik.data.local.toEntity
import com.kronometro.musik.data.remote.CreatePlaylistRequest
import com.kronometro.musik.data.remote.DeletePlaylistRequest
import com.kronometro.musik.data.remote.LoginRequest
import com.kronometro.musik.data.remote.MusikApiService
import com.kronometro.musik.data.remote.NetworkModule
import com.kronometro.musik.data.remote.PlaylistSongRequest
import com.kronometro.musik.data.remote.RegisterRequest
import com.kronometro.musik.data.remote.RenamePlaylistRequest
import com.kronometro.musik.data.remote.ToggleFavoriteRequest
import com.kronometro.musik.data.remote.UserDto
import com.kronometro.musik.data.remote.YoutubeDownloadItemDto
import com.kronometro.musik.data.remote.YoutubeDownloadRequest
import com.kronometro.musik.data.remote.YoutubeEnqueueResponse
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

sealed interface RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>
    data class Error(val message: String, val code: Int? = null) : RepoResult<Nothing>
}

class MusikRepository(
    private val api: MusikApiService,
    private val network: NetworkModule,
    private val tokenStore: TokenStore,
    private val dao: MusikDao
) {
    val session: StateFlow<AuthSession?> = tokenStore.session

    fun observeSongs(): Flow<List<SongEntity>> = dao.observeAllSongs()
    fun observePlaylists(): Flow<List<PlaylistEntity>> = dao.observePlaylists()

    suspend fun login(usuario: String, password: String): RepoResult<AuthSession> {
        val trimmed = usuario.trim()
        return try {
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(100)
            val response = api.login(LoginRequest(trimmed, password, deviceName))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && body.token != null && body.usuario != null) {
                tokenStore.saveSession(body.token, body.usuario, body.favoritosPlaylistId)
                RepoResult.Success(tokenStore.session.value!!)
            } else {
                tryLocalLogin(trimmed, password)
                    ?: RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            tryLocalLogin(trimmed, password)
                ?: RepoResult.Error(e.message ?: "No se pudo conectar con el servidor")
        }
    }

    suspend fun register(
        username: String,
        email: String,
        password: String
    ): RepoResult<AuthSession> {
        val cleanUser = username.trim()
        val cleanEmail = email.trim()
        if (!Regex("^[A-Za-z0-9_\\-]{3,30}$").matches(cleanUser)) {
            return RepoResult.Error("El usuario debe tener entre 3 y 30 caracteres: letras sin acentos, números, guiones o guiones bajos.")
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".") || cleanEmail.length > 100) {
            return RepoResult.Error("Introduce un correo electrónico válido.")
        }
        if (password.length < 8 || password.length > 72) {
            return RepoResult.Error("La contraseña debe tener entre 8 y 72 caracteres.")
        }
        return try {
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".take(100)
            val response = api.register(RegisterRequest(cleanUser, cleanEmail, password, deviceName))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && body.token != null && body.usuario != null) {
                tokenStore.saveSession(body.token, body.usuario, body.favoritosPlaylistId)
                RepoResult.Success(tokenStore.session.value!!)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo conectar con el servidor.")
        }
    }

    suspend fun registerLocalUser(
        username: String,
        email: String,
        password: String
    ): RepoResult<AuthSession> {
        val cleanUser = username.trim()
        val cleanEmail = email.trim()
        if (cleanUser.length < 3) {
            return RepoResult.Error("El usuario debe tener al menos 3 caracteres")
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return RepoResult.Error("Introduce un correo electrónico válido")
        }
        if (password.length < 4) {
            return RepoResult.Error("La contraseña debe tener al menos 4 caracteres")
        }
        val existing = dao.findLocalUser(cleanUser) ?: dao.findLocalUser(cleanEmail)
        if (existing != null) {
            return RepoResult.Error("Ya existe una cuenta local con ese usuario o correo")
        }
        val newId = dao.insertLocalUser(
            LocalUserEntity(
                username = cleanUser,
                email = cleanEmail,
                passwordHash = sha256(password)
            )
        ).toInt()
        val userDto = UserDto(id = newId, usuario = cleanUser, esAdmin = false)
        tokenStore.saveSession(token = "local:$newId", user = userDto, favoritesPlaylistId = 1)
        seedDemoCatalogIfEmpty()
        return RepoResult.Success(tokenStore.session.value!!)
    }

    private suspend fun tryLocalLogin(identifier: String, password: String): RepoResult<AuthSession>? {
        val localUser = dao.findLocalUser(identifier) ?: return null
        if (localUser.passwordHash != sha256(password)) return null
        val userDto = UserDto(id = localUser.id, usuario = localUser.username, esAdmin = false)
        tokenStore.saveSession(token = "local:${localUser.id}", user = userDto, favoritesPlaylistId = 1)
        seedDemoCatalogIfEmpty()
        return RepoResult.Success(tokenStore.session.value!!)
    }

    private suspend fun seedDemoCatalogIfEmpty() {
        if (dao.countSongs() > 0) return
        val demoSongs = listOf(
            SongEntity(1, "Midnight City", "M83", "midnight_city.mp3", "mp3", 4_820_000L, false, true, "", "", null),
            SongEntity(2, "Instant Crush", "Daft Punk", "instant_crush.flac", "flac", 28_400_000L, false, false, "", "", null),
            SongEntity(3, "Resonance", "HOME", "resonance.mp3", "mp3", 3_950_000L, false, true, "", "", null),
            SongEntity(4, "Blinding Lights", "The Weeknd", "blinding_lights.m4a", "m4a", 5_120_000L, false, false, "", "", null),
            SongEntity(5, "Starboy", "The Weeknd", "starboy.mp3", "mp3", 4_600_000L, false, false, "", "", null),
            SongEntity(6, "Veridis Quo", "Daft Punk", "veridis_quo.flac", "flac", 31_200_000L, false, true, "", "", null)
        )
        dao.upsertSongs(demoSongs)
        dao.upsertPlaylists(
            listOf(
                PlaylistEntity(1, "Favoritos", true, 3, "1,3,6"),
                PlaylistEntity(2, "Synthwave & Chill", false, 3, "1,3,4")
            )
        )
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun verifySession(): RepoResult<Boolean> {
        val token = tokenStore.currentToken
        if (token.isNullOrBlank()) return RepoResult.Success(false)
        if (token.startsWith("local:")) return RepoResult.Success(true)
        return try {
            val response = api.me()
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && body.usuario != null) {
                tokenStore.updateUser(body.usuario, body.favoritosPlaylistId)
                RepoResult.Success(true)
            } else if (response.code() == 401) {
                tokenStore.clear()
                RepoResult.Success(false)
            } else {
                RepoResult.Error(network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            // Si estamos sin conexión pero tenemos sesión guardada, permitir modo offline
            RepoResult.Error(e.message ?: "Sin conexión")
        }
    }

    suspend fun logout() {
        try {
            api.logout()
        } catch (_: Exception) {
        } finally {
            tokenStore.clear()
            dao.clearSongs()
            dao.deleteAllPlaylists()
        }
    }

    suspend fun refreshSongs(order: String? = null): RepoResult<List<SongEntity>> {
        return try {
            val response = api.getSongs(order = order)
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                val existingById = dao.getAllSongsOnce().associateBy { it.id }
                val entities = body.canciones.map { dto ->
                    val existingPath = existingById[dto.id]?.localFilePath
                        ?.takeIf { File(it).exists() }
                    dto.toEntity(existingPath)
                }
                dao.replaceSongsPreservingDownloads(entities)
                RepoResult.Success(entities)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "Error al sincronizar canciones")
        }
    }

    suspend fun refreshPlaylists(): RepoResult<List<PlaylistEntity>> {
        return try {
            val response = api.getPlaylists()
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                val entities = body.playlists.map { it.toEntity() }
                dao.replacePlaylists(entities)
                RepoResult.Success(entities)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "Error al sincronizar playlists")
        }
    }

    suspend fun toggleFavorite(songId: Int): RepoResult<Boolean> {
        return try {
            val response = api.toggleFavorite(ToggleFavoriteRequest(songId))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                dao.updateFavorite(songId, body.esFavorita)
                refreshPlaylists()
                RepoResult.Success(body.esFavorita)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo actualizar favorito")
        }
    }

    suspend fun createPlaylist(name: String): RepoResult<PlaylistEntity> {
        return try {
            val response = api.createPlaylist(CreatePlaylistRequest(name.trim()))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && body.playlist != null) {
                val entity = body.playlist.toEntity()
                refreshPlaylists()
                RepoResult.Success(entity)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo crear la playlist")
        }
    }

    suspend fun renamePlaylist(playlistId: Int, newName: String): RepoResult<Unit> {
        return try {
            val response = api.renamePlaylist(RenamePlaylistRequest(playlistId, newName.trim()))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                refreshPlaylists()
                RepoResult.Success(Unit)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo renombrar la playlist")
        }
    }

    suspend fun deletePlaylist(playlistId: Int): RepoResult<Unit> {
        return try {
            val response = api.deletePlaylist(DeletePlaylistRequest(playlistId))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                refreshPlaylists()
                RepoResult.Success(Unit)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo eliminar la playlist")
        }
    }

    suspend fun addSongToPlaylist(playlistId: Int, songId: Int): RepoResult<String> {
        return try {
            val response = api.addSongToPlaylist(PlaylistSongRequest(playlistId, songId))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                refreshPlaylists()
                RepoResult.Success(body.msg ?: "Canción añadida a la playlist.")
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo añadir a la playlist")
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: Int, songId: Int): RepoResult<String> {
        return try {
            val response = api.removeSongFromPlaylist(PlaylistSongRequest(playlistId, songId))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                refreshPlaylists()
                RepoResult.Success(body.msg ?: "Canción eliminada de la playlist.")
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "No se pudo quitar de la playlist")
        }
    }

    suspend fun enqueueYoutubeLinks(links: List<String>): RepoResult<YoutubeEnqueueResponse> {
        return try {
            val response = api.enqueueYoutube(YoutubeDownloadRequest(links))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                RepoResult.Success(body)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "Error al encolar enlaces de YouTube")
        }
    }

    suspend fun getYoutubeStatus(): RepoResult<List<YoutubeDownloadItemDto>> {
        return try {
            val response = api.getYoutubeStatus()
            val body = response.body()
            if (response.isSuccessful && body?.ok == true) {
                RepoResult.Success(body.descargas)
            } else {
                RepoResult.Error(body?.msg ?: network.parseErrorMessage(response), response.code())
            }
        } catch (e: Exception) {
            RepoResult.Error(e.message ?: "Error al consultar la cola de YouTube")
        }
    }
}
