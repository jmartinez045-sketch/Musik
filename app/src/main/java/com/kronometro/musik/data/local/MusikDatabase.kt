package com.kronometro.musik.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SongEntity::class, PlaylistEntity::class, LocalUserEntity::class],
    version = 2,
    exportSchema = false
)
abstract class MusikDatabase : RoomDatabase() {
    abstract fun musikDao(): MusikDao

    companion object {
        fun create(context: Context): MusikDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MusikDatabase::class.java,
                "musik.db"
            ).fallbackToDestructiveMigration().build()
    }
}
