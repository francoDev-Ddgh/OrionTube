package com.oriontube.app.data.saved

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
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_videos")
data class SavedVideo(
    @PrimaryKey val videoUrl: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val savedAt: Long,
) {
    fun toVideo() = VideoItem(
        id = videoUrl,
        title = title,
        channel = channelName,
        subscribers = "",
        views = "",
        published = "",
        durationMs = durationMs,
        colorA = 0xFF1A73E8,
        colorB = 0xFF0B2A57,
        thumbnailUrl = thumbnailUrl,
        channelUrl = null,
    )

    companion object {
        fun from(item: VideoItem, time: Long = System.currentTimeMillis()) = SavedVideo(
            videoUrl = canonicalVideoUrl(item.id),
            title = item.title,
            channelName = item.channel,
            thumbnailUrl = item.thumbnailUrl,
            durationMs = item.durationMs,
            savedAt = time,
        )
    }
}

@Dao
interface SavedVideoDao {
    @Query("SELECT * FROM saved_videos ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedVideo>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_videos WHERE videoUrl = :url)")
    fun isSaved(url: String): Flow<Boolean>

    @Query("SELECT * FROM saved_videos WHERE videoUrl = :url")
    suspend fun get(url: String): SavedVideo?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(video: SavedVideo)

    @Query("DELETE FROM saved_videos WHERE videoUrl = :url")
    suspend fun delete(url: String)

    @Query("DELETE FROM saved_videos")
    suspend fun clear()
}

class SavedRepository(context: Context) {
    private val dao = SavedDatabase.get(context).saved()

    fun observe(): Flow<List<SavedVideo>> = dao.observeAll()
    fun isSaved(url: String): Flow<Boolean> = dao.isSaved(canonicalVideoUrl(url))

    suspend fun toggle(item: VideoItem): Boolean {
        val url = canonicalVideoUrl(item.id)
        val saved = dao.get(url)
        return if (saved == null) {
            dao.insert(SavedVideo.from(item))
            true
        } else {
            dao.delete(url)
            false
        }
    }

    suspend fun remove(url: String) = dao.delete(canonicalVideoUrl(url))
    suspend fun clear() = dao.clear()
}

@Database(entities = [SavedVideo::class], version = 1, exportSchema = false)
abstract class SavedDatabase : RoomDatabase() {
    abstract fun saved(): SavedVideoDao

    companion object {
        @Volatile
        private var instance: SavedDatabase? = null

        fun get(context: Context): SavedDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                SavedDatabase::class.java,
                "saved.db",
            ).build().also { instance = it }
        }
    }
}
