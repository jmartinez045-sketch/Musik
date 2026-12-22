package com.kronometro.musik.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MusikDao {

    @Query("SELECT * FROM songs ORDER BY titulo COLLATE NOCASE ASC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE localFilePath IS NOT NULL ORDER BY titulo COLLATE NOCASE ASC")
    fun observeDownloadedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE esFavorita = 1 ORDER BY titulo COLLATE NOCASE ASC")
    fun observeFavoriteSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getSongById(id: Int): SongEntity?

    @Query("SELECT * FROM songs")
    suspend fun getAllSongsOnce(): List<SongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE id NOT IN (:activeIds) AND localFilePath IS NULL")
    suspend fun deleteRemovedOnlineSongs(activeIds: List<Int>)

    @Query("DELETE FROM songs WHERE localFilePath IS NULL")
    suspend fun deleteAllOnlineOnlySongs()

    @Query("UPDATE songs SET localFilePath = :localPath WHERE id = :songId")
    suspend fun updateLocalFilePath(songId: Int, localPath: String?)

    @Query("UPDATE songs SET esFavorita = :isFavorite WHERE id = :songId")
    suspend fun updateFavorite(songId: Int, isFavorite: Boolean)

    @Query("SELECT * FROM playlists ORDER BY esFavoritos DESC, nombre COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("DELETE FROM playlists WHERE id NOT IN (:activeIds)")
    suspend fun deleteRemovedPlaylists(activeIds: List<Int>)

    @Query("DELETE FROM playlists")
    suspend fun deleteAllPlaylists()

    @Query("DELETE FROM songs")
    suspend fun clearSongs()

    @Transaction
    suspend fun replaceSongsPreservingDownloads(freshSongs: List<SongEntity>) {
        if (freshSongs.isEmpty()) {
            deleteAllOnlineOnlySongs()
        } else {
            upsertSongs(freshSongs)
            deleteRemovedOnlineSongs(freshSongs.map { it.id })
        }
    }

    @Transaction
    suspend fun replacePlaylists(freshPlaylists: List<PlaylistEntity>) {
        if (freshPlaylists.isEmpty()) {
            deleteAllPlaylists()
        } else {
            upsertPlaylists(freshPlaylists)
            deleteRemovedPlaylists(freshPlaylists.map { it.id })
        }
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLocalUser(user: LocalUserEntity): Long

    @Query("SELECT * FROM local_users WHERE LOWER(username) = LOWER(:identifier) OR LOWER(email) = LOWER(:identifier) LIMIT 1")
    suspend fun findLocalUser(identifier: String): LocalUserEntity?

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun countSongs(): Int
}
