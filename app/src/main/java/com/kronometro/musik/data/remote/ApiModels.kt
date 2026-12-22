package com.kronometro.musik.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

object ApiConfig {
    const val BASE_URL = "https://kronometro.servegame.com"
    const val API_BASE_URL = "$BASE_URL/musik/"

    fun resolveUrl(relativePath: String?): String? {
        if (relativePath.isNullOrBlank()) return null
        return if (relativePath.startsWith("http://") || relativePath.startsWith("https://")) {
            relativePath
        } else if (relativePath.startsWith("/")) {
            "$BASE_URL$relativePath"
        } else {
            "$BASE_URL/$relativePath"
        }
    }
}

@Serializable
data class ApiErrorResponse(
    val ok: Boolean = false,
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class UserDto(
    val id: Int,
    val usuario: String,
    @SerialName("es_admin") val esAdmin: Boolean = false
)

@Serializable
data class LoginRequest(
    val usuario: String,
    val password: String,
    val dispositivo: String? = null
)

@Serializable
data class LoginResponse(
    val ok: Boolean,
    val token: String? = null,
    @SerialName("token_tipo") val tokenTipo: String? = null,
    @SerialName("caduca_en") val caducaEn: String? = null,
    @SerialName("favoritos_playlist_id") val favoritosPlaylistId: Int? = null,
    val usuario: UserDto? = null,
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class MeResponse(
    val ok: Boolean,
    @SerialName("favoritos_playlist_id") val favoritosPlaylistId: Int? = null,
    val usuario: UserDto? = null,
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class BasicResponse(
    val ok: Boolean,
    val msg: String? = null,
    val error: String? = null
)

@Serializable
data class SongDto(
    val id: Int,
    val titulo: String,
    val artista: String,
    @SerialName("archivo_nombre") val archivoNombre: String,
    val formato: String = "mp3",
    @SerialName("tamano_bytes") val tamanoBytes: Long = 0L,
    @SerialName("tiene_portada") val tienePortada: Boolean = false,
    @SerialName("es_favorita") val esFavorita: Boolean = false,
    @SerialName("url_stream") val urlStream: String,
    @SerialName("url_descarga") val urlDescarga: String,
    @SerialName("url_portada") val urlPortada: String? = null
)

@Serializable
data class SongsResponse(
    val ok: Boolean,
    val total: Int = 0,
    @SerialName("favoritos_playlist_id") val favoritosPlaylistId: Int? = null,
    val canciones: List<SongDto> = emptyList(),
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class SongDetailResponse(
    val ok: Boolean,
    val cancion: SongDto? = null,
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class PlaylistDto(
    val id: Int,
    val nombre: String,
    @SerialName("es_favoritos") val esFavoritos: Boolean = false,
    @SerialName("total_canciones") val totalCanciones: Int = 0,
    @SerialName("cancion_ids") val cancionIds: List<Int> = emptyList()
)

@Serializable
data class PlaylistsResponse(
    val ok: Boolean,
    @SerialName("favoritos_playlist_id") val favoritosPlaylistId: Int? = null,
    val playlists: List<PlaylistDto> = emptyList(),
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class CreatePlaylistRequest(val nombre: String)

@Serializable
data class CreatePlaylistResponse(
    val ok: Boolean,
    val msg: String? = null,
    val playlist: PlaylistDto? = null,
    val error: String? = null
)

@Serializable
data class RenamePlaylistRequest(
    @SerialName("playlist_id") val playlistId: Int,
    val nombre: String
)

@Serializable
data class DeletePlaylistRequest(
    @SerialName("playlist_id") val playlistId: Int
)

@Serializable
data class PlaylistSongRequest(
    @SerialName("playlist_id") val playlistId: Int,
    @SerialName("cancion_id") val cancionId: Int
)

@Serializable
data class ToggleFavoriteRequest(
    @SerialName("cancion_id") val cancionId: Int
)

@Serializable
data class ToggleFavoriteResponse(
    val ok: Boolean,
    val msg: String? = null,
    @SerialName("es_favorita") val esFavorita: Boolean = false,
    @SerialName("playlist_id") val playlistId: Int? = null,
    val error: String? = null
)

@Serializable
data class YoutubeDownloadRequest(
    val enlaces: List<String>
)

@Serializable
data class YoutubeDownloadItemDto(
    val id: Int,
    @SerialName("video_id") val videoId: String,
    val estado: String,
    val archivo: String? = null,
    val error: String? = null
)

@Serializable
data class YoutubeEnqueueResponse(
    val ok: Boolean,
    val encoladas: Int = 0,
    @SerialName("enlaces_invalidos") val enlacesInvalidos: Int = 0,
    val descargas: List<YoutubeDownloadItemDto> = emptyList(),
    val error: String? = null,
    val msg: String? = null
)

@Serializable
data class YoutubeStatusResponse(
    val ok: Boolean,
    val descargas: List<YoutubeDownloadItemDto> = emptyList(),
    val error: String? = null,
    val msg: String? = null
)
