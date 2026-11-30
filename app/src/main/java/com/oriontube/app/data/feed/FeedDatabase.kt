package com.oriontube.app.data.feed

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
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "viewed_videos")
data class ViewedVideo(@PrimaryKey val videoUrl: String, val title: String, val channelUrl: String,
                       val channelName: String, val thumbnailUrl: String?, val durationMs: Long,
                       val viewedAt: Long) {
    fun toVideo() = VideoItem(videoUrl, title, channelName, "", "", "", durationMs,
        0xFF1A73E8, 0xFF0B2A57, thumbnailUrl, channelUrl)
    companion object {
        fun from(item: VideoItem, time: Long = System.currentTimeMillis()) = ViewedVideo(
            canonicalVideoUrl(item.id), item.title, item.channelUrl.orEmpty(), item.channel,
            item.thumbnailUrl, item.durationMs, time)
    }
}

@Entity(tableName = "subscriptions")
data class ChannelSubscription(@PrimaryKey val channelUrl: String, val name: String, val subscribedAt: Long)

@Dao
abstract class FeedDao {
    @Query("SELECT * FROM viewed_videos ORDER BY viewedAt DESC") abstract fun observeHistory(): Flow<List<ViewedVideo>>
    @Query("SELECT * FROM subscriptions ORDER BY subscribedAt DESC") abstract fun observeSubscriptions(): Flow<List<ChannelSubscription>>
    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelUrl = :url)") abstract fun isSubscribed(url: String): Flow<Boolean>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun markViewed(video: ViewedVideo)
    @Insert(onConflict = OnConflictStrategy.IGNORE) protected abstract suspend fun insertLegacyLike(video: ViewedVideo)
    @Query("UPDATE viewed_videos SET channelUrl = :channelUrl, channelName = :channelName WHERE videoUrl = :videoUrl AND channelUrl = ''")
    protected abstract suspend fun fillMissingChannel(videoUrl: String, channelUrl: String, channelName: String)
    @Transaction open suspend fun addLegacyLike(video: ViewedVideo) {
        insertLegacyLike(video)
        if (video.channelUrl.isNotBlank()) fillMissingChannel(video.videoUrl, video.channelUrl, video.channelName)
    }
    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelUrl = :url)") protected abstract suspend fun hasSubscription(url: String): Boolean
    @Insert(onConflict = OnConflictStrategy.REPLACE) protected abstract suspend fun subscribe(channel: ChannelSubscription)
    @Query("DELETE FROM subscriptions WHERE channelUrl = :url") protected abstract suspend fun unsubscribe(url: String)
    @Transaction open suspend fun toggleSubscription(url: String, name: String) {
        require(url.isNotBlank())
        if (hasSubscription(url)) unsubscribe(url) else subscribe(ChannelSubscription(url, name, System.currentTimeMillis()))
    }
}

@Database(entities = [ViewedVideo::class, ChannelSubscription::class], version = 1, exportSchema = false)
abstract class FeedDatabase : RoomDatabase() {
    abstract fun feed(): FeedDao
    companion object {
        @Volatile private var instance: FeedDatabase? = null
        fun get(context: Context): FeedDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, FeedDatabase::class.java, "feed.db")
                .build().also { instance = it }
        }
    }
}
