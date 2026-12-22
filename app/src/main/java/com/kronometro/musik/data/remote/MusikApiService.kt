package com.kronometro.musik.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface MusikApiService {

    @POST("api.php?accion=login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api.php?accion=registro")
    suspend fun register(@Body request: RegisterRequest): Response<LoginResponse>

    @GET("api.php?accion=me")
    suspend fun me(): Response<MeResponse>

    @POST("api.php?accion=logout")
    suspend fun logout(): Response<BasicResponse>

    @GET("api.php?accion=canciones")
    suspend fun getSongs(
        @Query("playlist_id") playlistId: Int? = null,
        @Query("q") query: String? = null,
        @Query("orden") order: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("offset") offset: Int? = null
    ): Response<SongsResponse>

    @GET("api.php?accion=playlists")
    suspend fun getPlaylists(): Response<PlaylistsResponse>

    @POST("api.php?accion=playlist_crear")
    suspend fun createPlaylist(@Body request: CreatePlaylistRequest): Response<CreatePlaylistResponse>

    @POST("api.php?accion=playlist_renombrar")
    suspend fun renamePlaylist(@Body request: RenamePlaylistRequest): Response<BasicResponse>

    @POST("api.php?accion=playlist_eliminar")
    suspend fun deletePlaylist(@Body request: DeletePlaylistRequest): Response<BasicResponse>

    @POST("api.php?accion=playlist_anadir")
    suspend fun addSongToPlaylist(@Body request: PlaylistSongRequest): Response<BasicResponse>

    @POST("api.php?accion=playlist_quitar")
    suspend fun removeSongFromPlaylist(@Body request: PlaylistSongRequest): Response<BasicResponse>

    @POST("api.php?accion=favorito")
    suspend fun toggleFavorite(@Body request: ToggleFavoriteRequest): Response<ToggleFavoriteResponse>

    @POST("api.php?accion=youtube_descargar")
    suspend fun enqueueYoutube(@Body request: YoutubeDownloadRequest): Response<YoutubeEnqueueResponse>

    @GET("api.php?accion=youtube_estado")
    suspend fun getYoutubeStatus(): Response<YoutubeStatusResponse>
}
