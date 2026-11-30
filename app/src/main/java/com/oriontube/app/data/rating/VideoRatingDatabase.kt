package com.oriontube.app.data.rating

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
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.nextRating

/** One mutually exclusive local vote per video; absence means no vote. */
@Entity(tableName = "video_ratings")
data class VideoRating(@PrimaryKey val videoUrl: String, val rating: Int)

@Dao
abstract class VideoRatingDao {
    @Query("SELECT * FROM video_ratings")
    abstract fun observeAll(): Flow<List<VideoRating>>

    fun observe(url: String): Flow<Int?> = observeAll().map { ratings ->
        ratings.filter { canonicalVideoUrl(it.videoUrl) == canonicalVideoUrl(url) }
            .minByOrNull { it.rating }?.rating
    }.distinctUntilChanged()

    @Query("SELECT * FROM video_ratings")
    protected abstract suspend fun getAll(): List<VideoRating>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insert(rating: VideoRating)

    @Query("DELETE FROM video_ratings WHERE videoUrl = :url")
    protected abstract suspend fun delete(url: String)

    @Transaction
    open suspend fun toggle(url: String, rating: Int) {
        require(rating == 1 || rating == -1)
        val canonical = canonicalVideoUrl(url)
        val aliases = getAll().filter { canonicalVideoUrl(it.videoUrl) == canonical }
        val previous = aliases.minByOrNull { it.rating }?.rating
        val next = nextRating(previous, rating)
        aliases.forEach { delete(it.videoUrl) }
        if (next != null) insert(VideoRating(canonical, next))
    }
}

@Database(entities = [VideoRating::class], version = 1, exportSchema = false)
abstract class VideoRatingDatabase : RoomDatabase() {
    abstract fun ratings(): VideoRatingDao

    companion object {
        @Volatile private var instance: VideoRatingDatabase? = null
        fun get(context: Context): VideoRatingDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, VideoRatingDatabase::class.java,
                "video_ratings.db").build().also { instance = it }
        }
    }
}
