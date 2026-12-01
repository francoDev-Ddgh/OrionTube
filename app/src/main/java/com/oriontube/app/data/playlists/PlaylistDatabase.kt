package com.oriontube.app.data.playlists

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

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "videoUrl"])
data class PlaylistItem(
    val playlistId: Long,
    val videoUrl: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val addedAt: Long = System.currentTimeMillis(),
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
    )

    companion object {
        fun from(playlistId: Long, item: VideoItem, time: Long = System.currentTimeMillis()) = PlaylistItem(
            playlistId = playlistId,
            videoUrl = canonicalVideoUrl(item.id),
            title = item.title,
            channelName = item.channel,
            thumbnailUrl = item.thumbnailUrl,
            durationMs = item.durationMs,
            addedAt = time,
        )
    }
}

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val itemCount: Int,
)

@Dao
interface PlaylistDao {
    @Query(
        "SELECT p.id AS id, p.name AS name, p.createdAt AS createdAt, " +
            "(SELECT COUNT(*) FROM playlist_items i WHERE i.playlistId = p.id) AS itemCount " +
            "FROM playlists p ORDER BY p.createdAt DESC"
    )
    fun observeSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observePlaylist(id: Long): Flow<Playlist?>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun playlist(id: Long): Playlist?

    @Query("SELECT * FROM playlist_items WHERE playlistId = :id ORDER BY addedAt")
    fun observeItems(id: Long): Flow<List<PlaylistItem>>

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItem(item: PlaylistItem)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND videoUrl = :videoUrl")
    suspend fun removeItem(playlistId: Long, videoUrl: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearItems(playlistId: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_items WHERE playlistId = :playlistId AND videoUrl = :videoUrl)")
    suspend fun contains(playlistId: Long, videoUrl: String): Boolean
}

class PlaylistRepository(context: Context) {
    private val dao = PlaylistDatabase.get(context).playlists()

    fun observeSummaries(): Flow<List<PlaylistSummary>> = dao.observeSummaries()
    fun observePlaylist(id: Long): Flow<Playlist?> = dao.observePlaylist(id)
    fun observeItems(id: Long): Flow<List<PlaylistItem>> = dao.observeItems(id)

    suspend fun create(name: String): Long = dao.insertPlaylist(Playlist(name = name.trim()))
    suspend fun add(playlistId: Long, item: VideoItem) = dao.addItem(PlaylistItem.from(playlistId, item))
    suspend fun remove(playlistId: Long, videoUrl: String) = dao.removeItem(playlistId, canonicalVideoUrl(videoUrl))
    suspend fun delete(playlistId: Long) { dao.clearItems(playlistId); dao.deletePlaylist(playlistId) }
    suspend fun contains(playlistId: Long, url: String): Boolean = dao.contains(playlistId, canonicalVideoUrl(url))
    suspend fun playlist(id: Long): Playlist? = dao.playlist(id)
}

@Database(entities = [Playlist::class, PlaylistItem::class], version = 1, exportSchema = false)
abstract class PlaylistDatabase : RoomDatabase() {
    abstract fun playlists(): PlaylistDao

    companion object {
        @Volatile
        private var instance: PlaylistDatabase? = null

        fun get(context: Context): PlaylistDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                PlaylistDatabase::class.java,
                "playlists.db",
            ).build().also { instance = it }
        }
    }
}
