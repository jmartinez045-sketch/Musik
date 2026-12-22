package com.kronometro.musik.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kronometro.musik.data.remote.PlaylistDto
import com.kronometro.musik.data.remote.SongDto
import java.io.File

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: Int,
    val titulo: String,
    val artista: String,
    val archivoNombre: String,
    val formato: String,
    val tamanoBytes: Long,
    val tienePortada: Boolean,
    val esFavorita: Boolean,
    val urlStream: String,
    val urlDescarga: String,
    val urlPortada: String?,
    val localFilePath: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isDownloaded: Boolean
        get() = !localFilePath.isNullOrBlank() && File(localFilePath).exists()
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: Int,
    val nombre: String,
    val esFavoritos: Boolean,
    val totalCanciones: Int,
    val cancionIdsCsv: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun cancionIds(): List<Int> =
        if (cancionIdsCsv.isBlank()) emptyList()
        else cancionIdsCsv.split(",").mapNotNull { it.toIntOrNull() }
}

@Entity(tableName = "local_users")
data class LocalUserEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val username: String,
    val email: String,
    val passwordHash: String,
    val createdAt: Long = System.currentTimeMillis()
)

fun SongDto.toEntity(existingLocalPath: String?): SongEntity = SongEntity(
    id = id,
    titulo = titulo,
    artista = artista,
    archivoNombre = archivoNombre,
    formato = formato,
    tamanoBytes = tamanoBytes,
    tienePortada = tienePortada,
    esFavorita = esFavorita,
    urlStream = urlStream,
    urlDescarga = urlDescarga,
    urlPortada = urlPortada,
    localFilePath = existingLocalPath
)

fun PlaylistDto.toEntity(): PlaylistEntity = PlaylistEntity(
    id = id,
    nombre = nombre,
    esFavoritos = esFavoritos,
    totalCanciones = totalCanciones,
    cancionIdsCsv = cancionIds.joinToString(",")
)
