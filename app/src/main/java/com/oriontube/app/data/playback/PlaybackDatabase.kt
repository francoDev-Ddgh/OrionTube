package com.oriontube.app.data.playback

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Último punto de reproducción por vídeo para «Continuar viendo». */
@Entity(tableName = "watch_progress")
data class WatchProgress(
    @PrimaryKey val videoUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<WatchProgress>>

    @Query("SELECT * FROM watch_progress WHERE videoUrl = :url")
    suspend fun get(url: String): WatchProgress?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: WatchProgress)

    @Query("DELETE FROM watch_progress WHERE videoUrl = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM watch_progress")
    suspend fun clear()
}

@Database(entities = [WatchProgress::class], version = 1, exportSchema = false)
abstract class PlaybackDatabase : RoomDatabase() {
    abstract fun progress(): WatchProgressDao

    companion object {
        @Volatile
        private var instance: PlaybackDatabase? = null

        fun get(context: Context): PlaybackDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                PlaybackDatabase::class.java,
                "playback.db",
            ).build().also { instance = it }
        }
    }
}
