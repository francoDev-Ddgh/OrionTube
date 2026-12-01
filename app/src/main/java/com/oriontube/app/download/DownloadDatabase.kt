package com.oriontube.app.download

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.oriontube.app.data.VideoItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "downloads")
data class DownloadTask(
    @PrimaryKey val id: String,
    val videoUrl: String,
    val title: String,
    val directory: String,
    val mode: String,
    val videoId: String?,
    val audioId: String?,
    val label: String,
    val thumbnailUrl: String? = null,
    val state: String = "queued",
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val videoValidator: String? = null,
    val audioValidator: String? = null,
    val outputPath: String? = null,
    val message: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val videoOnly: Boolean = false,
) {
    fun toVideo() = VideoItem(
        id = videoUrl,
        title = title,
        channel = "Descarga local",
        subscribers = "",
        views = "",
        published = "",
        durationMs = 0,
        colorA = 0xFF1A73E8,
        colorB = 0xFF0B2A57,
        thumbnailUrl = thumbnailUrl,
    )
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC") fun observe(): Flow<List<DownloadTask>>
    @Query("SELECT * FROM downloads WHERE id=:id") suspend fun get(id: String): DownloadTask?
    @Query("SELECT * FROM downloads WHERE state IN ('queued','running','waiting','cancelled') ORDER BY createdAt LIMIT 1") suspend fun next(): DownloadTask?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(task: DownloadTask)
    @Query("UPDATE downloads SET state='running', message=NULL WHERE id=:id AND state IN ('queued','running','waiting')") suspend fun claim(id: String): Int
    @Query("UPDATE downloads SET state=:state, message=NULL WHERE id=:id AND ((:state='paused' AND state IN ('queued','running','waiting')) OR (:state='queued' AND state IN ('paused','failed')) OR (:state='cancelled' AND state NOT IN ('done','cancelled'))) ") suspend fun userState(id: String, state: String): Int
    @Query("UPDATE downloads SET state=:state, message=:message WHERE id=:id") suspend fun state(id: String, state: String, message: String? = null)
    @Query("UPDATE downloads SET message=:message WHERE id=:id AND state='running'") suspend fun message(id: String, message: String?)
    @Query("UPDATE downloads SET doneBytes=:done, totalBytes=:total WHERE id=:id") suspend fun progress(id: String, done: Long, total: Long)
    @Query("UPDATE downloads SET videoValidator=:value WHERE id=:id") suspend fun videoValidator(id: String, value: String?)
    @Query("UPDATE downloads SET audioValidator=:value WHERE id=:id") suspend fun audioValidator(id: String, value: String?)
    @Query("UPDATE downloads SET state='done', outputPath=:path, message=NULL WHERE id=:id AND state='running'") suspend fun complete(id: String, path: String): Int
    @Query("DELETE FROM downloads WHERE id=:id") suspend fun delete(id: String)
}

@Database(entities = [DownloadTask::class], version = 3, exportSchema = false)
abstract class DownloadDatabase : RoomDatabase() {
    abstract fun tasks(): DownloadDao
    companion object {
        @Volatile private var instance: DownloadDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE downloads ADD COLUMN thumbnailUrl TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE downloads ADD COLUMN videoOnly INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun get(context: Context): DownloadDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, DownloadDatabase::class.java, "downloads.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}
