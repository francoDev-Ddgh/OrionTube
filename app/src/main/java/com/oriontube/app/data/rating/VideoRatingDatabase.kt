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

/** One mutually exclusive local vote per video; absence means no vote. */
@Entity(tableName = "video_ratings")
data class VideoRating(@PrimaryKey val videoUrl: String, val rating: Int)

@Dao
abstract class VideoRatingDao {
    @Query("SELECT rating FROM video_ratings WHERE videoUrl = :url LIMIT 1")
    abstract fun observe(url: String): Flow<Int?>

    @Query("SELECT rating FROM video_ratings WHERE videoUrl = :url LIMIT 1")
    protected abstract suspend fun get(url: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insert(rating: VideoRating)

    @Query("DELETE FROM video_ratings WHERE videoUrl = :url")
    protected abstract suspend fun delete(url: String)

    @Transaction
    open suspend fun toggle(url: String, rating: Int) {
        require(rating == 1 || rating == -1)
        if (get(url) == rating) delete(url) else insert(VideoRating(url, rating))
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
